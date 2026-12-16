package org.intelehealth.cms.core

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Runs a device-side outbox item ([CmsFunction.isLocal]) instead of a CMS call, so a
 * step such as an S3 upload keeps its place in the ordered queue: an evidence upload
 * queued before record_consent always runs first. Errors follow the outbox rules:
 * retryable ones hold the principal's queue, others mark the item failed.
 */
@InternalCmsApi
public interface OutboxHandler {
    public val function: CmsFunction

    public suspend fun handle(
        body: JsonObject,
        idempotencyKey: String,
    ): CmsResult<JsonElement>
}

/** The evidence upload step, shared so cms-consent can queue it without depending on cms-evidence. */
@InternalCmsApi
public object EvidenceUploadStep {
    public val FUNCTION: CmsFunction = CmsFunction.local("evidence", "upload")
    public const val EVIDENCE_ID: String = "evidence_id"
    public const val OBJECT_KEY: String = "object_key"
}
