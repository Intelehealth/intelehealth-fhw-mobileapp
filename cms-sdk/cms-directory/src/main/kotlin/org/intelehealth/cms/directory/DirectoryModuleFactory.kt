package org.intelehealth.cms.directory

import org.intelehealth.cms.core.CmsModuleFactory
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.directory.api.DirectoryModule
import org.intelehealth.cms.directory.internal.DefaultDirectoryModule
import kotlin.reflect.KClass

/** Registers the directory module; listed in META-INF/services so core finds it. */
internal class DirectoryModuleFactory : CmsModuleFactory<DirectoryModule> {
    override val id: ModuleId = ModuleId.DIRECTORY
    override val type: KClass<DirectoryModule> = DirectoryModule::class

    override fun create(deps: CoreDependencies): DirectoryModule = DefaultDirectoryModule(deps)
}
