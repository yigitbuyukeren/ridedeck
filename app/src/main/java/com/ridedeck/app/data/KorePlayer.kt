package com.ridedeck.app.data

import android.content.res.AssetManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal interface KoreTrack {
    suspend fun playToEnd()
    fun release()
}

/** Main-thread owner. An interrupted load can finish on IO, but can never start or finish a later prompt. */
internal class KorePlayer(
    private val prepare: (List<String>, Float) -> KoreTrack,
    private val canPlay: () -> Boolean,
    private val finished: (String) -> Unit,
    main: CoroutineDispatcher = Dispatchers.Main,
    private val io: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
) {
    private val scope = CoroutineScope(SupervisorJob() + main)
    private var playback: Job? = null
    private var playing: KoreTrack? = null

    fun play(clips: List<String>, rate: Float, id: String): Boolean {
        if (!scope.isActive) return false
        stop()
        playback = scope.launch {
            var prepared: KoreTrack? = null
            try {
                // Keep ownership across the cancellable dispatch back to main.
                withContext(io) { prepared = prepare(clips, rate) }
                if (!canPlay()) return@launch
                val track = checkNotNull(prepared)
                playing = track
                prepared = null
                track.playToEnd()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A missing asset or unavailable audio device must still release the session's focus.
            } finally {
                prepared?.release()
                if (isActive) {
                    playing?.release()
                    playing = null
                    playback = null
                    finished(id)
                }
            }
        }
        return true
    }

    fun stop() {
        playback?.cancel()
        playback = null
        // Stop synchronously before SpeechSession gives focus to an emergency or a replacement.
        playing?.release()
        playing = null
    }

    fun close() {
        stop()
        scope.cancel()
    }
}

/** One static buffer for the entire phrase, including all clip boundaries. */
internal class KoreAudioTrack private constructor(
    private val track: AudioTrack,
    private val frames: Int,
    private val speed: Float,
) : KoreTrack {
    override suspend fun playToEnd() {
        track.play()
        val durationMs = (frames * 1000L / SAMPLE_RATE / speed).toLong()
        // Some devices miss the end marker on a static track. Check actual progress near the end
        // and cap the wait if the device disconnects or the playback head stalls.
        delay(durationMs)
        val completed = withTimeoutOrNull(1_000L) {
            while (track.playbackHeadPosition < frames) delay(25L)
        }
        check(completed != null) { "Audio track stalled before the end of the prompt" }
    }

    override fun release() {
        runCatching { track.stop() }
        runCatching { track.release() }
    }

    companion object {
        private const val SAMPLE_RATE = 24_000

        fun prepare(assets: AssetManager, attributes: AudioAttributes, clips: List<String>, rate: Float): KoreTrack {
            val pcm = KoreClips.pcm(assets, clips)
            require(pcm.isNotEmpty() && pcm.size % 2 == 0)
            val format = AudioFormat.Builder()
                .setSampleRate(SAMPLE_RATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            val track = AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(format)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.size)
                .build()
            try {
                check(track.write(pcm, 0, pcm.size) == pcm.size)
                // Keep the native rate on devices that cannot time-stretch this output route.
                val speed = if (rate == 1f) 1f else runCatching {
                    track.playbackParams = PlaybackParams().setSpeed(rate).setPitch(1f)
                    track.playbackParams.speed
                }.getOrDefault(1f)
                return KoreAudioTrack(track, pcm.size / 2, speed)
            } catch (failure: Exception) {
                track.release()
                throw failure
            }
        }
    }
}
