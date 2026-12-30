package io.github.stevelinux.splsense.core

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** [maxDb] leaves room for the peaks of noise, which rise well above its RMS level. */
enum class Signal(val maxDb: Double) { PINK(-12.0), WHITE(-12.0), TONE(0.0), SWEEP(0.0) }

/** @param levelDb RMS level relative to a full-scale sine wave. */
data class GeneratorSettings(
    val signal: Signal = Signal.PINK,
    val toneHz: Double = 1000.0,
    val levelDb: Double = -20.0,
) {
    companion object {
        const val MIN_DB = -60.0
    }
}

/**
 * Test signals. Changes are applied without clicks: the level glides and the
 * tone keeps its phase. Call [release] and keep filling until [silent] to stop.
 */
class SignalGenerator(private val sampleRate: Int, seed: Int = Random.nextInt()) {
    @Volatile
    var settings = GeneratorSettings()

    @Volatile
    private var released = false
    private val random = Random(seed)
    private val pink = PinkFilter()
    private val glide = 1 - exp(-1 / (GLIDE_SECONDS * sampleRate))
    private var gain = 0.0
    private var phase = 0.0
    private var sweepPosition = 0L
    private var playing = settings.signal

    val silent get() = released && gain < 1e-4

    fun release() {
        released = true
    }

    fun fill(block: FloatArray) {
        val wanted = settings
        for (i in block.indices) {
            // Fade out before switching to another signal.
            val changing = wanted.signal != playing
            if (changing && gain < 1e-3) {
                playing = wanted.signal
                phase = 0.0
                sweepPosition = 0
            }
            val target = if (released || changing) 0.0
            else 10.0.pow(wanted.levelDb.coerceIn(GeneratorSettings.MIN_DB, playing.maxDb) / 20)
            gain += glide * (target - gain)
            val sample = when (playing) {
                Signal.PINK -> pink.process(random.nextDouble(-1.0, 1.0))
                Signal.WHITE -> random.nextDouble(-1.0, 1.0) * WHITE_SCALE
                Signal.TONE -> oscillate(wanted.toneHz)
                Signal.SWEEP -> sweep()
            }
            block[i] = (gain * sample).coerceIn(-1.0, 1.0).toFloat()
        }
    }

    private fun oscillate(hz: Double): Double {
        phase += hz / sampleRate
        phase -= phase.toLong()
        return sin(2 * PI * phase)
    }

    /** Logarithmic, so every octave lasts equally long; short fades hide the jump back. */
    private fun sweep(): Double {
        val length = (SWEEP_SECONDS * sampleRate).toLong()
        val t = sweepPosition / length.toDouble()
        val edge = minOf(sweepPosition, length - sweepPosition) / (0.02 * sampleRate)
        sweepPosition = (sweepPosition + 1) % length
        return oscillate(SWEEP_LOW_HZ * (SWEEP_HIGH_HZ / SWEEP_LOW_HZ).pow(t)) * edge.coerceAtMost(1.0)
    }

    /** White to pink within 0.05 dB from 10 Hz up (Paul Kellet's filter), at the RMS of a full-scale sine. */
    private class PinkFilter {
        private val state = DoubleArray(7)
        private val scale: Double

        init {
            var energy = 0.0
            var x = 1.0
            repeat(48000) {
                val y = filter(x)
                energy += y * y
                x = 0.0
            }
            state.fill(0.0)
            // Uniform white noise in -1..1 has a power of 1/3; a full-scale sine has 1/2.
            scale = sqrt(0.5 / (energy / 3))
        }

        fun process(white: Double) = filter(white) * scale

        private fun filter(white: Double): Double {
            for (k in POLES.indices) state[k] = POLES[k] * state[k] + GAINS[k] * white
            val out = state.sum() + white * 0.5362
            state[6] = white * 0.115926
            return out
        }

        private companion object {
            val POLES = doubleArrayOf(0.99886, 0.99332, 0.96900, 0.86650, 0.55000, -0.7616)
            val GAINS = doubleArrayOf(0.0555179, 0.0750759, 0.1538520, 0.3104856, 0.5329522, -0.0168980)
        }
    }

    companion object {
        const val SWEEP_SECONDS = 10.0
        const val SWEEP_LOW_HZ = 20.0
        const val SWEEP_HIGH_HZ = 20000.0
        private const val GLIDE_SECONDS = 0.01
        private val WHITE_SCALE = sqrt(1.5)
    }
}
