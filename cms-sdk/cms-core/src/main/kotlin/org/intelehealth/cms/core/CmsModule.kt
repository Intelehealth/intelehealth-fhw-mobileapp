package org.intelehealth.cms.core

/**
 * Contract every feature module implements. Feature modules depend only on
 * cms-core, never on each other.
 *
 * TODO(phase 3): add onConfigChanged(ResolvedConfig) and CmsModuleFactory
 * once ConfigResolver and ModuleRegistry exist.
 */
public interface CmsModule {
    public val id: ModuleId
}
