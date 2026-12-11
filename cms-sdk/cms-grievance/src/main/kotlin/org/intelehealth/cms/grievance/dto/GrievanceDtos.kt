package org.intelehealth.cms.grievance.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Provisional shapes until the OpenAPI files arrive (open question B23). Unknown response
// keys are ignored; requests carry only these keys because the API refuses unknown ones.

@Serializable
internal class SubmitGrievanceDto(
    @SerialName("user_id") val userId: String,
    val category: String,
    val subject: String,
    val description: String,
)

@Serializable
internal class GrievanceIdDto(
    @SerialName("user_id") val userId: String,
    @SerialName("grievance_id") val grievanceId: String,
)

@Serializable
internal class UserOnlyDto(
    @SerialName("user_id") val userId: String,
)

@Serializable
internal class CommunicationDto(
    @SerialName("user_id") val userId: String,
    @SerialName("grievance_id") val grievanceId: String,
    val message: String,
)

@Serializable
internal class UploadAttachmentDto(
    @SerialName("user_id") val userId: String,
    @SerialName("grievance_id") val grievanceId: String,
    @SerialName("file_name") val fileName: String,
    @SerialName("content_type") val contentType: String,
    @SerialName("content_base64") val contentBase64: String,
)

@Serializable
internal class AttachmentRequestDto(
    @SerialName("user_id") val userId: String,
    @SerialName("grievance_id") val grievanceId: String,
    @SerialName("attachment_id") val attachmentId: String,
)

@Serializable
internal class FeedbackDto(
    @SerialName("user_id") val userId: String,
    @SerialName("grievance_id") val grievanceId: String,
    val rating: Int,
    val comment: String? = null,
)

@Serializable
internal class IdResultDto(
    val id: String? = null,
    @SerialName("grievance_id") val grievanceId: String? = null,
    @SerialName("attachment_id") val attachmentId: String? = null,
    val status: String? = null,
)

@Serializable
internal class GrievanceDto(
    val id: String,
    val status: String = "",
    val category: String? = null,
    val subject: String? = null,
    val description: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    val communications: List<MessageDto> = emptyList(),
    val attachments: List<AttachmentInfoDto> = emptyList(),
)

@Serializable
internal class MessageDto(
    val sender: String? = null,
    val message: String = "",
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
internal class AttachmentInfoDto(
    val id: String,
    @SerialName("file_name") val fileName: String? = null,
    @SerialName("content_type") val contentType: String? = null,
)

@Serializable
internal class AttachmentDto(
    @SerialName("file_name") val fileName: String,
    @SerialName("content_type") val contentType: String,
    @SerialName("content_base64") val contentBase64: String,
)
