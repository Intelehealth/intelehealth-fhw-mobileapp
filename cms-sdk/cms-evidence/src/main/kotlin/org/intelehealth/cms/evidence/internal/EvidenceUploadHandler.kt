package org.intelehealth.cms.evidence.internal

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.EvidenceUploadStep
import org.intelehealth.cms.core.OutboxHandler
import java.io.IOException

private val SUCCESS = 200..299
private const val HTTP_BAD_REQUEST = 400

/**
 * The queued upload step: asks the Intelehealth server (through the gateway) for a
 * pre-signed URL, then PUTs the decrypted bytes to S3 with the SHA-256 checksum header,
 * so S3 rejects a corrupted upload. Open question B7: the upload_url path and response.
 */
internal class EvidenceUploadHandler(
    private val deps: CoreDependencies,
    private val store: EvidenceStore = EvidenceStore(deps.vault),
) : OutboxHandler {
    override val function: CmsFunction = EvidenceUploadStep.FUNCTION

    override suspend fun handle(
        body: JsonObject,
        idempotencyKey: String,
    ): CmsResult<JsonElement> {
        val id = body.string(EvidenceUploadStep.EVIDENCE_ID) ?: return refused("upload step has no evidence id")
        val objectKey = body.string(EvidenceUploadStep.OBJECT_KEY) ?: return refused("upload step has no object key")
        val meta = store.meta(id) ?: return refused("evidence $id no longer exists")
        if (meta.uploaded) return CmsResult.Success(JsonNull)
        if (!deps.auth.isGateway) return refused("evidence uploads need AuthMode.Gateway")
        val bytes = store.data(id) ?: return refused("evidence $id has no readable file")
        return when (val target = requestUrl(meta, objectKey, bytes.size)) {
            is CmsResult.Failure -> target
            is CmsResult.Success -> upload(target.value, meta, bytes)
        }
    }

    private suspend fun requestUrl(
        meta: EvidenceMeta,
        objectKey: String,
        size: Int,
    ): CmsResult<UploadTarget> {
        val request =
            buildJsonObject {
                put("object_key", objectKey)
                put("content_type", meta.mimeType)
                put("content_length", size)
                put("checksum_sha256", meta.sha256Base64)
            }
        return when (val result = deps.client.call(UPLOAD_URL, request, idempotencyKey = null)) {
            // A 2xx that is not JSON (e.g. a proxy page): retried like a missing upload_url.
            is CmsResult.Failure ->
                if ((result.error as? CmsError.Other)?.code == CmsJson.UNPARSEABLE_RESPONSE) garbled() else result
            is CmsResult.Success -> UploadTarget.parse(result.value)
        }
    }

    private suspend fun upload(
        target: UploadTarget,
        meta: EvidenceMeta,
        bytes: ByteArray,
    ): CmsResult<JsonElement> {
        val headers =
            buildMap {
                meta.mimeType?.let { put("Content-Type", it) }
                meta.sha256Base64?.let { put("x-amz-checksum-sha256", it) }
                putAll(target.headers)
            }
        val status =
            try {
                deps.http.put(target.url, headers, bytes).status
            } catch (e: IOException) {
                return CmsResult.Failure(CmsError.Network(e))
            }
        return when (status) {
            in SUCCESS -> {
                store.update(meta.id) { it.uploaded = true }
                CmsResult.Success(JsonNull)
            }
            // A bad request (e.g. checksum mismatch) will not get better by retrying.
            HTTP_BAD_REQUEST -> CmsResult.Failure(CmsError.Other(status, "S3_REJECTED"))
            // An expired URL (403) or an S3 hiccup: retry; the next try gets a fresh URL.
            else -> CmsResult.Failure(CmsError.Server(status))
        }
    }

    private fun refused(reason: String): CmsResult<JsonElement> = CmsResult.Failure(CmsError.PolicyViolation(reason))

    private class UploadTarget(
        val url: String,
        val headers: Map<String, String>,
    ) {
        companion object {
            fun parse(json: JsonElement): CmsResult<UploadTarget> {
                val obj = json as? JsonObject
                val url = obj?.string("upload_url")
                val headers =
                    (obj?.get("headers") as? JsonObject)
                        ?.mapNotNull { (name, value) -> (value as? JsonPrimitive)?.contentOrNull?.let { name to it } }
                        ?.toMap()
                        .orEmpty()
                return when {
                    // A garbled answer (e.g. a proxy page) may be fixed next time: retry, so the
                    // consent queued behind this upload is not failed with it (B7).
                    url == null -> garbled()
                    // A plain-http URL would send the audio unencrypted: never retried into.
                    !url.startsWith("https://") -> CmsResult.Failure(CmsError.Other(HTTP_OK, "UPLOAD_URL_INSECURE"))
                    else -> CmsResult.Success(UploadTarget(url, headers))
                }
            }
        }
    }

    private companion object {
        const val HTTP_OK = 200
        const val HTTP_BAD_GATEWAY = 502

        /** Served by the Intelehealth server behind the gateway (architecture doc p.6). */
        val UPLOAD_URL = CmsFunction("evidence", "uploads", "upload_url")

        fun <T> garbled(): CmsResult<T> = CmsResult.Failure(CmsError.Server(HTTP_BAD_GATEWAY))
    }
}

private fun JsonObject.string(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content
