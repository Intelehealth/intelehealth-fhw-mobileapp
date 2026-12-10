package org.intelehealth.cms.core

/**
 * Creates a feature module. Each module ships one factory, which core's
 * ModuleRegistry discovers and gates against the config's modules.enabled.
 */
public interface CmsModuleFactory<T : CmsModule> {
    public val id: ModuleId

    public fun create(deps: CoreDependencies): T
}
