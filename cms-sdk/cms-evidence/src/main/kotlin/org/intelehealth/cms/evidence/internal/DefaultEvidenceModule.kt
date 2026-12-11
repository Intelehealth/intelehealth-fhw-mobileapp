package org.intelehealth.cms.evidence.internal

import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.evidence.api.EvidenceModule

/** TODO: implement the evidence functions in its roadmap phase (architecture doc, "Build order"). */
internal class DefaultEvidenceModule(
    @Suppress("unused", "UnusedPrivateProperty") private val deps: CoreDependencies,
) : EvidenceModule {
    override val id: ModuleId = ModuleId.EVIDENCE
}
