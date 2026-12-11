package org.intelehealth.cms.evidence.api

/** What the evidence is. */
@JvmInline
public value class EvidenceKind(
    public val value: String,
) {
    public companion object {
        public val AUDIO: EvidenceKind = EvidenceKind("consent-audio")
        public val ORDER_PHOTO: EvidenceKind = EvidenceKind("guardianship-order")
        public val WITNESSED_GESTURE: EvidenceKind = EvidenceKind("witnessed-gesture")
    }
}

/** Where the evidence is in its lifecycle. */
@JvmInline
public value class EvidenceState(
    public val value: String,
) {
    public companion object {
        /** Encrypted on the phone, not queued. */
        public val STORED: EvidenceState = EvidenceState("stored")

        /** Upload queued (or parked until the patient is bound). */
        public val QUEUED: EvidenceState = EvidenceState("queued")

        /** In S3; local copy kept until the host confirms the OpenMRS link. */
        public val UPLOADED: EvidenceState = EvidenceState("uploaded")

        /** Uploaded and linked; local copy deleted. */
        public val RELEASED: EvidenceState = EvidenceState("released")
    }
}

/** A saved piece of evidence. [sha256] is the hex SHA-256 of the exact bytes uploaded. */
public class Evidence
    @Suppress("LongParameterList") // one parameter per stored field
    internal constructor(
        public val id: String,
        public val kind: EvidenceKind,
        public val state: EvidenceState,
        public val mimeType: String?,
        public val sha256: String?,
        public val sizeBytes: Long,
        public val durationMillis: Long?,
        public val witnessName: String?,
        public val objectKey: String?,
        public val createdAtMillis: Long,
    ) {
        override fun toString(): String = "Evidence($id, ${kind.value}, ${state.value})"
    }

/** Result of queueing an upload. */
public class QueuedUpload internal constructor(
    public val objectKey: String,
    public val ticketId: String,
)

/** Outcome of the clip check: long enough and not mostly silent. */
public sealed class ClipQuality {
    public abstract val durationMillis: Long

    public val isAcceptable: Boolean get() = this is Acceptable

    public class Acceptable internal constructor(
        override val durationMillis: Long,
        public val silenceRatio: Double,
    ) : ClipQuality()

    public class TooShort internal constructor(
        override val durationMillis: Long,
        public val minimumMillis: Long,
    ) : ClipQuality()

    public class MostlySilent internal constructor(
        override val durationMillis: Long,
        public val silenceRatio: Double,
        public val maximumRatio: Double,
    ) : ClipQuality()
}
