package org.intelehealth.cms.core

/**
 * Contract every feature module implements. Feature modules depend only on
 * cms-core, never on each other.
 */
public interface CmsModule {
    public val id: ModuleId

    /** Called when the remote config changes. */
    public fun onConfigChanged(config: ResolvedConfig) {}

    /**
     * The CMS accepted an erasure for [principal]: delete everything this module keeps for
     * them on the phone (vault files, records). Core has already cleared the cache and outbox.
     */
    public suspend fun onPrincipalErased(principal: PrincipalId) {}

    /**
     * Runs once per app start, in the background: remove what an interrupted session left behind
     * (e.g. the app was stopped between recording and accepting a consent).
     */
    public suspend fun cleanUp() {}
}
