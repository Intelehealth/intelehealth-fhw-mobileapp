package org.intelehealth.cms.directory.internal

import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.directory.api.DirectoryModule

/** TODO: implement the directory functions in its roadmap phase (architecture doc, "Build order"). */
internal class DefaultDirectoryModule(
    @Suppress("unused", "UnusedPrivateProperty") private val deps: CoreDependencies,
) : DirectoryModule {
    override val id: ModuleId = ModuleId.DIRECTORY
}
