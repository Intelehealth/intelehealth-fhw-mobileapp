package org.intelehealth.cms.evidence.internal

import android.media.MediaDataSource
import android.media.MediaPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.intelehealth.cms.evidence.api.ClipPlayer

/** Plays decrypted audio straight from memory; nothing is written to disk. */
internal class MediaClipPlayer(
    audio: ByteArray,
    override val durationMillis: Long,
) : ClipPlayer {
    private val playing = MutableStateFlow(false)
    private val player =
        MediaPlayer().apply {
            setDataSource(MemorySource(audio))
            setOnCompletionListener {
                playing.value = false
                it.seekTo(0)
            }
            prepare()
        }

    override val isPlaying: StateFlow<Boolean> = playing.asStateFlow()

    override fun play() {
        player.start()
        playing.value = true
    }

    override fun pause() {
        if (player.isPlaying) player.pause()
        playing.value = false
    }

    override fun stop() {
        pause()
        player.seekTo(0)
    }

    override fun release() {
        playing.value = false
        player.release()
    }

    private class MemorySource(
        private var bytes: ByteArray,
    ) : MediaDataSource() {
        override fun readAt(
            position: Long,
            buffer: ByteArray,
            offset: Int,
            size: Int,
        ): Int {
            if (position >= bytes.size) return -1
            val length = minOf(size.toLong(), bytes.size - position).toInt()
            bytes.copyInto(buffer, offset, position.toInt(), position.toInt() + length)
            return length
        }

        override fun getSize(): Long = bytes.size.toLong()

        override fun close() {
            bytes.fill(0)
            bytes = ByteArray(0)
        }
    }
}
