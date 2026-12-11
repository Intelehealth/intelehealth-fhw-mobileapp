package org.intelehealth.cms.notifications.internal

import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.notifications.api.NotificationsModule

/** TODO: implement the notifications functions in its roadmap phase (architecture doc, "Build order"). */
internal class DefaultNotificationsModule(
    @Suppress("unused", "UnusedPrivateProperty") private val deps: CoreDependencies,
) : NotificationsModule {
    override val id: ModuleId = ModuleId.NOTIFICATIONS
}
