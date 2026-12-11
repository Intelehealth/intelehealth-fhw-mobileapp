package org.intelehealth.cms.grievance

import org.intelehealth.cms.core.CmsModuleFactory
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.grievance.api.GrievanceModule
import org.intelehealth.cms.grievance.internal.DefaultGrievanceModule
import kotlin.reflect.KClass

/** Registers the grievance module; listed in META-INF/services so core finds it. */
internal class GrievanceModuleFactory : CmsModuleFactory<GrievanceModule> {
    override val id: ModuleId = ModuleId.GRIEVANCE
    override val type: KClass<GrievanceModule> = GrievanceModule::class

    override fun create(deps: CoreDependencies): GrievanceModule = DefaultGrievanceModule(deps)
}
