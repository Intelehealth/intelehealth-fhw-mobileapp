package org.intelehealth.cms.jurisdiction

/** Is proof of consent required, in what form, and how is it checked, stored and deleted? */
public interface EvidencePolicy {
    /** Must assisted consent be backed by evidence (an audio clip or a witnessed gesture)? */
    public val required: Boolean

    /** Shortest accepted clip, in seconds. */
    public val minClipSeconds: Int

    /**
     * Largest share of a clip that may be silent (0.0 to 1.0). Default legal value;
     * the config may tighten it.
     */
    public val maxSilenceRatio: Double

    /** Hash stored with every evidence file, e.g. "SHA-256". */
    public val hashAlgorithm: String

    /** Evidence must be encrypted while it is on the device. */
    public val encryptAtRest: Boolean

    /** A witnessed gesture may replace audio when the person cannot speak. */
    public val allowWitnessedGesture: Boolean

    /** Delete the local copy only after the upload is acknowledged and linked to the patient record. */
    public val deleteLocalCopyAfterLink: Boolean
}
