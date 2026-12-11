package org.intelehealth.cms.rights

import org.intelehealth.cms.core.CmsModuleFactory
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.rights.api.RightsModule
import org.intelehealth.cms.rights.internal.DefaultRightsModule
import kotlin.reflect.KClass

/** Registers the rights module; listed in META-INF/services so core finds it. */
internal class RightsModuleFactory : CmsModuleFactory<RightsModule> {
    override val id: ModuleId = ModuleId.RIGHTS
    override val type: KClass<RightsModule> = RightsModule::class

    override fun create(deps: CoreDependencies): RightsModule = DefaultRightsModule(deps)
}
