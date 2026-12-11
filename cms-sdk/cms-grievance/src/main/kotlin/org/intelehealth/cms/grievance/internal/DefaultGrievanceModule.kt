package org.intelehealth.cms.grievance.internal

import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.grievance.api.GrievanceModule

/** TODO: implement the grievance functions in its roadmap phase (architecture doc, "Build order"). */
internal class DefaultGrievanceModule(
    @Suppress("unused", "UnusedPrivateProperty") private val deps: CoreDependencies,
) : GrievanceModule {
    override val id: ModuleId = ModuleId.GRIEVANCE
}
