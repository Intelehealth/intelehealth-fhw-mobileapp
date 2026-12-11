package org.intelehealth.cms.core

import kotlin.reflect.KClass

/**
 * Creates a feature module. Each module ships one factory, listed in
 * META-INF/services/org.intelehealth.cms.core.CmsModuleFactory so core's registry
 * finds it, and gated against the config's modules.enabled.
 */
public interface CmsModuleFactory<T : CmsModule> {
    public val id: ModuleId

    /** The module's public interface, used by IntelehealthCms.require<T>(). */
    public val type: KClass<T>

    public fun create(deps: CoreDependencies): T
}
