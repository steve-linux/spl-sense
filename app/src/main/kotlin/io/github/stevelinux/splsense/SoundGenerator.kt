package io.github.stevelinux.splsense

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import androidx.core.content.ContextCompat
import io.github.stevelinux.splsense.core.GeneratorSettings
import io.github.stevelinux.splsense.core.SignalGenerator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.concurrent.thread

enum class Speaker { LEFT, BOTH, RIGHT }

/** Plays test signals through the media output. */
class SoundGenerator(private val context: Context) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val mutablePlaying = MutableStateFlow(false)
    val playing: StateFlow<Boolean> = mutablePlaying.asStateFlow()

    @Volatile
    var settings = GeneratorSettings()
        set(value) {
            field = value
            generator?.settings = value
        }

    @Volatile
    var speaker = Speaker.BOTH

    @Volatile
    private var generator: SignalGenerator? = null

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes)
        // Lowering the volume would falsify a measurement: stop instead.
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener { if (it != AudioManager.AUDIOFOCUS_GAIN) stop() }
        .build()

    /** Unplugging the cable must not move a loud noise to the phone's speaker. */
    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = stop()
    }

    /** Call [start] and [stop] on the main thread. */
    fun start() {
        if (generator != null) return
        if (audioManager.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        val track = openTrack()
        if (track == null) {
            audioManager.abandonAudioFocusRequest(focus)
            return
        }
        // Only the system can send this. ContextCompat would need a permission left out of the manifest.
        context.registerReceiver(unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        val source = SignalGenerator(SAMPLE_RATE).also { it.settings = settings }
        generator = source
        mutablePlaying.value = true
        thread(name = "generator") { play(track, source) }
    }

    fun stop() {
        val source = generator ?: return
        generator = null
        source.release()
        context.unregisterReceiver(unplugged)
        audioManager.abandonAudioFocusRequest(focus)
        mutablePlaying.value = false
    }

    private fun play(track: AudioTrack, source: SignalGenerator) {
        val mono = FloatArray(BLOCK)
        val stereo = FloatArray(2 * BLOCK)
        try {
            track.play()
            while (!source.silent) {
                source.fill(mono)
                val side = speaker
                for (i in mono.indices) {
                    stereo[2 * i] = if (side == Speaker.RIGHT) 0f else mono[i]
                    stereo[2 * i + 1] = if (side == Speaker.LEFT) 0f else mono[i]
                }
                if (track.write(stereo, 0, stereo.size, AudioTrack.WRITE_BLOCKING) < 0) break
            }
            track.stop()
        } catch (_: IllegalStateException) {
            // The output disappeared.
        } finally {
            track.release()
        }
        // Still current only if the output failed.
        if (generator === source) ContextCompat.getMainExecutor(context).execute { if (generator === source) stop() }
    }

    private fun openTrack(): AudioTrack? = try {
        val format = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .build()
        val minimum = AudioTrack.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT,
        )
        AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setBufferSizeInBytes(maxOf(minimum, 4 * BLOCK * 2 * Float.SIZE_BYTES))
            .build()
    } catch (_: UnsupportedOperationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private companion object {
        const val SAMPLE_RATE = 48000
        const val BLOCK = 1024
    }
}
