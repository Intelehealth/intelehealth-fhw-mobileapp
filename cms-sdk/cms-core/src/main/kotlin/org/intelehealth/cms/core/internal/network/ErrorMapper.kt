package org.intelehealth.cms.core.internal.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.FieldProblem

private const val HTTP_BAD_REQUEST = 400
private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_FORBIDDEN = 403
private const val HTTP_NOT_FOUND = 404
private const val HTTP_CONFLICT = 409
private const val HTTP_GONE = 410
private const val HTTP_TOO_LARGE = 413
private const val HTTP_TOO_MANY_REQUESTS = 429
private const val MILLIS_PER_SECOND = 1000L
private val SERVER_ERRORS = 500..599

/** The CMS error body: one shape for every error. */
@Serializable
internal class ErrorBody(
    val timestamp: String? = null,
    val status: Int? = null,
    val error: String? = null,
    val message: String? = null,
    val path: String? = null,
)

/** Maps HTTP failures to [CmsError] (architecture doc, "Error model"). */
internal object ErrorMapper {
    private val json = Json { ignoreUnknownKeys = true }

    fun fromResponse(
        status: Int,
        body: String,
        headers: Map<String, String>,
        nowMillis: Long,
        fallbackLockSeconds: Int,
    ): CmsError {
        val parsed = parse(body)
        return when (status) {
            HTTP_BAD_REQUEST -> CmsError.Validation(problems(parsed?.message))
            HTTP_UNAUTHORIZED -> CmsError.Unauthenticated
            HTTP_FORBIDDEN -> CmsError.Forbidden
            HTTP_NOT_FOUND -> CmsError.NotFound
            HTTP_CONFLICT -> CmsError.Conflict(parsed?.error)
            HTTP_GONE -> CmsError.AttachmentGone
            HTTP_TOO_LARGE -> CmsError.AttachmentTooLarge
            HTTP_TOO_MANY_REQUESTS -> {
                val seconds = headers["retry-after"]?.trim()?.toLongOrNull() ?: fallbackLockSeconds.toLong()
                CmsError.LockedOut(nowMillis + seconds * MILLIS_PER_SECOND)
            }
            in SERVER_ERRORS -> CmsError.Server(status)
            else -> CmsError.Other(status, parsed?.error)
        }
    }

    /** Splits "field: problem; other: problem" into [FieldProblem]s, for developers and logs. */
    fun problems(message: String?): List<FieldProblem> =
        message
            .orEmpty()
            .split(';', '\n')
            .map(String::trim)
            .filter(String::isNotEmpty)
            .map { part ->
                val colon = part.indexOf(':')
                if (colon > 0) {
                    FieldProblem(part.substring(0, colon).trim(), part.substring(colon + 1).trim())
                } else {
                    FieldProblem(null, part)
                }
            }

    /** Compact form kept with a failed outbox item. */
    fun toStored(error: CmsError): Pair<String, Int?> =
        error.key to
            when (error) {
                is CmsError.Server -> error.status
                is CmsError.Other -> error.status
                else -> null
            }

    fun fromStored(
        key: String?,
        status: Int?,
    ): CmsError =
        when (key) {
            "validation" -> CmsError.Validation(emptyList())
            "unauthenticated" -> CmsError.Unauthenticated
            "forbidden" -> CmsError.Forbidden
            "not_found" -> CmsError.NotFound
            "conflict" -> CmsError.Conflict(null)
            "attachment_gone" -> CmsError.AttachmentGone
            "attachment_too_large" -> CmsError.AttachmentTooLarge
            "server" -> CmsError.Server(status ?: 0)
            "network" -> CmsError.Network(null)
            "policy_violation" -> CmsError.PolicyViolation("stored")
            else -> CmsError.Other(status ?: 0, key)
        }

    private fun parse(body: String): ErrorBody? =
        if (body.isBlank()) {
            null
        } else {
            try {
                json.decodeFromString(ErrorBody.serializer(), body)
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }
}
