package org.intelehealth.cms.policy.api

import org.intelehealth.cms.core.ActivePolicy
import org.intelehealth.cms.core.CmsModule
import org.intelehealth.cms.core.CmsResult

/**
 * The fiduciary's active privacy policy: its version and the purposes a consent asks
 * about. Works offline from the last copy kept on the phone.
 */
public interface PolicyModule : CmsModule {
    /**
     * The active policy. With [refresh], asks the CMS first and falls back to the cached
     * copy when offline; without it, uses the cached copy when there is one.
     */
    public suspend fun activePolicy(refresh: Boolean = true): CmsResult<ActivePolicy>

    /** The last policy fetched, without a network call. */
    public suspend fun cachedPolicy(): ActivePolicy?
}
