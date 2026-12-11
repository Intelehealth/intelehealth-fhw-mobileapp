package org.intelehealth.cms.core

/**
 * Contract every feature module implements. Feature modules depend only on
 * cms-core, never on each other.
 */
public interface CmsModule {
    public val id: ModuleId

    /** Called when the remote config changes. */
    public fun onConfigChanged(config: ResolvedConfig) {}
}
