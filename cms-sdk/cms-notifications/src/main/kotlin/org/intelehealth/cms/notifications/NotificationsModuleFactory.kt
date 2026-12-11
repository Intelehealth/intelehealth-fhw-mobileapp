package org.intelehealth.cms.notifications

import org.intelehealth.cms.core.CmsModuleFactory
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.notifications.api.NotificationsModule
import org.intelehealth.cms.notifications.internal.DefaultNotificationsModule
import kotlin.reflect.KClass

/** Registers the notifications module; listed in META-INF/services so core finds it. */
internal class NotificationsModuleFactory : CmsModuleFactory<NotificationsModule> {
    override val id: ModuleId = ModuleId.NOTIFICATIONS
    override val type: KClass<NotificationsModule> = NotificationsModule::class

    override fun create(deps: CoreDependencies): NotificationsModule = DefaultNotificationsModule(deps)
}
