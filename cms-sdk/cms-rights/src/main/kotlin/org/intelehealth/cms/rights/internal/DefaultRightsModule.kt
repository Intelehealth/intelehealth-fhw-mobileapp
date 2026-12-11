package org.intelehealth.cms.rights.internal

import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.rights.api.RightsModule

/** TODO: implement the rights functions in its roadmap phase (architecture doc, "Build order"). */
internal class DefaultRightsModule(
    @Suppress("unused", "UnusedPrivateProperty") private val deps: CoreDependencies,
) : RightsModule {
    override val id: ModuleId = ModuleId.RIGHTS
}
