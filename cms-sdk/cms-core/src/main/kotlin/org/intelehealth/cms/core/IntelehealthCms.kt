package org.intelehealth.cms.core

import android.content.Context
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import org.intelehealth.cms.core.internal.runtime.CoreRuntime
import org.intelehealth.cms.core.internal.sync.SyncEngine
import kotlin.reflect.KClass

/**
 * The SDK's single entry point. Initialise once in Application.onCreate:
 *
 * ```
 * val cms = IntelehealthCms.initialize(applicationContext) {
 *     environment = Environment.Production("https://cms.example.org", region = "IN")
 *     fiduciaryId = "<fiduciary-id>"
 *     jurisdiction = DpdpIndia
 *     auth = AuthMode.Gateway(baseUrl, sessionProvider)
 *     config { bundled = "cms-config.json" }
 * }
 * val consent = cms.require<ConsentModule>()
 * ```
 */
public class IntelehealthCms internal constructor(
    private val runtime: CoreRuntime,
) {
    public val authState: StateFlow<AuthState> get() = runtime.auth.state

    public val config: StateFlow<ResolvedConfig> get() = runtime.config

    public val sync: StateFlow<SyncStatus> get() = runtime.syncEngine.status

    public val events: SharedFlow<CmsEvent> get() = runtime.events.events

    public val messages: CmsMessages = CmsMessages { runtime.config.value }

    /** Modules on the classpath, whether or not config switches them on. */
    public val installedModules: Set<ModuleId> get() = runtime.registry.installed

    /** The module, or null when it is not in the APK or config switches it off. */
    public fun <T : CmsModule> moduleOrNull(type: KClass<T>): T? = runtime.registry.get(type)

    /** The module; throws when it is not in the APK or config switches it off. */
    public fun <T : CmsModule> require(type: KClass<T>): T =
        moduleOrNull(type) ?: error("${type.simpleName} is not installed or is switched off by config")

    public inline fun <reified T : CmsModule> moduleOrNull(): T? = moduleOrNull(T::class)

    public inline fun <reified T : CmsModule> require(): T = require(T::class)

    /** Asks the outbox to sync now (it also syncs on its own when online). */
    public fun syncNow() {
        runtime.scheduler.scheduleSync(immediate = true)
    }

    /**
     * Puts every failed outbox item back in the queue and syncs now, e.g. after a long server
     * outage failed them. Items that fail for good fail again. Returns how many were requeued.
     */
    public suspend fun retryFailed(): Int {
        val count = runtime.syncEngine.retryFailed()
        if (count > 0) syncNow()
        return count
    }

    /** Fetches the remote config now; true when a newer verified config was applied. */
    public suspend fun refreshConfig(): Boolean = runtime.refreshConfig()

    /**
     * Deletes the cached reads kept for [principal] on this phone; queued writes (consents,
     * withdrawals) are kept so nothing legally relevant is lost. Health-worker apps call this
     * when a visit closes, so the next patient on a shared phone never sees the last one's data.
     */
    public suspend fun clearCachedData(principal: PrincipalId) {
        runtime.cache.clearPrincipal(principal)
    }

    internal val syncEngine: SyncEngine get() = runtime.syncEngine

    public companion object {
        @Volatile
        private var current: IntelehealthCms? = null

        /** Initialises the SDK. Call once, from Application.onCreate. */
        public fun initialize(
            context: Context,
            block: CmsBuilder.() -> Unit,
        ): IntelehealthCms =
            synchronized(this) {
                check(current == null) { "IntelehealthCms is already initialised" }
                val settings = CmsBuilder().apply(block).build()
                IntelehealthCms(CoreRuntime(context, settings)).also {
                    current = it
                    it.runtime.start()
                }
            }

        internal fun currentOrNull(): IntelehealthCms? = current

        /** True once [initialize] has succeeded in this process. */
        public val isInitialized: Boolean get() = current != null

        /**
         * The instance [initialize] created, for SDK screens and other code that cannot be
         * handed it. Fails when the host app has not initialised the SDK.
         */
        public fun get(): IntelehealthCms =
            checkNotNull(current) { "Call IntelehealthCms.initialize() in Application.onCreate first" }
    }
}
