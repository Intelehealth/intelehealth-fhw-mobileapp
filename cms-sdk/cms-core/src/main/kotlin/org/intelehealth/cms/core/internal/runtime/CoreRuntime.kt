package org.intelehealth.cms.core.internal.runtime

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.intelehealth.cms.core.AuthManager
import org.intelehealth.cms.core.AuthMode
import org.intelehealth.cms.core.AuthState
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsEvent
import org.intelehealth.cms.core.CmsFunctionClient
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.EventBus
import org.intelehealth.cms.core.FileVault
import org.intelehealth.cms.core.HttpEngine
import org.intelehealth.cms.core.LocalCache
import org.intelehealth.cms.core.Outbox
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.ResolvedConfig
import org.intelehealth.cms.core.internal.auth.DefaultAuthManager
import org.intelehealth.cms.core.internal.auth.KeystoreSecureStore
import org.intelehealth.cms.core.internal.config.ConfigLayer
import org.intelehealth.cms.core.internal.config.ConfigResolver
import org.intelehealth.cms.core.internal.config.Layer
import org.intelehealth.cms.core.internal.config.RemoteConfigSource
import org.intelehealth.cms.core.internal.config.flatten
import org.intelehealth.cms.core.internal.network.DirectTransport
import org.intelehealth.cms.core.internal.network.GatewayTransport
import org.intelehealth.cms.core.internal.network.OkHttpEngine
import org.intelehealth.cms.core.internal.network.RealCmsFunctionClient
import org.intelehealth.cms.core.internal.registry.ModuleRegistry
import org.intelehealth.cms.core.internal.store.CmsDatabase
import org.intelehealth.cms.core.internal.store.KeystoreFileVault
import org.intelehealth.cms.core.internal.store.RoomLocalCache
import org.intelehealth.cms.core.internal.sync.RoomOutbox
import org.intelehealth.cms.core.internal.sync.SyncEngine
import org.intelehealth.cms.core.internal.sync.WorkManagerScheduler
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import kotlin.reflect.KClass

private const val TAG = "CmsSdk"

/** Builds and holds every core component for one initialised SDK. */
internal class CoreRuntime(
    context: Context,
    settings: Settings,
) {
    private val appContext: Context = context.applicationContext

    // A failure in a background task (e.g. the database would not open) is logged, never a crash.
    private val scope =
        CoroutineScope(
            SupervisorJob() + Dispatchers.IO +
                CoroutineExceptionHandler { _, e -> Log.e(TAG, "Background task failed: ${e::class.java.simpleName}") },
        )

    val clock = settings.services.clock ?: SystemClock
    val ids = settings.services.ids ?: UuidGenerator
    val events: EventBus = SharedFlowEventBus()
    private val secureStore = settings.services.secureStore ?: KeystoreSecureStore(appContext)
    private val defaultScheduler = if (settings.services.scheduler == null) WorkManagerScheduler(appContext) else null
    val scheduler = settings.services.scheduler ?: defaultScheduler!!

    private val resolver = ConfigResolver(settings.pack)
    private val bundledLayer =
        settings.bundledConfigJson?.let(::parseBundled) ?: settings.bundledConfig?.let(::readBundled)
    private val hostLayer = ConfigLayer(Layer.HOST, settings.hostOverrides.mapValues { JsonPrimitive(it.value) })

    // Fields used by engine(); declared first because engine() may run once construction ends.
    private val bootstrapPins = settings.certificatePins
    private val customEngine = settings.services.http
    private val engineRef = AtomicReference<HttpEngine>()

    @Volatile
    private var enginePins: Map<String, Set<String>> = emptyMap()
    private val remoteSource =
        settings.remoteConfig?.let {
            RemoteConfigSource(
                it,
                ::engine,
                File(appContext.noBackupFilesDir, "org.intelehealth.cms.config.json"),
                clock,
            )
        }
    private val mutableConfig = MutableStateFlow(resolve())
    val config: StateFlow<ResolvedConfig> = mutableConfig.asStateFlow()

    val auth: AuthManager = DefaultAuthManager(secureStore, clock, settings.authMode, events)

    val client: CmsFunctionClient =
        RealCmsFunctionClient(
            transport =
                when (val mode = settings.authMode) {
                    AuthMode.Principal -> DirectTransport(settings.environment.baseUrl, auth)
                    is AuthMode.Gateway -> GatewayTransport(mode.baseUrl, mode.sessionProvider)
                },
            engine = ::engine,
            interceptors = settings.interceptors,
            auth = auth,
            audit = settings.auditSink,
            clock = clock,
            lockoutFallbackSeconds = { config.value.lockoutFallbackSeconds },
        )

    // Opened in the background: loading SQLCipher and checking the key must not hold up the
    // host app's Application.onCreate. Everything that needs it waits for it.
    private val refreshLock = Mutex()

    private val database: Deferred<CmsDatabase> =
        scope.async {
            try {
                CmsDatabase.open(appContext, secureStore)
            } catch (
                @Suppress("TooGenericExceptionCaught") e: RuntimeException,
            ) {
                Log.e(TAG, "Local CMS database could not be opened (${e::class.java.simpleName})")
                throw e
            }
        }
    val vault: FileVault = KeystoreFileVault(File(appContext.noBackupFilesDir, "org.intelehealth.cms.vault"))

    /** Always the current engine, so pin changes from remote config apply to raw calls too. */
    val http: HttpEngine =
        object : HttpEngine {
            override suspend fun post(
                url: String,
                headers: Map<String, String>,
                body: String,
            ) = engine().post(url, headers, body)

            override suspend fun get(
                url: String,
                headers: Map<String, String>,
            ) = engine().get(url, headers)

            override suspend fun put(
                url: String,
                headers: Map<String, String>,
                body: ByteArray,
            ) = engine().put(url, headers, body)
        }
    val outbox: Outbox = RoomOutbox({ database.await().outbox() }, clock, ids, scheduler)
    val cache: LocalCache =
        RoomLocalCache({ database.await().cache() }, clock, settings.pack.retention.maxCacheAgeDays)
    val syncEngine =
        SyncEngine(
            daoProvider = { database.await().outbox() },
            client = client,
            events = events,
            clock = clock,
            config = { config.value },
            handlers = { registry.outboxHandlers },
            // Principal mode: send each item only with its own principal's token.
            signedInPrincipal =
                if (settings.authMode is AuthMode.Principal) {
                    { (auth.state.value as? AuthState.SignedIn)?.principal?.value }
                } else {
                    null
                },
        )

    val deps: CoreDependencies =
        object : CoreDependencies {
            override val fiduciaryId = settings.fiduciaryId
            override val pack = settings.pack
            override val config = this@CoreRuntime.config
            override val clock = this@CoreRuntime.clock
            override val ids = this@CoreRuntime.ids
            override val client = this@CoreRuntime.client
            override val outbox = this@CoreRuntime.outbox
            override val cache = this@CoreRuntime.cache
            override val auth = this@CoreRuntime.auth
            override val events = this@CoreRuntime.events
            override val vault = this@CoreRuntime.vault
            override val http = this@CoreRuntime.http

            override fun <T : Any> capability(type: KClass<T>): T? = registry.capability(type)

            override fun <T : Any> installedCapability(type: KClass<T>): T? =
                registry.capability(type, includeDisabled = true)

            override suspend fun eraseModuleData(principal: PrincipalId) = registry.erasePrincipal(principal)

            override suspend fun sendWithdrawals(principal: PrincipalId): CmsError? =
                syncEngine.sendWithdrawals(principal.value, registry::isWithdrawal)
        }

    val registry = ModuleRegistry(ModuleRegistry.discover() + settings.extraModules, deps) { config.value }

    fun start() {
        scope.launch {
            database
                .await()
                .outbox()
                .counts()
                .collect(syncEngine::onCounts)
        }
        // Items wait while their principal is signed out; send them once they sign in.
        scope.launch { auth.state.collect { if (it is AuthState.SignedIn) scheduler.scheduleSync(immediate = true) } }
        defaultScheduler?.ensurePeriodic()
        scheduler.scheduleSync(immediate = false)
        if (remoteSource?.isStale() == true) scope.launch { refreshConfig() }
        scope.launch { registry.cleanUp() }
    }

    /** One refresh at a time, so an older download can never replace a newer config. */
    suspend fun refreshConfig(): Boolean =
        refreshLock.withLock {
            val source = remoteSource ?: return@withLock false
            if (!source.refresh()) return@withLock false
            val updated = resolve()
            mutableConfig.value = updated
            registry.onConfigChanged(updated)
            events.emit(CmsEvent.ConfigChanged(updated))
            true
        }

    /** The HTTP engine, rebuilt when the pins (init + config) change. */
    private fun engine(): HttpEngine = customEngine ?: pinnedEngine()

    private fun pinnedEngine(): HttpEngine {
        val pins = mergePins()
        val current = engineRef.get()
        if (current != null && pins == enginePins) return current
        return OkHttpEngine(pins).also {
            engineRef.set(it)
            enginePins = pins
        }
    }

    private fun mergePins(): Map<String, Set<String>> {
        val fromConfig = mutableConfig.value.certificatePins
        return (bootstrapPins.keys + fromConfig.keys).associateWith {
            bootstrapPins[it].orEmpty() + fromConfig[it].orEmpty()
        }
    }

    private fun resolve(): ResolvedConfig {
        val layers = listOfNotNull(bundledLayer, remoteSource?.current, hostLayer)
        val resolution = resolver.resolve(layers)
        resolution.warnings.forEach { Log.w(TAG, "Config: $it") }
        return resolution.config
    }

    private fun readBundled(assetName: String): ConfigLayer =
        parseBundled(
            appContext.assets
                .open(assetName)
                .bufferedReader()
                .use { it.readText() },
        )

    private fun parseBundled(text: String): ConfigLayer {
        val json = CmsJson.json.parseToJsonElement(text) as JsonObject
        return ConfigLayer(Layer.BUNDLED, json.flatten())
    }
}
