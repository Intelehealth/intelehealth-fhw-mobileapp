package org.intelehealth.cms.evidence.api

import kotlinx.coroutines.flow.StateFlow
import org.intelehealth.cms.core.CmsResult

/**
 * Records one consent clip (16 kHz mono). Audio stays in memory while recording and is
 * written to disk only encrypted, by [EvidenceModule.saveClip].
 */
public interface AudioRecorder {
    public val isRecording: StateFlow<Boolean>

    public val elapsedMillis: StateFlow<Long>

    /** Input level from 0 to 1, for a level meter. */
    public val level: StateFlow<Float>

    /** Fails when the microphone is busy or RECORD_AUDIO is not granted. */
    public fun start(): CmsResult<Unit>

    /** Stops and returns the clip with its quality check. Recording stops by itself at the maximum length. */
    public suspend fun stop(): CmsResult<RecordedClip>

    /** Stops and throws the audio away. */
    public fun cancel()
}

/** A clip still in memory. Save it, or [discard] it to re-record. */
public class RecordedClip internal constructor(
    internal var wav: ByteArray,
    public val durationMillis: Long,
    public val quality: ClipQuality,
) {
    public var isDiscarded: Boolean = false
        private set

    /** Overwrites the audio in memory. */
    public fun discard() {
        wav.fill(0)
        wav = ByteArray(0)
        isDiscarded = true
    }
}

/** Plays a saved clip. Call [release] when done. */
public interface ClipPlayer {
    public val isPlaying: StateFlow<Boolean>

    public val durationMillis: Long

    public fun play()

    public fun pause()

    /** Back to the start. */
    public fun stop()

    public fun release()
}
