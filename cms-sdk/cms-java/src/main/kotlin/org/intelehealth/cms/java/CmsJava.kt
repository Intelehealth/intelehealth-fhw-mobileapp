package org.intelehealth.cms.java

import org.intelehealth.cms.consent.api.ConsentModule
import org.intelehealth.cms.core.CmsEvent
import org.intelehealth.cms.core.CmsModule
import org.intelehealth.cms.core.IntelehealthCms
import org.intelehealth.cms.grievance.api.GrievanceModule
import org.intelehealth.cms.java.internal.JavaRunner
import org.intelehealth.cms.notifications.api.NotificationsModule
import org.intelehealth.cms.policy.api.PolicyModule
import org.intelehealth.cms.rights.api.RightsModule
import org.intelehealth.cms.wallet.api.WalletModule
import kotlin.reflect.KClass

/**
 * Java entry point: each suspend function becomes a call with a [CmsCallback], each Flow a
 * [CmsListener]. A module getter returns null when the module is not in the APK or is
 * switched off by config.
 *
 * ```java
 * CmsJava cms = CmsJava.from(IntelehealthCms.get());
 * JavaConsent consent = cms.consent();
 * if (consent != null) consent.bindPatient(sessionId, openmrsId, result -> { ... });
 * ```
 */
public class CmsJava internal constructor(
    private val cms: IntelehealthCms,
    private val runner: JavaRunner,
) {
    public fun policy(): JavaPolicy? = module { PolicyModule::class }?.let { JavaPolicy(it, runner) }

    public fun consent(): JavaConsent? = module { ConsentModule::class }?.let { JavaConsent(it, runner) }

    public fun rights(): JavaRights? = module { RightsModule::class }?.let { JavaRights(it, runner) }

    public fun grievance(): JavaGrievance? = module { GrievanceModule::class }?.let { JavaGrievance(it, runner) }

    public fun notifications(): JavaNotifications? =
        module { NotificationsModule::class }?.let { JavaNotifications(it, runner) }

    public fun wallet(): JavaWallet? = module { WalletModule::class }?.let { JavaWallet(it, runner) }

    /** SDK events (ConsentSynced, PrincipalDataErased, ...). */
    public fun onEvent(listener: CmsListener<CmsEvent>): CmsTask = runner.collect(cms.events, listener)

    public fun syncNow() {
        cms.syncNow()
    }

    /** Cancels every call and subscription started through this instance. */
    public fun close() {
        runner.close()
    }

    private fun <T : CmsModule> module(type: () -> KClass<T>): T? =
        try {
            cms.moduleOrNull(type())
        } catch (_: NoClassDefFoundError) {
            // The module's artifact is not in the APK (cms-java depends on it compileOnly).
            null
        }

    public companion object {
        @JvmStatic
        public fun from(cms: IntelehealthCms): CmsJava = CmsJava(cms, JavaRunner())
    }
}
