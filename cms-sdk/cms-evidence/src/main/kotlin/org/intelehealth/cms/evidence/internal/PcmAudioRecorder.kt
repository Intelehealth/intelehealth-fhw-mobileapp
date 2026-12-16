package org.intelehealth.cms.evidence.internal

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.evidence.api.AudioRecorder
import org.intelehealth.cms.evidence.api.ClipQuality
import org.intelehealth.cms.evidence.api.RecordedClip
import kotlin.math.abs

internal const val SAMPLE_RATE = 16_000
private const val MAX_SECONDS = 180
private const val MILLIS_PER_SECOND = 1000L
private const val READ_BUFFER_SAMPLES = 1024
private const val FULL_SCALE = 32768f

/**
 * Microphone capture with AudioRecord. Samples stay in memory (at most 180 s, about
 * 5.8 MB) and are never written to disk unencrypted.
 */
internal class PcmAudioRecorder(
    private val check: (samples: ShortArray, count: Int) -> ClipQuality,
) : AudioRecorder {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val samples = ShortArray(SAMPLE_RATE * MAX_SECONDS)
    private var count = 0
    private var record: AudioRecord? = null
    private var job: Job? = null

    private val recording = MutableStateFlow(false)
    private val elapsed = MutableStateFlow(0L)
    private val meter = MutableStateFlow(0f)

    override val isRecording: StateFlow<Boolean> = recording.asStateFlow()
    override val elapsedMillis: StateFlow<Long> = elapsed.asStateFlow()
    override val level: StateFlow<Float> = meter.asStateFlow()

    @Synchronized
    override fun start(): CmsResult<Unit> {
        if (job != null) return CmsResult.Failure(CmsError.PolicyViolation("recorder already used; create a new one"))
        val audio = open() ?: return CmsResult.Failure(CmsError.PolicyViolation(MIC_UNAVAILABLE))
        audio.startRecording()
        record = audio
        recording.value = true
        job = scope.launch { readLoop(audio) }
        return CmsResult.Success(Unit)
    }

    /** The analysis and WAV encoding run on a background thread, never on the caller's (often Main). */
    override suspend fun stop(): CmsResult<RecordedClip> {
        val running = job ?: return CmsResult.Failure(CmsError.PolicyViolation("recording was not started"))
        return withContext(Dispatchers.Default) {
            endReading(running)
            val quality = check(samples, count)
            val wav = Wav.encode(samples, count, SAMPLE_RATE)
            val clip = RecordedClip(wav, count * MILLIS_PER_SECOND / SAMPLE_RATE, quality)
            samples.fill(0, 0, count)
            CmsResult.Success(clip)
        }
    }

    /** Returns at once; the microphone is released only after the read loop has ended. */
    override fun cancel() {
        val running = job
        recording.value = false
        scope.launch {
            running?.let { endReading(it) } ?: release()
            samples.fill(0, 0, count)
            count = 0
        }
    }

    /**
     * Stops capture so a blocked read returns, waits for the read loop to finish, then releases the
     * AudioRecord. Releasing it while read() is still running can crash in native code.
     */
    private suspend fun endReading(running: Job) {
        stopCapture()
        running.cancelAndJoin()
        release()
    }

    @Synchronized
    private fun stopCapture() {
        record?.let { if (it.recordingState == AudioRecord.RECORDSTATE_RECORDING) it.stop() }
    }

    private fun CoroutineScope.readLoop(audio: AudioRecord) {
        val buffer = ShortArray(READ_BUFFER_SAMPLES)
        while (isActive && count < samples.size) {
            val read = audio.read(buffer, 0, minOf(buffer.size, samples.size - count))
            if (read <= 0) break
            buffer.copyInto(samples, count, 0, read)
            count += read
            elapsed.value = count * MILLIS_PER_SECOND / SAMPLE_RATE
            meter.value = (0 until read).maxOf { abs(buffer[it].toInt()) } / FULL_SCALE
        }
        recording.value = false
    }

    @Synchronized
    private fun release() {
        record?.let {
            if (it.recordingState == AudioRecord.RECORDSTATE_RECORDING) it.stop()
            it.release()
        }
        record = null
        recording.value = false
        meter.value = 0f
    }

    private fun open(): AudioRecord? {
        val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL, ENCODING)
        if (minBuffer <= 0) return null
        return try {
            AudioRecord(MediaRecorder.AudioSource.MIC, SAMPLE_RATE, CHANNEL, ENCODING, minBuffer * 2)
                .takeIf { it.state == AudioRecord.STATE_INITIALIZED }
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private companion object {
        const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
        const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
        const val MIC_UNAVAILABLE = "microphone unavailable: RECORD_AUDIO not granted or in use"
    }
}
