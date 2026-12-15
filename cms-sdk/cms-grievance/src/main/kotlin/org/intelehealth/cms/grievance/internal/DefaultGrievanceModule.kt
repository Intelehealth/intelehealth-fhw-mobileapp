package org.intelehealth.cms.grievance.internal

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.serializer
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.base64ToBytes
import org.intelehealth.cms.core.cacheThenRefresh
import org.intelehealth.cms.core.callTyped
import org.intelehealth.cms.core.listItems
import org.intelehealth.cms.core.toBase64
import org.intelehealth.cms.grievance.api.Attachment
import org.intelehealth.cms.grievance.api.AttachmentInfo
import org.intelehealth.cms.grievance.api.Grievance
import org.intelehealth.cms.grievance.api.GrievanceMessage
import org.intelehealth.cms.grievance.api.GrievanceModule
import org.intelehealth.cms.grievance.api.GrievanceRef
import org.intelehealth.cms.grievance.api.GrievanceSummary
import org.intelehealth.cms.grievance.api.NewGrievance
import org.intelehealth.cms.grievance.dto.AttachmentDto
import org.intelehealth.cms.grievance.dto.AttachmentRequestDto
import org.intelehealth.cms.grievance.dto.CommunicationDto
import org.intelehealth.cms.grievance.dto.FeedbackDto
import org.intelehealth.cms.grievance.dto.GrievanceDto
import org.intelehealth.cms.grievance.dto.GrievanceIdDto
import org.intelehealth.cms.grievance.dto.IdResultDto
import org.intelehealth.cms.grievance.dto.SubmitGrievanceDto
import org.intelehealth.cms.grievance.dto.UploadAttachmentDto
import org.intelehealth.cms.grievance.dto.UserOnlyDto

internal class DefaultGrievanceModule(
    private val deps: CoreDependencies,
) : GrievanceModule {
    override val id: ModuleId = ModuleId.GRIEVANCE

    override suspend fun submit(
        principal: PrincipalId,
        grievance: NewGrievance,
    ): CmsResult<GrievanceRef> {
        if (!deps.pack.grievance.inAppRedressal) return refused()
        if (grievance.subject.isBlank() || grievance.description.isBlank()) {
            return invalid("a grievance needs a subject and a description")
        }
        val body = SubmitGrievanceDto(principal.value, grievance.category, grievance.subject, grievance.description)
        return deps.client.callTyped<SubmitGrievanceDto, IdResultDto>(SUBMIT, body).withId(IdResultDto::grievanceId) {
            GrievanceRef(it, status.orEmpty())
        }
    }

    override suspend fun grievance(
        principal: PrincipalId,
        grievanceId: String,
    ): CmsResult<Grievance> {
        if (!deps.pack.grievance.inAppRedressal) return refused()
        val result = deps.client.call(GET, json(GrievanceIdDto(principal.value, grievanceId)))
        return result.decode(GrievanceDto.serializer()) { it.toModel() }
    }

    override fun grievances(principal: PrincipalId): Flow<CmsResult<List<GrievanceSummary>>> {
        if (!deps.pack.grievance.inAppRedressal) return flowOf(refused())
        return deps.cacheThenRefresh("grievance.list", principal, LIST, json(UserOnlyDto(principal.value))) { json ->
            decodeList(json)?.map { GrievanceSummary(it.id, it.status, it.subject, it.createdAt) }
        }
    }

    override suspend fun addMessage(
        principal: PrincipalId,
        grievanceId: String,
        message: String,
    ): CmsResult<Unit> {
        if (!deps.pack.grievance.inAppRedressal) return refused()
        if (message.isBlank()) return invalid("empty message")
        return deps.client.call(COMMUNICATE, json(CommunicationDto(principal.value, grievanceId, message))).unit()
    }

    override suspend fun attach(
        principal: PrincipalId,
        grievanceId: String,
        attachment: Attachment,
    ): CmsResult<String> {
        if (!deps.pack.grievance.inAppRedressal) return refused()
        if (attachment.type !in allowedTypes) return invalid("attachment type not allowed")
        if (attachment.bytes.size > maxBytes) return CmsResult.Failure(CmsError.AttachmentTooLarge)
        val file = attachment
        val body = UploadAttachmentDto(principal.value, grievanceId, file.fileName, file.type, file.bytes.toBase64())
        return deps.client.callTyped<UploadAttachmentDto, IdResultDto>(UPLOAD, body).withId(IdResultDto::attachmentId) {
            it
        }
    }

    override suspend fun attachment(
        principal: PrincipalId,
        grievanceId: String,
        attachmentId: String,
    ): CmsResult<Attachment> {
        if (!deps.pack.grievance.inAppRedressal) return refused()
        val body = json(AttachmentRequestDto(principal.value, grievanceId, attachmentId))
        return when (val file = deps.client.call(GET_ATTACHMENT, body).decode(AttachmentDto.serializer()) { it }) {
            is CmsResult.Failure -> file
            is CmsResult.Success -> checkedDownload(file.value)
        }
    }

    override suspend fun feedback(
        principal: PrincipalId,
        grievanceId: String,
        rating: Int,
        comment: String?,
    ): CmsResult<Unit> {
        if (!deps.pack.grievance.inAppRedressal) return refused()
        if (rating !in RATINGS) return invalid("rating must be 1 to 5")
        return deps.client.call(FEEDBACK, json(FeedbackDto(principal.value, grievanceId, rating, comment))).unit()
    }

    /** The same type and size rules as uploads; the size is checked before decoding. */
    private fun checkedDownload(file: AttachmentDto): CmsResult<Attachment> {
        val padding = file.contentBase64.takeLast(2).count { it == '=' }
        val size = file.contentBase64.length / BASE64_CHARS_PER_BLOCK * BYTES_PER_BLOCK - padding
        val allowed = file.contentType.lowercase() in allowedTypes
        val bytes = if (!allowed || size > maxBytes) null else base64ToBytes(file.contentBase64)
        return when {
            !allowed -> invalid("attachment type not allowed")
            size > maxBytes -> CmsResult.Failure(CmsError.AttachmentTooLarge)
            bytes == null -> unreadable()
            else -> CmsResult.Success(Attachment(file.fileName, file.contentType, bytes))
        }
    }

    private val allowedTypes: Set<String> get() = deps.pack.grievance.allowedAttachmentTypes
    private val maxBytes: Long get() = deps.config.value.maxAttachmentBytes

    private fun refused(): CmsResult.Failure =
        CmsResult.Failure(CmsError.PolicyViolation("no in-app grievance redressal in ${deps.pack.id}"))

    private companion object {
        val RATINGS = 1..5
        const val BASE64_CHARS_PER_BLOCK = 4L
        const val BYTES_PER_BLOCK = 3L

        // Paths inferred from the architecture doc (open question B1).
        val SUBMIT = CmsFunction("grievance", "grievances", "submit_grievance")
        val GET = CmsFunction("grievance", "grievances", "get_grievance")
        val LIST = CmsFunction("grievance", "grievances", "list_user_grievances")
        val COMMUNICATE = CmsFunction("grievance", "grievances", "add_grievance_communication")
        val UPLOAD = CmsFunction("grievance", "attachments", "upload_grievance_attachment")
        val GET_ATTACHMENT = CmsFunction("grievance", "attachments", "get_grievance_attachment")
        val FEEDBACK = CmsFunction("grievance", "grievances", "submit_grievance_feedback")
    }
}

private inline fun <reified T> json(value: T): JsonElement = CmsJson.json.encodeToJsonElement(serializer<T>(), value)

private fun invalid(reason: String): CmsResult.Failure = CmsResult.Failure(CmsError.PolicyViolation(reason))

private fun unreadable(): CmsResult.Failure = CmsResult.Failure(CmsError.Other(HTTP_OK, CmsJson.UNPARSEABLE_RESPONSE))

private fun CmsResult<JsonElement>.unit(): CmsResult<Unit> =
    when (this) {
        is CmsResult.Failure -> this
        is CmsResult.Success -> CmsResult.Success(Unit)
    }

/** The response's id ([preferred] first, then `id`); a success without one is unreadable. */
private fun <T> CmsResult<IdResultDto>.withId(
    preferred: (IdResultDto) -> String?,
    build: IdResultDto.(String) -> T,
): CmsResult<T> =
    when (this) {
        is CmsResult.Failure -> this
        is CmsResult.Success -> {
            val id = preferred(value) ?: value.id
            if (id == null) unreadable() else CmsResult.Success(value.build(id))
        }
    }

private fun <D, T> CmsResult<JsonElement>.decode(
    serializer: KSerializer<D>,
    toModel: (D) -> T,
): CmsResult<T> =
    when (this) {
        is CmsResult.Failure -> this
        is CmsResult.Success -> {
            // Some functions wrap the object, e.g. { "grievance": { ... } }.
            val element = (value as? JsonObject)?.values?.singleOrNull() as? JsonObject ?: value
            parse(serializer, element)?.let { CmsResult.Success(toModel(it)) }
                ?: parse(serializer, value)?.let { CmsResult.Success(toModel(it)) }
                ?: unreadable()
        }
    }

private fun <D> parse(
    serializer: KSerializer<D>,
    element: JsonElement,
): D? =
    try {
        CmsJson.json.decodeFromJsonElement(serializer, element)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

private fun decodeList(json: JsonElement): List<GrievanceDto>? =
    json.listItems()?.let { parse(ListSerializer(GrievanceDto.serializer()), it) }

private fun GrievanceDto.toModel(): Grievance =
    Grievance(
        id = id,
        status = status,
        category = category,
        subject = subject,
        description = description,
        createdAt = createdAt,
        messages = communications.map { GrievanceMessage(it.sender, it.message, it.createdAt) },
        attachments = attachments.map { AttachmentInfo(it.id, it.fileName, it.contentType) },
    )

private const val HTTP_OK = 200

/** Content types compare case-insensitively ("IMAGE/PNG" is "image/png"). */
private val Attachment.type: String get() = contentType.lowercase()
