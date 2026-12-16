package org.intelehealth.cms.core

/**
 * What cms-consent needs from cms-evidence, so a consent session can queue and release
 * its evidence without a compile-time dependency between the two modules. The evidence
 * module provides it; find it with [CoreDependencies.capability].
 */
@InternalCmsApi
public interface EvidencePort {
    public suspend fun describeEvidence(id: String): EvidenceInfo?

    /** Queues the upload; returns the S3 object key. */
    public suspend fun queueEvidenceUpload(
        id: String,
        patientUuid: String,
        principal: PrincipalId?,
        binding: Binding?,
    ): CmsResult<String>

    public suspend fun confirmEvidenceLinked(id: String): CmsResult<Unit>

    public suspend fun discardEvidence(id: String)

    /** Evidence saved before [createdBefore] and never queued for upload: a candidate leftover. */
    public suspend fun unqueuedEvidence(createdBefore: Long): List<String> = emptyList()
}

/** Kind values match cms-evidence's EvidenceKind. */
@InternalCmsApi
public class EvidenceInfo(
    public val id: String,
    public val kind: String,
    public val hasFile: Boolean,
    /** Who saw a [WITNESSED_GESTURE]; null for other kinds. */
    public val witnessName: String? = null,
) {
    public companion object {
        public const val AUDIO: String = "consent-audio"
        public const val ORDER_PHOTO: String = "guardianship-order"
        public const val WITNESSED_GESTURE: String = "witnessed-gesture"
    }
}
