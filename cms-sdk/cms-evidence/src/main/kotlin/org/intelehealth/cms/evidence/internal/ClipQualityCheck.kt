package org.intelehealth.cms.evidence.internal

import org.intelehealth.cms.evidence.api.ClipQuality
import kotlin.math.sqrt

private const val MILLIS_PER_SECOND = 1000L
private const val FRAME_MILLIS = 20

/**
 * Root-mean-square level below which a 20 ms frame counts as silent: about -36 dBFS
 * for 16-bit audio. Speech close to a phone microphone is well above it; a quiet room
 * is below it.
 */
internal const val SILENCE_RMS: Double = 500.0

/**
 * The workflow's clip check: at least the minimum length, and not mostly silent.
 * Limits come from config, which can tighten but never loosen the pack's values.
 */
internal object ClipQualityCheck {
    fun analyze(
        samples: ShortArray,
        count: Int,
        sampleRate: Int,
        minSeconds: Int,
        maxSilenceRatio: Double,
    ): ClipQuality {
        val durationMillis = count * MILLIS_PER_SECOND / sampleRate
        val minimumMillis = minSeconds * MILLIS_PER_SECOND
        if (durationMillis < minimumMillis) return ClipQuality.TooShort(durationMillis, minimumMillis)
        val silence = silenceRatio(samples, count, sampleRate)
        return if (silence > maxSilenceRatio) {
            ClipQuality.MostlySilent(durationMillis, silence, maxSilenceRatio)
        } else {
            ClipQuality.Acceptable(durationMillis, silence)
        }
    }

    /** Share of 20 ms frames whose RMS level is below [SILENCE_RMS]. */
    fun silenceRatio(
        samples: ShortArray,
        count: Int,
        sampleRate: Int,
    ): Double {
        val frame = (sampleRate * FRAME_MILLIS / MILLIS_PER_SECOND).toInt().coerceAtLeast(1)
        var frames = 0
        var silent = 0
        var start = 0
        while (start + frame <= count) {
            var sum = 0.0
            for (i in start until start + frame) {
                val s = samples[i].toDouble()
                sum += s * s
            }
            if (sqrt(sum / frame) < SILENCE_RMS) silent++
            frames++
            start += frame
        }
        return if (frames == 0) 1.0 else silent.toDouble() / frames
    }
}
