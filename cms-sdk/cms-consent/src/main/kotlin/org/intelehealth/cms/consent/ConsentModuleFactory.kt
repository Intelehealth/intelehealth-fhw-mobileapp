package org.intelehealth.cms.consent

import kotlinx.serialization.json.JsonObject
import org.intelehealth.cms.consent.api.ConsentModule
import org.intelehealth.cms.consent.internal.DefaultConsentModule
import org.intelehealth.cms.consent.internal.RecordConsentHandler
import org.intelehealth.cms.consent.internal.SessionStore
import org.intelehealth.cms.consent.internal.Withdrawals
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsModuleFactory
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.core.OutboxHandler
import kotlin.reflect.KClass

/** Registers the consent module; listed in META-INF/services so core finds it. */
internal class ConsentModuleFactory : CmsModuleFactory<ConsentModule> {
    override val id: ModuleId = ModuleId.CONSENT
    override val type: KClass<ConsentModule> = ConsentModule::class

    override fun create(deps: CoreDependencies): ConsentModule = DefaultConsentModule(deps)

    /** A queued withdraw_consent; consent records and uploads are not sent before an erasure. */
    override fun isWithdrawal(
        function: CmsFunction,
        body: JsonObject,
    ): Boolean = function == Withdrawals.WITHDRAW

    override fun outboxHandlers(deps: CoreDependencies): List<OutboxHandler> {
        val store = SessionStore(deps.vault)
        return listOf(
            RecordConsentHandler(deps, store, parent = true),
            RecordConsentHandler(deps, store, parent = false),
        )
    }
}
