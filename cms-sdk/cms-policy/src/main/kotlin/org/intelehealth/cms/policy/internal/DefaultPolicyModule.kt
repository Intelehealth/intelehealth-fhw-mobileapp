package org.intelehealth.cms.policy.internal

import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.policy.api.PolicyModule

/** TODO: implement the policy functions in its roadmap phase (architecture doc, "Build order"). */
internal class DefaultPolicyModule(
    @Suppress("unused", "UnusedPrivateProperty") private val deps: CoreDependencies,
) : PolicyModule {
    override val id: ModuleId = ModuleId.POLICY
}
