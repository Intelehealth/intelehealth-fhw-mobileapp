package org.intelehealth.cms.policy

import org.intelehealth.cms.core.CmsModuleFactory
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.policy.api.PolicyModule
import org.intelehealth.cms.policy.internal.DefaultPolicyModule
import kotlin.reflect.KClass

/** Registers the policy module; listed in META-INF/services so core finds it. */
internal class PolicyModuleFactory : CmsModuleFactory<PolicyModule> {
    override val id: ModuleId = ModuleId.POLICY
    override val type: KClass<PolicyModule> = PolicyModule::class

    override fun create(deps: CoreDependencies): PolicyModule = DefaultPolicyModule(deps)
}
