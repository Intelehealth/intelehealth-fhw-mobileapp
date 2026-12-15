package org.intelehealth.cms.evidence.internal

import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.intelehealth.cms.core.Binding
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.EvidenceInfo
import org.intelehealth.cms.core.EvidencePort
import org.intelehealth.cms.core.EvidenceUploadStep
import org.intelehealth.cms.core.FieldProblem
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.core.OutboxStatus
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.map
import org.intelehealth.cms.evidence.api.AudioRecorder
import org.intelehealth.cms.evidence.api.ClipPlayer
import org.intelehealth.cms.evidence.api.Evidence
import org.intelehealth.cms.evidence.api.EvidenceKind
import org.intelehealth.cms.evidence.api.EvidenceModule
import org.intelehealth.cms.evidence.api.EvidenceState
import org.intelehealth.cms.evidence.api.QueuedUpload
import org.intelehealth.cms.evidence.api.RecordedClip

@Suppress("TooManyFunctions") // implements both EvidenceModule (host app) and EvidencePort (cms-consent)
internal class DefaultEvidenceModule(
    private val deps: CoreDependencies,
    private val store: EvidenceStore = EvidenceStore(deps.vault),
    private val recorders: () -> AudioRecorder = {
        PcmAudioRecorder { samples, count ->
            val config = deps.config.value
            ClipQualityCheck.analyze(samples, count, SAMPLE_RATE, config.minClipSeconds, config.maxSilenceRatio)
        }
    },
    private val players: (ByteArray, Long) -> ClipPlayer = ::MediaClipPlayer,
) : EvidenceModule,
    EvidencePort {
    override val id: ModuleId = ModuleId.EVIDENCE

    override fun newRecorder(): AudioRecorder = recorders()

    override suspend fun saveClip(clip: RecordedClip): CmsResult<Evidence> {
        if (clip.isDiscarded) return refused("clip was discarded")
        if (!clip.quality.isAcceptable) return refused("clip failed the quality check; record again")
        val hash = Sha256(clip.wav)
        val meta =
            EvidenceMeta(
                id = deps.ids.newId(),
                kind = EvidenceKind.AUDIO.value,
                mimeType = Wav.MIME_TYPE,
                sha256Hex = hash.hex,
                sha256Base64 = hash.base64,
                sizeBytes = clip.wav.size.toLong(),
                durationMillis = clip.durationMillis,
                createdAtMillis = deps.clock.nowMillis(),
            )
        store.create(meta, clip.wav)
        clip.discard()
        return CmsResult.Success(meta.toEvidence())
    }

    override suspend fun savePhoto(
        bytes: ByteArray,
        mimeType: String,
    ): CmsResult<Evidence> {
        if (mimeType != JPEG) return invalid("mimeType", "must be $JPEG")
        if (bytes.size > deps.config.value.maxAttachmentBytes) return CmsResult.Failure(CmsError.AttachmentTooLarge)
        // A host-supplied photo may carry GPS and camera details; only the picture is kept.
        val photo = JpegMetadata.strip(bytes) ?: return invalid("bytes", "is not a readable JPEG")
        val hash = Sha256(photo)
        val meta =
            EvidenceMeta(
                id = deps.ids.newId(),
                kind = EvidenceKind.ORDER_PHOTO.value,
                mimeType = JPEG,
                sha256Hex = hash.hex,
                sha256Base64 = hash.base64,
                sizeBytes = photo.size.toLong(),
                createdAtMillis = deps.clock.nowMillis(),
            )
        store.create(meta, photo)
        return CmsResult.Success(meta.toEvidence())
    }

    override suspend fun recordWitnessedGesture(witnessName: String): CmsResult<Evidence> {
        if (!deps.pack.evidence.allowWitnessedGesture) {
            return refused("the ${deps.pack.id} pack does not accept a witnessed gesture")
        }
        val name = witnessName.trim()
        if (name.isEmpty()) return invalid("witnessName", "is required")
        val meta =
            EvidenceMeta(
                id = deps.ids.newId(),
                kind = EvidenceKind.WITNESSED_GESTURE.value,
                witnessName = name,
                createdAtMillis = deps.clock.nowMillis(),
            )
        store.create(meta, null)
        return CmsResult.Success(meta.toEvidence())
    }

    override suspend fun get(id: String): Evidence? = store.meta(id)?.toEvidence()

    override suspend fun player(id: String): CmsResult<ClipPlayer> {
        val meta = store.meta(id)?.takeIf { it.kind == EvidenceKind.AUDIO.value }
        val audio = meta?.let { store.data(it.id) } ?: return CmsResult.Failure(CmsError.NotFound)
        return CmsResult.Success(players(audio, meta.durationMillis ?: 0L))
    }

    override suspend fun queueUpload(
        id: String,
        patientUuid: String,
        principal: PrincipalId?,
        binding: Binding?,
    ): CmsResult<QueuedUpload> {
        val meta = store.meta(id) ?: return CmsResult.Failure(CmsError.NotFound)
        if (!meta.hasFile) return refused("a witnessed gesture has nothing to upload")
        // Released: uploaded, linked and the local copy deleted; there is nothing left to send.
        if (meta.state == EvidenceState.RELEASED) return refused("already uploaded and linked")
        val queued =
            meta.objectKey?.let { key ->
                meta.ticketId?.takeIf { stillQueued(it) }?.let { QueuedUpload(key, it) }
            }
        return queued?.let { CmsResult.Success(it) } ?: enqueue(meta, patientUuid, principal, binding)
    }

    /**
     * Whether an earlier upload ticket still stands. When accepting failed after the upload was
     * queued, the consent discarded it; queueing again must make a new one, or the retried consent
     * goes out and the audio never does.
     */
    private suspend fun stillQueued(ticketId: String): Boolean =
        when (deps.outbox.observe(ticketId).first()) {
            OutboxStatus.Discarded, is OutboxStatus.Failed -> false
            else -> true
        }

    override suspend fun confirmLinked(id: String): CmsResult<Unit> =
        if (store.update(id) { it.linked = true } == null) {
            CmsResult.Failure(CmsError.NotFound)
        } else {
            CmsResult.Success(Unit)
        }

    override suspend fun discard(id: String) {
        store.delete(id)
    }

    override suspend fun describeEvidence(id: String): EvidenceInfo? =
        store.meta(id)?.let { EvidenceInfo(it.id, it.kind, it.hasFile, it.witnessName) }

    override suspend fun queueEvidenceUpload(
        id: String,
        patientUuid: String,
        principal: PrincipalId?,
        binding: Binding?,
    ): CmsResult<String> = queueUpload(id, patientUuid, principal, binding).map { it.objectKey }

    override suspend fun confirmEvidenceLinked(id: String): CmsResult<Unit> = confirmLinked(id)

    override suspend fun discardEvidence(id: String): Unit = discard(id)

    override suspend fun unqueuedEvidence(createdBefore: Long): List<String> =
        store
            .all()
            .filter { it.state == EvidenceState.STORED && it.createdAtMillis < createdBefore }
            .map { it.id }

    private suspend fun enqueue(
        meta: EvidenceMeta,
        patientUuid: String,
        principal: PrincipalId?,
        binding: Binding?,
    ): CmsResult<QueuedUpload> {
        val key =
            try {
                ObjectKeys.build(
                    format = deps.config.value.evidenceKeyFormat,
                    kind = meta.kind,
                    createdAtMillis = meta.createdAtMillis,
                    patientUuid = patientUuid,
                    evidenceId = meta.id,
                )
            } catch (e: IllegalArgumentException) {
                return invalid("patientUuid", e.message.orEmpty())
            }
        val body =
            JsonObject(
                mapOf(
                    EvidenceUploadStep.EVIDENCE_ID to JsonPrimitive(meta.id),
                    EvidenceUploadStep.OBJECT_KEY to JsonPrimitive(key),
                ),
            )
        return when (val ticket = deps.outbox.enqueue(EvidenceUploadStep.FUNCTION, body, principal, binding)) {
            is CmsResult.Failure -> ticket
            is CmsResult.Success -> {
                store.update(meta.id) {
                    it.objectKey = key
                    it.ticketId = ticket.value.id
                }
                CmsResult.Success(QueuedUpload(key, ticket.value.id))
            }
        }
    }
}

private const val JPEG = "image/jpeg"

private fun <T> refused(reason: String): CmsResult<T> = CmsResult.Failure(CmsError.PolicyViolation(reason))

private fun <T> invalid(
    field: String,
    problem: String,
): CmsResult<T> = CmsResult.Failure(CmsError.Validation(listOf(FieldProblem(field, problem))))
