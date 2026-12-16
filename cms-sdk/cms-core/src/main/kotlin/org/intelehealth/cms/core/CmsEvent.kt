package org.intelehealth.cms.core

import kotlinx.coroutines.flow.SharedFlow

/**
 * Events the host app can react to (observe [IntelehealthCms.events]). Open: feature
 * modules add their own, e.g. ConsentSynced.
 */
public abstract class CmsEvent {
    public class ConfigChanged(
        public val config: ResolvedConfig,
    ) : CmsEvent()

    public object SignedOut : CmsEvent()

    /**
     * The CMS accepted an erasure for [principal] (rights erasure or wallet global erasure) and
     * the SDK deleted everything it held for them on the phone.
     */
    public class PrincipalDataErased(
        public val principal: PrincipalId,
        public val requestId: String,
    ) : CmsEvent() {
        override fun toString(): String = "PrincipalDataErased($requestId)"
    }

    public class LockedOut(
        public val untilEpochMillis: Long,
    ) : CmsEvent()

    public class OutboxItemSynced(
        public val ticketId: String,
        public val function: CmsFunction,
    ) : CmsEvent()

    public class OutboxItemFailed(
        public val ticketId: String,
        public val function: CmsFunction,
        public val error: CmsError,
    ) : CmsEvent()
}

@InternalCmsApi
public interface EventBus {
    public val events: SharedFlow<CmsEvent>

    public fun emit(event: CmsEvent)
}
