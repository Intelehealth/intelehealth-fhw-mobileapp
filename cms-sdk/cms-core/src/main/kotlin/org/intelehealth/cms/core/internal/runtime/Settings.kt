package org.intelehealth.cms.core.internal.runtime

import org.intelehealth.cms.core.AuditSink
import org.intelehealth.cms.core.AuthMode
import org.intelehealth.cms.core.CallInterceptor
import org.intelehealth.cms.core.Clock
import org.intelehealth.cms.core.CmsModuleFactory
import org.intelehealth.cms.core.Environment
import org.intelehealth.cms.core.HttpEngine
import org.intelehealth.cms.core.IdGenerator
import org.intelehealth.cms.core.RemoteConfig
import org.intelehealth.cms.core.Scheduler
import org.intelehealth.cms.core.SecureStore
import org.intelehealth.cms.jurisdiction.JurisdictionPack

/** Validated init settings, built by CmsBuilder. */
@Suppress("LongParameterList") // plain holder of the validated init settings
internal class Settings(
    val environment: Environment,
    val fiduciaryId: String,
    val pack: JurisdictionPack,
    val authMode: AuthMode,
    val bundledConfig: String?,
    val bundledConfigJson: String?,
    val remoteConfig: RemoteConfig?,
    val hostOverrides: Map<String, String>,
    val interceptors: List<CallInterceptor>,
    val auditSink: AuditSink,
    val certificatePins: Map<String, Set<String>>,
    val extraModules: List<CmsModuleFactory<*>>,
    val services: Services,
)

internal class Services(
    val http: HttpEngine?,
    val secureStore: SecureStore?,
    val clock: Clock?,
    val ids: IdGenerator?,
    val scheduler: Scheduler?,
)
