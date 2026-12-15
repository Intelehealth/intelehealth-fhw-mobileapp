package org.intelehealth.cms.evidence.api

import org.intelehealth.cms.core.Binding
import org.intelehealth.cms.core.CmsModule
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.PrincipalId

/**
 * Consent evidence: the audio clip, the guardianship order photo, or a witnessed
 * gesture for a patient who cannot speak.
 *
 * Lifecycle: record → check → save (encrypted, hashed) → queueUpload (parked until the
 * patient is bound) → uploaded to S3 → confirmLinked (host stored the link in OpenMRS)
 * → local copy deleted. A refused consent calls [discard], which leaves no trace.
 */
public interface EvidenceModule : CmsModule {
    /** A recorder for one clip. The host app must hold RECORD_AUDIO. */
    public fun newRecorder(): AudioRecorder

    /** Encrypts and keeps a clip that passed the quality check; refuses one that did not. */
    public suspend fun saveClip(clip: RecordedClip): CmsResult<Evidence>

    /**
     * Encrypts and keeps a JPEG photo, e.g. the lawful guardian's order. EXIF (GPS, camera),
     * XMP and comments are removed first; another image type or an unreadable JPEG is refused.
     */
    public suspend fun savePhoto(
        bytes: ByteArray,
        mimeType: String,
    ): CmsResult<Evidence>

    /** Evidence for a patient who cannot speak: the witness's name replaces audio. */
    public suspend fun recordWitnessedGesture(witnessName: String): CmsResult<Evidence>

    public suspend fun get(id: String): Evidence?

    /** Plays a saved clip from its encrypted copy, so the health worker can check it. */
    public suspend fun player(id: String): CmsResult<ClipPlayer>

    /**
     * Queues the S3 upload. Give [binding] while the patient has no OpenMRS ID yet: the
     * upload stays parked until the binding is released. The object key is fixed now,
     * so it can go into the consent's proof metadata.
     */
    public suspend fun queueUpload(
        id: String,
        patientUuid: String,
        principal: PrincipalId?,
        binding: Binding?,
    ): CmsResult<QueuedUpload>

    /**
     * The host app stored the consent link in OpenMRS. The local copy is deleted now if
     * the upload is done, otherwise as soon as it is.
     */
    public suspend fun confirmLinked(id: String): CmsResult<Unit>

    /** Deletes the evidence now, e.g. when consent is refused or the session is restarted. */
    public suspend fun discard(id: String)
}
