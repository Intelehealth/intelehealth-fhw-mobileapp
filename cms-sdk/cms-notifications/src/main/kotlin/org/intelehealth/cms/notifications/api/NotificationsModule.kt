package org.intelehealth.cms.notifications.api

import kotlinx.coroutines.flow.Flow
import org.intelehealth.cms.core.CmsModule
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.PrincipalId

/**
 * Notifications (informational, e.g. "your request was resolved") and alerts (need an
 * acknowledgement, e.g. a breach notice) for a data principal. Lists are cache first,
 * then refreshed.
 */
public interface NotificationsModule : CmsModule {
    public fun notifications(principal: PrincipalId): Flow<CmsResult<List<CmsNotification>>>

    public suspend fun markRead(
        principal: PrincipalId,
        notificationId: String,
    ): CmsResult<Unit>

    public fun alerts(principal: PrincipalId): Flow<CmsResult<List<CmsAlert>>>

    public suspend fun acknowledge(
        principal: PrincipalId,
        alertId: String,
    ): CmsResult<Unit>

    /** Raises an alert for the principal. Gateway mode only (health worker apps); else PolicyViolation. */
    public suspend fun notifyAlert(
        principal: PrincipalId,
        alert: NewAlert,
    ): CmsResult<String>
}

public class CmsNotification(
    public val id: String,
    public val title: String?,
    public val message: String?,
    public val read: Boolean,
    public val createdAt: String?,
) {
    override fun toString(): String = "CmsNotification($id, read=$read)"
}

public class CmsAlert(
    public val id: String,
    public val type: String?,
    public val message: String?,
    public val acknowledged: Boolean,
    public val createdAt: String?,
) {
    override fun toString(): String = "CmsAlert($id, acknowledged=$acknowledged)"
}

public class NewAlert(
    public val type: String,
    public val message: String,
)
