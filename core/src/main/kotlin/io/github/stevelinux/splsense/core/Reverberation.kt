package io.github.stevelinux.splsense.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Waits for a loud impulse, such as a clap or a bursting balloon, and keeps the
 * sound until it has died away. The samples stay in memory only.
 */
class ReverbCapture(private val sampleRate: Int) {
    enum class Phase { SETTLING, READY, CAPTURING, DONE }

    var phase = Phase.SETTLING
        private set
    var clipped = false
        private set
    /** From just before the impulse to the end of the decay; valid when [phase] is DONE. */
    val samples: FloatArray get() = buffer.copyOf(length)

    // The A weighting keeps rumble and wind from hiding or faking an impulse.
    private val filter = WeightingFilter(Weighting.A, sampleRate)
    private val window = sampleRate / 100
    private val buffer = FloatArray(sampleRate * MAX_SECONDS)
    private var length = 0
    private val before = FloatArray(sampleRate / 5)
    private var beforeAt = 0L
    private var windowSum = 0.0
    private var windowCount = 0
    private var windows = 0
    private var noise = 0.0
    private var quietWindows = 0
    private var tailWindows = -1

    fun process(block: FloatArray): Phase {
        for (sample in block) {
            if (phase == Phase.DONE) break
            if (phase == Phase.CAPTURING) {
                buffer[length++] = sample
                if (abs(sample) >= 0.999f) clipped = true
            } else {
                before[(beforeAt++ % before.size).toInt()] = sample
            }
            val y = filter.process(sample.toDouble())
            windowSum += y * y
            if (++windowCount == window) {
                endWindow(max(windowSum / window, 1e-14))
                windowSum = 0.0
                windowCount = 0
            }
            if (length == buffer.size) phase = Phase.DONE
        }
        return phase
    }

    private fun endWindow(power: Double) {
        windows++
        when (phase) {
            // The first second still holds the tap on the button.
            Phase.SETTLING -> if (windows > 100) {
                noise += power / 100
                if (windows == 200) phase = Phase.READY
            }
            Phase.READY -> if (power > noise * TRIGGER) begin() else noise += 0.01 * (power - noise)
            Phase.CAPTURING -> {
                quietWindows = if (power < noise * 2) quietWindows + 1 else 0
                if (tailWindows < 0 && quietWindows >= 30) tailWindows = 0
                // Low notes may still be dying away: they weigh little in the A level.
                if (tailWindows >= 0 && ++tailWindows >= 100) phase = Phase.DONE
            }
            Phase.DONE -> Unit
        }
    }

    private fun begin() {
        phase = Phase.CAPTURING
        val count = min(beforeAt, before.size.toLong()).toInt()
        for (i in 0 until count) {
            val sample = before[((beforeAt - count + i) % before.size).toInt()]
            if (abs(sample) >= 0.999f) clipped = true
            buffer[length++] = sample
        }
    }

    private companion object {
        const val MAX_SECONDS = 15
        /** 30 dB above the background: less would not leave enough decay to measure. */
        const val TRIGGER = 1000.0
    }
}

/** Part of the decay the time was read from; both times mean "to fall by 60 dB". */
enum class DecayRange(val fromDb: Double, val toDb: Double) { T20(-5.0, -25.0), T30(-5.0, -35.0) }

/** Reverberation of one octave band. */
data class BandDecay(
    /** Null if the impulse did not rise enough above the noise. */
    val seconds: Double?,
    val range: DecayRange?,
    /** How far the impulse rose above the noise in this band. */
    val headroomDb: Double,
    /** False if the decay is not a straight line, so one number describes it badly. */
    val straight: Boolean,
    /** Decay curve in dB, one value every [ReverbAnalysis.STEP_SECONDS]. */
    val curve: List<Float>,
)

data class ReverbResult(val bands: List<BandDecay>, val clipped: Boolean) {
    /** At least one of the two octaves behind the single figure was measured. */
    val usable get() = bands[2].seconds != null || bands[3].seconds != null
}

/** Reverberation time by the integrated impulse response method, after ISO 3382. */
object ReverbAnalysis {
    val CENTERS = listOf(125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0)
    val LABELS = listOf("125", "250", "500", "1k", "2k", "4k", "8k")
    const val STEP_SECONDS = 0.01

    fun analyze(samples: FloatArray, sampleRate: Int, clipped: Boolean) =
        ReverbResult(CENTERS.map { decay(envelope(samples, sampleRate, it)) }, clipped)

    /** Mean of the repeated measurements for each band, null where none succeeded. */
    fun average(results: List<ReverbResult>): List<Double?> = CENTERS.indices.map { band ->
        results.mapNotNull { it.bands[band].seconds }.takeIf { it.isNotEmpty() }?.average()
    }

    /** Usual single figure: mean of the 500 Hz and 1 kHz octaves. */
    fun middle(average: List<Double?>): Double? {
        val low = average[2] ?: return null
        val high = average[3] ?: return null
        return (low + high) / 2
    }

    /** Power of one octave band in steps of [STEP_SECONDS]. */
    private fun envelope(samples: FloatArray, sampleRate: Int, center: Double): DoubleArray {
        val low = center / sqrt(2.0)
        val high = center * sqrt(2.0)
        // Fourth-order Butterworth slopes on both sides.
        val sections = listOf(0.5411961, 1.3065630).flatMap { q ->
            listOf(highPass(low, q, sampleRate), lowPass(high, q, sampleRate))
        }
        val step = (STEP_SECONDS * sampleRate).toInt()
        val out = DoubleArray(samples.size / step)
        // Backwards in time, so the ringing of the filter does not lengthen the decay.
        for (i in out.size * step - 1 downTo 0) {
            var y = samples[i].toDouble()
            for (section in sections) y = section.process(y)
            out[i / step] += y * y / step
        }
        return out
    }

    private fun decay(power: DoubleArray): BandDecay {
        val nothing = BandDecay(null, null, 0.0, true, emptyList())
        if (power.size < 40) return nothing
        val smooth = DoubleArray(power.size) { i ->
            (max(0, i - 2)..min(power.size - 1, i + 2)).let { r -> r.sumOf { power[it] } / r.count() } + 1e-20
        }
        val peak = power.indices.maxBy { power[it] }
        var noise = smooth.takeLast(max(20, power.size / 10)).average()
        val headroom = 10 * log10(power[peak] / noise)
        if (headroom < 15) return nothing.copy(headroomDb = max(0.0, headroom))

        // Follow the decay down into the noise, then estimate the noise after that point (Lundeby).
        var line = Line(0.0, 0.0, 0.0)
        var cross = power.size
        for (pass in 0 until 5) {
            val limit = 10 * log10(noise) + 7
            var end = peak + 1
            while (end < cross && 10 * log10(smooth[end]) > limit) end++
            if (end - peak < 3) return nothing.copy(headroomDb = headroom)
            line = fit(peak until end) { 10 * log10(smooth[it]) }
            if (line.slope >= 0) return nothing.copy(headroomDb = headroom)
            cross = ((10 * log10(noise) - line.start) / line.slope).toInt().coerceIn(end, power.size)
            val after = (cross + (10 / -line.slope).toInt()).coerceAtMost(power.size - 20)
            if (after > cross) noise = (after until power.size).sumOf { smooth[it] } / (power.size - after)
        }

        // Backward integration of the signal alone, plus the part that lies below the noise.
        val energy = DoubleArray(cross - peak)
        val perStep = -line.slope * kotlin.math.ln(10.0) / 10
        var sum = 10.0.pow((line.start + line.slope * cross) / 10) / perStep
        for (i in cross - 1 downTo peak) {
            sum = max(sum + power[i] - noise, 1e-20)
            energy[i - peak] = sum
        }
        val curve = energy.map { 10 * log10(it / energy[0]) }
        val range = when {
            headroom >= 45 -> DecayRange.T30
            headroom >= 35 -> DecayRange.T20
            else -> null
        }
        val from = curve.indexOfFirst { it <= DecayRange.T20.fromDb }
        val to = curve.indexOfFirst { it <= (range?.toDb ?: 0.0) }
        val points = curve.map { it.toFloat() }
        if (range == null || from < 0 || to < 0) return BandDecay(null, null, headroom, true, points)
        // A decay faster than a few steps is beyond what a phone can resolve.
        if (to - from < 3) return BandDecay(null, null, headroom, true, points)
        val slope = fit(from..to) { curve[it] }
        return BandDecay(-60 / slope.slope * STEP_SECONDS, range, headroom, slope.r2 >= 0.99, points)
    }

    private class Line(val start: Double, val slope: Double, val r2: Double)

    private fun fit(range: IntRange, value: (Int) -> Double): Line {
        val n = range.count()
        val meanX = range.average()
        val meanY = range.sumOf(value) / n
        var xx = 0.0
        var xy = 0.0
        var yy = 0.0
        for (x in range) {
            val dx = x - meanX
            val dy = value(x) - meanY
            xx += dx * dx
            xy += dx * dy
            yy += dy * dy
        }
        val slope = xy / xx
        return Line(meanY - slope * meanX, slope, if (yy == 0.0) 1.0 else xy * xy / (xx * yy))
    }

    private fun highPass(hz: Double, q: Double, sampleRate: Int): Biquad {
        val w = warped(hz, sampleRate)
        return Biquad.fromAnalog(1.0, 0.0, 0.0, w / q, w * w, sampleRate)
    }

    private fun lowPass(hz: Double, q: Double, sampleRate: Int): Biquad {
        val w = warped(hz, sampleRate)
        return Biquad.fromAnalog(0.0, 0.0, w * w, w / q, w * w, sampleRate)
    }

    private fun warped(hz: Double, sampleRate: Int) = 2 * sampleRate * kotlin.math.tan(PI * hz / sampleRate)
}
