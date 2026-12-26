package io.github.stevelinux.splsense.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** Unweighted levels of one analysis window. */
class SpectrumFrame(
    /** Third-octave levels, see [SpectrumAnalyzer.LABELS]. */
    val bands: List<Double>,
    /** Energy average of [bands] since the analysis began. */
    val averageBands: List<Double>,
    val dominantHz: Double,
    /** Levels of [SpectrumAnalyzer.ROWS] narrow bands, for a spectrogram. */
    val column: FloatArray,
    /**
     * Power of each FFT line, [SpectrumAnalyzer.LINE_HZ] apart, as 10^(dB/10).
     * Scaled so that a steady tone shows its own level.
     */
    val lines: FloatArray,
) {
    /** Average level of the octaves in [FrequencyCorrection.OCTAVES]. */
    fun averageOctaves(): List<Double> = FrequencyCorrection.OCTAVES.indices.map { octave ->
        val center = 3 + 3 * octave
        10 * log10((center - 1..center + 1).sumOf { 10.0.pow(averageBands[it] / 10) })
    }
}

/** Third-octave analysis from a Hann-windowed FFT with 50 % overlap. */
class SpectrumAnalyzer(private val sampleRate: Int, private val offsetDb: Double) {
    private val window = DoubleArray(SIZE) { 0.5 - 0.5 * cos(2 * PI * it / SIZE) }
    private val powerScale = 2.0 / (SIZE * window.sumOf { it * it })
    private val lineScale = 1.5 * 10.0.pow(offsetDb / 10)
    private val buffer = FloatArray(SIZE)
    private var filled = 0
    private val bandSums = DoubleArray(LABELS.size)
    private var frames = 0

    /** Returns the latest frame completed by this block, if any. */
    fun process(block: FloatArray): SpectrumFrame? {
        var frame: SpectrumFrame? = null
        for (i in block.indices) {
            buffer[filled++] = block[i]
            if (filled == SIZE) {
                frame = analyze()
                buffer.copyInto(buffer, 0, SIZE / 2, SIZE)
                filled = SIZE / 2
            }
        }
        return frame
    }

    private fun analyze(): SpectrumFrame {
        val re = DoubleArray(SIZE) { buffer[it] * window[it] }
        val im = DoubleArray(SIZE)
        fft(re, im)
        val power = DoubleArray(SIZE / 2) { (re[it] * re[it] + im[it] * im[it]) * powerScale }
        val binWidth = sampleRate / SIZE.toDouble()

        val bandPowers = CENTERS.map {
            sumBetween(power, it * 2.0.pow(-1 / 6.0) / binWidth, it * 2.0.pow(1 / 6.0) / binWidth)
        }
        frames++
        bandPowers.forEachIndexed { i, value -> bandSums[i] += value }
        val column = FloatArray(ROWS) {
            toDb(sumBetween(power, rowEdge(it) / binWidth, rowEdge(it + 1) / binWidth)).toFloat()
        }

        val first = (20 / binWidth).toInt().coerceAtLeast(1)
        var peak = first
        for (bin in first until power.size - 1) if (power[bin] > power[peak]) peak = bin
        return SpectrumFrame(
            bands = bandPowers.map(::toDb),
            averageBands = bandSums.map { toDb(it / frames) },
            dominantHz = (peak + peakShift(power, peak)) * binWidth,
            column = column,
            lines = FloatArray(power.size) { (power[it] * lineScale).toFloat() },
        )
    }

    private fun toDb(power: Double) = 10 * log10(max(power, 1e-14)) + offsetDb

    /** Power between two fractional bins; a bin on an edge is shared by overlap. */
    private fun sumBetween(power: DoubleArray, low: Double, high: Double): Double {
        var sum = 0.0
        for (bin in low.toInt()..min(high.toInt() + 1, power.size - 1)) {
            val overlap = min(high, bin + 0.5) - max(low, bin - 0.5)
            if (overlap > 0) sum += power[bin] * overlap
        }
        return sum
    }

    private fun peakShift(power: DoubleArray, bin: Int): Double {
        val left = log10(power[bin - 1] + 1e-20)
        val mid = log10(power[bin] + 1e-20)
        val right = log10(power[bin + 1] + 1e-20)
        val curvature = left - 2 * mid + right
        return if (curvature == 0.0) 0.0 else (0.5 * (left - right) / curvature).coerceIn(-0.5, 0.5)
    }

    companion object {
        private const val SIZE = 16384

        /** Spacing of the FFT lines and time between frames at the app's 48 kHz. */
        const val LINE_HZ = 48000.0 / SIZE
        const val FRAME_SECONDS = SIZE / 2 / 48000.0

        /** Spectrogram rows, evenly spaced on a logarithmic scale. */
        const val ROWS = 120
        const val ROW_MIN_HZ = 20.0
        const val ROW_MAX_HZ = 20000.0

        private fun rowEdge(row: Int) = ROW_MIN_HZ * (ROW_MAX_HZ / ROW_MIN_HZ).pow(row / ROWS.toDouble())

        /** Nominal labels of the bands, 31.5 Hz to 16 kHz. */
        val LABELS = listOf(
            "31.5", "40", "50", "63", "80", "100", "125", "160", "200", "250",
            "315", "400", "500", "630", "800", "1k", "1.25k", "1.6k", "2k", "2.5k",
            "3.15k", "4k", "5k", "6.3k", "8k", "10k", "12.5k", "16k",
        )

        /** Exact centres, 1 kHz being band 15. */
        val CENTERS = LABELS.indices.map { 1000 * 2.0.pow((it - 15) / 3.0) }
    }
}

/** In-place radix-2 FFT; the length must be a power of two. */
internal fun fft(re: DoubleArray, im: DoubleArray) {
    val n = re.size
    var j = 0
    for (i in 1 until n) {
        var bit = n shr 1
        while (j and bit != 0) {
            j = j xor bit
            bit = bit shr 1
        }
        j = j or bit
        if (i < j) {
            re[i] = re[j].also { re[j] = re[i] }
            im[i] = im[j].also { im[j] = im[i] }
        }
    }
    var length = 2
    while (length <= n) {
        val half = length / 2
        val cosines = DoubleArray(half) { cos(-2 * PI * it / length) }
        val sines = DoubleArray(half) { sin(-2 * PI * it / length) }
        for (start in 0 until n step length) {
            for (k in 0 until half) {
                val p = start + k
                val q = p + half
                val tr = re[q] * cosines[k] - im[q] * sines[k]
                val ti = re[q] * sines[k] + im[q] * cosines[k]
                re[q] = re[p] - tr
                im[q] = im[p] - ti
                re[p] += tr
                im[p] += ti
            }
        }
        length *= 2
    }
}
