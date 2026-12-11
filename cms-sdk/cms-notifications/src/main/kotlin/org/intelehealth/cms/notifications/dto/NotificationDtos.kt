package org.intelehealth.cms.notifications.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Provisional shapes until the OpenAPI files arrive (open question B24).

@Serializable
internal class UserOnlyDto(
    @SerialName("user_id") val userId: String,
)

@Serializable
internal class NotificationIdDto(
    @SerialName("user_id") val userId: String,
    @SerialName("notification_id") val notificationId: String,
)

@Serializable
internal class AlertIdDto(
    @SerialName("user_id") val userId: String,
    @SerialName("alert_id") val alertId: String,
)

@Serializable
internal class NotifyAlertDto(
    @SerialName("user_id") val userId: String,
    @SerialName("alert_type") val alertType: String,
    val message: String,
)

@Serializable
internal class NotificationDto(
    val id: String,
    val title: String? = null,
    val message: String? = null,
    @SerialName("is_read") val isRead: Boolean = false,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
internal class AlertDto(
    val id: String,
    @SerialName("alert_type") val alertType: String? = null,
    val message: String? = null,
    val acknowledged: Boolean = false,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
internal class IdResultDto(
    val id: String? = null,
    @SerialName("alert_id") val alertId: String? = null,
)
