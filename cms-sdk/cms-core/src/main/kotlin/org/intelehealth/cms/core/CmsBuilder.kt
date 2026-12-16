package org.intelehealth.cms.core

import org.intelehealth.cms.core.internal.config.ConfigKeys
import org.intelehealth.cms.core.internal.runtime.Services
import org.intelehealth.cms.core.internal.runtime.Settings
import org.intelehealth.cms.jurisdiction.JurisdictionPack
import java.net.URI

@DslMarker
public annotation class CmsDsl

/** Settings for [IntelehealthCms.initialize]. */
@CmsDsl
public class CmsBuilder internal constructor() {
    public var environment: Environment? = null
    public var fiduciaryId: String? = null
    public var jurisdiction: JurisdictionPack? = null
    public var auth: AuthMode = AuthMode.Principal

    /** Run on every call, in order, before the request is sent. */
    public val interceptors: MutableList<CallInterceptor> = mutableListOf()

    public var auditSink: AuditSink = AuditSink { }

    /**
     * Certificate pins by host (`sha256/...`). Always applied; remote config can add
     * pins (e.g. the next certificate's) but cannot remove these.
     */
    public val certificatePins: MutableMap<String, Set<String>> = mutableMapOf()

    /** Factories added by hand, in addition to those found on the classpath. */
    public val modules: MutableList<CmsModuleFactory<*>> = mutableListOf()

    private val configSources = ConfigSources()
    private val overrides = mutableMapOf<String, String>()
    private val services = ServicesBuilder()

    public fun config(block: ConfigSources.() -> Unit) {
        configSources.block()
    }

    /** Host overrides for UI and behaviour (`ui.*` keys only; others are ignored with a warning). */
    public fun overrides(block: MutableMap<String, String>.() -> Unit) {
        overrides.block()
    }

    public fun services(block: ServicesBuilder.() -> Unit) {
        services.block()
    }

    @CmsDsl
    public class ConfigSources internal constructor() {
        /** Asset file shipped by the host app, e.g. "cms-config.json". */
        public var bundled: String? = null

        /**
         * The bundled config as JSON text, for hosts that build it in code (e.g. from their own
         * settings). Used instead of [bundled] when both are set.
         */
        public var bundledJson: String? = null
        public var remote: RemoteConfig? = null
    }

    @CmsDsl
    public class ServicesBuilder internal constructor() {
        public var http: HttpEngine? = null
        public var secureStore: SecureStore? = null
        public var clock: Clock? = null
        public var ids: IdGenerator? = null
        public var scheduler: Scheduler? = null
    }

    internal fun build(): Settings {
        val env = requireNotNull(environment) { "environment is required" }
        val pack = requireNotNull(jurisdiction) { "jurisdiction is required" }
        val fiduciary = requireNotNull(fiduciaryId?.takeIf(String::isNotBlank)) { "fiduciaryId is required" }
        val residency = pack.dataResidency
        require(residency.isAllowedRegion(env.region)) {
            "The ${pack.id} pack does not allow data in region ${env.region}"
        }
        if (residency.requireHttps) {
            requireHttps("environment.baseUrl", env.baseUrl)
            (auth as? AuthMode.Gateway)?.let { requireHttps("gateway baseUrl", it.baseUrl) }
            configSources.remote?.let { requireHttps("remote config url", it.url) }
        }
        // A bad pin is the host app's own mistake: fail at start, not by silently pinning nothing.
        certificatePins.forEach { (host, pins) ->
            val problem = ConfigKeys.pinProblem(host, pins) ?: "no pins for $host".takeIf { pins.isEmpty() }
            require(problem == null) { "certificatePins: $problem" }
        }
        return Settings(
            environment = env,
            fiduciaryId = fiduciary,
            pack = pack,
            authMode = auth,
            bundledConfig = configSources.bundled,
            bundledConfigJson = configSources.bundledJson,
            remoteConfig = configSources.remote,
            hostOverrides = overrides.toMap(),
            interceptors = interceptors.toList(),
            auditSink = auditSink,
            certificatePins = certificatePins.toMap(),
            extraModules = modules.toList(),
            services =
                Services(services.http, services.secureStore, services.clock, services.ids, services.scheduler),
        )
    }

    private fun requireHttps(
        name: String,
        url: String,
    ) {
        require(URI(url).scheme.equals("https", ignoreCase = true)) { "$name must use https: $url" }
    }
}
