package org.intelehealth.cms.jurisdiction.india

import org.intelehealth.cms.jurisdiction.EvidencePolicy

private const val MIN_CLIP_SECONDS = 15

// "Not mostly silent": no more than half of the clip may be silence. Config may tighten it.
private const val MAX_SILENCE_RATIO = 0.5

/**
 * Audio clip of at least 15 seconds, not mostly silent, encrypted on the device and
 * hashed with SHA-256; witnessed gesture if the patient cannot speak; local copy
 * deleted only after the upload is linked in OpenMRS.
 */
internal object DpdpEvidencePolicy : EvidencePolicy {
    override val required: Boolean = true
    override val minClipSeconds: Int = MIN_CLIP_SECONDS
    override val maxSilenceRatio: Double = MAX_SILENCE_RATIO
    override val hashAlgorithm: String = "SHA-256"
    override val encryptAtRest: Boolean = true
    override val allowWitnessedGesture: Boolean = true
    override val deleteLocalCopyAfterLink: Boolean = true
}
