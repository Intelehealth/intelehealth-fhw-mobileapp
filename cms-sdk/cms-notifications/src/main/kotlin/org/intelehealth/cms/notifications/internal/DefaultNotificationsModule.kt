package org.intelehealth.cms.notifications.internal

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.serializer
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.cacheThenRefresh
import org.intelehealth.cms.core.callTyped
import org.intelehealth.cms.core.listItems
import org.intelehealth.cms.notifications.api.CmsAlert
import org.intelehealth.cms.notifications.api.CmsNotification
import org.intelehealth.cms.notifications.api.NewAlert
import org.intelehealth.cms.notifications.api.NotificationsModule
import org.intelehealth.cms.notifications.dto.AlertDto
import org.intelehealth.cms.notifications.dto.AlertIdDto
import org.intelehealth.cms.notifications.dto.IdResultDto
import org.intelehealth.cms.notifications.dto.NotificationDto
import org.intelehealth.cms.notifications.dto.NotificationIdDto
import org.intelehealth.cms.notifications.dto.NotifyAlertDto
import org.intelehealth.cms.notifications.dto.UserOnlyDto

internal class DefaultNotificationsModule(
    private val deps: CoreDependencies,
) : NotificationsModule {
    override val id: ModuleId = ModuleId.NOTIFICATIONS

    override fun notifications(principal: PrincipalId): Flow<CmsResult<List<CmsNotification>>> =
        deps.cacheThenRefresh(NOTIFICATIONS_KEY, principal, LIST_NOTIFICATIONS, json(UserOnlyDto(principal.value))) {
            decodeList(it, NotificationDto.serializer())?.map { n ->
                CmsNotification(n.id, n.title, n.message, n.isRead, n.createdAt)
            }
        }

    override suspend fun markRead(
        principal: PrincipalId,
        notificationId: String,
    ): CmsResult<Unit> {
        val result = deps.client.call(MARK_READ, json(NotificationIdDto(principal.value, notificationId))).unit()
        // The cached list still shows it unread; clear it so the next read waits for the CMS.
        if (result is CmsResult.Success) deps.cache.write(NOTIFICATIONS_KEY, principal, JsonNull)
        return result
    }

    override fun alerts(principal: PrincipalId): Flow<CmsResult<List<CmsAlert>>> =
        deps.cacheThenRefresh(ALERTS_KEY, principal, LIST_ALERTS, json(UserOnlyDto(principal.value))) {
            decodeList(it, AlertDto.serializer())?.map { a ->
                CmsAlert(a.id, a.alertType, a.message, a.acknowledged, a.createdAt)
            }
        }

    override suspend fun acknowledge(
        principal: PrincipalId,
        alertId: String,
    ): CmsResult<Unit> {
        val result = deps.client.call(ACKNOWLEDGE, json(AlertIdDto(principal.value, alertId))).unit()
        if (result is CmsResult.Success) deps.cache.write(ALERTS_KEY, principal, JsonNull)
        return result
    }

    override suspend fun notifyAlert(
        principal: PrincipalId,
        alert: NewAlert,
    ): CmsResult<String> {
        val problem =
            when {
                // A principal app must not raise alerts on its own account; only health worker apps do.
                !deps.auth.isGateway -> "alerts are raised only in gateway mode"
                alert.type.isBlank() || alert.message.isBlank() -> "an alert needs a type and a message"
                else -> null
            }
        if (problem != null) return CmsResult.Failure(CmsError.PolicyViolation(problem))
        val body = NotifyAlertDto(principal.value, alert.type, alert.message)
        return when (val result = deps.client.callTyped<NotifyAlertDto, IdResultDto>(NOTIFY, body)) {
            is CmsResult.Failure -> result
            is CmsResult.Success -> {
                val id = result.value.alertId ?: result.value.id
                if (id == null) unreadable() else CmsResult.Success(id)
            }
        }
    }

    private companion object {
        const val NOTIFICATIONS_KEY = "notifications.list"
        const val ALERTS_KEY = "notifications.alerts"

        // Paths inferred from the architecture doc (open question B1).
        val LIST_NOTIFICATIONS = CmsFunction("notifications", "notifications", "list_notifications")
        val MARK_READ = CmsFunction("notifications", "notifications", "mark_notification_read")
        val LIST_ALERTS = CmsFunction("notifications", "alerts", "list_alerts")
        val ACKNOWLEDGE = CmsFunction("notifications", "alerts", "acknowledge_alert")
        val NOTIFY = CmsFunction("notifications", "alerts", "notify_alert")
    }
}

private inline fun <reified T> json(value: T): JsonElement = CmsJson.json.encodeToJsonElement(serializer<T>(), value)

private fun unreadable(): CmsResult.Failure = CmsResult.Failure(CmsError.Other(HTTP_OK, CmsJson.UNPARSEABLE_RESPONSE))

private fun CmsResult<JsonElement>.unit(): CmsResult<Unit> =
    when (this) {
        is CmsResult.Failure -> this
        is CmsResult.Success -> CmsResult.Success(Unit)
    }

private fun <D> decodeList(
    json: JsonElement,
    serializer: KSerializer<D>,
): List<D>? {
    val items = json.listItems() ?: return null
    return try {
        CmsJson.json.decodeFromJsonElement(ListSerializer(serializer), items)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}

private const val HTTP_OK = 200
