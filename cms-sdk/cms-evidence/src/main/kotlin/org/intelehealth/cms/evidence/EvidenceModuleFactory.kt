package org.intelehealth.cms.evidence

import org.intelehealth.cms.core.CmsModuleFactory
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.EvidencePort
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.core.OutboxHandler
import org.intelehealth.cms.evidence.api.EvidenceModule
import org.intelehealth.cms.evidence.internal.DefaultEvidenceModule
import org.intelehealth.cms.evidence.internal.EvidenceUploadHandler
import kotlin.reflect.KClass

/** Registers the evidence module and its upload step; listed in META-INF/services so core finds it. */
internal class EvidenceModuleFactory : CmsModuleFactory<EvidenceModule> {
    override val id: ModuleId = ModuleId.EVIDENCE
    override val type: KClass<EvidenceModule> = EvidenceModule::class

    override fun create(deps: CoreDependencies): EvidenceModule = DefaultEvidenceModule(deps)

    override val provides: Set<KClass<*>> = setOf(EvidencePort::class)

    override fun outboxHandlers(deps: CoreDependencies): List<OutboxHandler> = listOf(EvidenceUploadHandler(deps))
}
