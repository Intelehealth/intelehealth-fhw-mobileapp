package org.intelehealth.cms.java

import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.java.internal.JavaRunner
import org.intelehealth.cms.notifications.api.CmsAlert
import org.intelehealth.cms.notifications.api.CmsNotification
import org.intelehealth.cms.notifications.api.NewAlert
import org.intelehealth.cms.notifications.api.NotificationsModule

/** [NotificationsModule] for Java callers. */
public class JavaNotifications internal constructor(
    private val module: NotificationsModule,
    private val runner: JavaRunner,
) {
    public fun notifications(
        principalId: String,
        listener: CmsListener<CmsResult<List<CmsNotification>>>,
    ): CmsTask = runner.collect(module.notifications(PrincipalId(principalId)), listener)

    public fun markRead(
        principalId: String,
        notificationId: String,
        callback: CmsCallback<Unit>,
    ): CmsTask = runner.call(callback) { module.markRead(PrincipalId(principalId), notificationId) }

    public fun alerts(
        principalId: String,
        listener: CmsListener<CmsResult<List<CmsAlert>>>,
    ): CmsTask = runner.collect(module.alerts(PrincipalId(principalId)), listener)

    public fun acknowledge(
        principalId: String,
        alertId: String,
        callback: CmsCallback<Unit>,
    ): CmsTask = runner.call(callback) { module.acknowledge(PrincipalId(principalId), alertId) }

    public fun notifyAlert(
        principalId: String,
        alert: NewAlert,
        callback: CmsCallback<String>,
    ): CmsTask = runner.call(callback) { module.notifyAlert(PrincipalId(principalId), alert) }
}
