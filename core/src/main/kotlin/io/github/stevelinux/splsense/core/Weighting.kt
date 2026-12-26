package io.github.stevelinux.splsense.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

enum class Weighting { A, C, Z }

/** Second-order IIR section, transposed direct form II. */
class Biquad(
    private val b0: Double,
    private val b1: Double,
    private val b2: Double,
    private val a1: Double,
    private val a2: Double,
) {
    private var z1 = 0.0
    private var z2 = 0.0

    fun process(x: Double): Double {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }

    fun magnitude(frequency: Double, sampleRate: Int): Double {
        val w = 2 * PI * frequency / sampleRate
        val numRe = b0 + b1 * cos(w) + b2 * cos(2 * w)
        val numIm = -(b1 * sin(w) + b2 * sin(2 * w))
        val denRe = 1 + a1 * cos(w) + a2 * cos(2 * w)
        val denIm = -(a1 * sin(w) + a2 * sin(2 * w))
        return sqrt((numRe * numRe + numIm * numIm) / (denRe * denRe + denIm * denIm))
    }

    companion object {
        /** Bilinear transform of (B2 s² + B1 s + B0) / (s² + A1 s + A0). */
        fun fromAnalog(
            b2: Double, b1: Double, b0: Double,
            a1: Double, a0: Double,
            sampleRate: Int,
        ): Biquad {
            val k = 2.0 * sampleRate
            val kk = k * k
            val norm = kk + a1 * k + a0
            return Biquad(
                b0 = (b2 * kk + b1 * k + b0) / norm,
                b1 = (2 * b0 - 2 * b2 * kk) / norm,
                b2 = (b2 * kk - b1 * k + b0) / norm,
                a1 = (2 * a0 - 2 * kk) / norm,
                a2 = (kk - a1 * k + a0) / norm,
            )
        }
    }
}

/**
 * Frequency weighting built from the pole frequencies of IEC 61672-1 and
 * normalised to 0 dB at 1 kHz. Z passes the signal through unchanged.
 */
class WeightingFilter(weighting: Weighting, private val sampleRate: Int) {
    private val sections: Array<Biquad> = when (weighting) {
        Weighting.Z -> emptyArray()
        Weighting.C -> arrayOf(highPass(F1, F1), lowPass(F4))
        Weighting.A -> arrayOf(highPass(F1, F1), highPass(F2, F3), lowPass(F4))
    }
    private val gain = 1.0 / rawMagnitude(1000.0)

    fun process(x: Double): Double {
        var y = x
        for (section in sections) y = section.process(y)
        return y * gain
    }

    fun responseDb(frequency: Double): Double = 20 * log10(rawMagnitude(frequency) * gain)

    private fun rawMagnitude(frequency: Double) =
        sections.fold(1.0) { acc, s -> acc * s.magnitude(frequency, sampleRate) }

    private fun highPass(f1: Double, f2: Double): Biquad {
        val w1 = 2 * PI * f1
        val w2 = 2 * PI * f2
        return Biquad.fromAnalog(1.0, 0.0, 0.0, w1 + w2, w1 * w2, sampleRate)
    }

    private fun lowPass(f: Double): Biquad {
        val w = 2 * PI * f
        return Biquad.fromAnalog(0.0, 0.0, w * w, 2 * w, w * w, sampleRate)
    }

    private companion object {
        const val F1 = 20.598997
        const val F2 = 107.65265
        const val F3 = 737.86223
        const val F4 = 12194.217
    }
}
