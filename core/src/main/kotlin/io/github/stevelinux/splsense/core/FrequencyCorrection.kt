package io.github.stevelinux.splsense.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow

/** Interpolates [db] over the logarithm of [hz]; the end values extend outwards. */
class ResponseCurve(private val hz: DoubleArray, private val db: DoubleArray) {
    init {
        require(hz.isNotEmpty() && hz.size == db.size)
        require(hz.all { it > 0 } && (1 until hz.size).all { hz[it] > hz[it - 1] })
    }

    val size get() = hz.size
    val lowest get() = hz.first()
    val highest get() = hz.last()

    fun at(frequency: Double): Double {
        if (frequency <= hz.first()) return db.first()
        if (frequency >= hz.last()) return db.last()
        val found = hz.binarySearch(frequency)
        if (found >= 0) return db[found]
        val high = -found - 1
        val low = high - 1
        val t = ln(frequency / hz[low]) / ln(hz[high] / hz[low])
        return db[low] + t * (db[high] - db[low])
    }
}

/**
 * Microphone response file: one `frequency level [phase]` triple per line, as
 * shipped with measurement microphones (.txt, .cal, .frd). Lines that do not
 * start with a number, such as the sensitivity header, are ignored.
 */
object MicrophoneFile {
    private val SEPARATORS = Regex("[\\s;,]+")
    private val DECIMAL_COMMA = Regex("(\\d),(\\d)")

    /** Null if the text holds no usable response. */
    fun parse(text: String): ResponseCurve? {
        val points = text.lineSequence().mapNotNull(::parseLine).toList()
            .sortedBy { it.first }
            .distinctBy { it.first }
        if (points.size < 2) return null
        return ResponseCurve(
            DoubleArray(points.size) { points[it].first },
            DoubleArray(points.size) { points[it].second },
        )
    }

    private fun parseLine(line: String): Pair<Double, Double>? {
        // "20,5 -1,3" uses decimal commas; "20.5,-1.3" and "20,-1.3" separate columns with them.
        val spaced = line.trim().split(Regex("[\\s;]+"))
        val cells = if (spaced.size >= 2 && '.' !in line) {
            spaced.map { it.trimEnd(',').replace(DECIMAL_COMMA, "$1.$2") }
        } else {
            line.trim().split(SEPARATORS)
        }
        val hz = cells.getOrNull(0)?.toDoubleOrNull() ?: return null
        val db = cells.getOrNull(1)?.toDoubleOrNull() ?: return null
        return if (hz in 1.0..200_000.0 && abs(db) <= 100) hz to db else null
    }
}

/**
 * Frequency dependent part of a calibration.
 *
 * @param microphone response of the microphone, which gets inverted. It is taken
 *   relative to 1 kHz, so loading a file keeps a level calibration made there.
 * @param bands dB to add around each centre of [OCTAVES] or of
 *   [SpectrumAnalyzer.CENTERS] (third octaves), or empty.
 */
class FrequencyCorrection(
    private val microphone: ResponseCurve? = null,
    bands: List<Double> = emptyList(),
) {
    private val bands = bands.takeIf { list -> list.any { it != 0.0 } }?.let(::bandCurve)

    val isFlat get() = microphone == null && bands == null

    fun gainDb(frequency: Double): Double {
        val file = microphone?.let { it.at(1000.0) - it.at(frequency) } ?: 0.0
        // An extreme boost would only amplify the noise of the microphone.
        return (file + (bands?.at(frequency) ?: 0.0)).coerceIn(-MAX_GAIN_DB, MAX_GAIN_DB)
    }

    companion object {
        const val MAX_GAIN_DB = 30.0
        val OCTAVES = listOf(63.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0)
        val OCTAVE_LABELS = listOf("63", "125", "250", "500", "1k", "2k", "4k", "8k")

        /** Same correction on third octaves, or back on octaves. */
        fun convert(bands: List<Double>, toThirds: Boolean): List<Double> {
            val centers = if (toThirds) SpectrumAnalyzer.CENTERS else OCTAVES
            if (bands.size == centers.size) return bands
            if (toThirds) return bandCurve(bands).let { curve -> centers.map(curve::at) }
            return OCTAVES.indices.map { (2 + 3 * it..4 + 3 * it).sumOf { third -> bands[third] } / 3 }
        }

        private fun bandCurve(bands: List<Double>): ResponseCurve {
            val centers = if (bands.size == OCTAVES.size) OCTAVES else SpectrumAnalyzer.CENTERS
            require(bands.size == centers.size)
            return ResponseCurve(centers.toDoubleArray(), bands.toDoubleArray())
        }
    }
}

/**
 * Applies a [FrequencyCorrection] to a stream of blocks with a linear-phase FIR
 * filter (overlap-add). The output is delayed by [DELAY] samples.
 */
class CorrectionFilter(correction: FrequencyCorrection, sampleRate: Int) {
    private val responseRe: DoubleArray
    private val responseIm: DoubleArray
    private val tail = DoubleArray(SIZE)

    init {
        // Sample the wanted gain, go to the time domain, then trim and centre the impulse.
        val re = DoubleArray(SIZE) {
            val bin = if (it <= SIZE / 2) it else SIZE - it
            10.0.pow(correction.gainDb(bin * sampleRate / SIZE.toDouble()) / 20)
        }
        val im = DoubleArray(SIZE)
        fft(re, im)
        responseRe = DoubleArray(SIZE)
        responseIm = DoubleArray(SIZE)
        for (tap in 0..2 * DELAY) {
            val window = 0.5 - 0.5 * cos(PI * tap / DELAY)
            responseRe[tap] = re[(tap - DELAY + SIZE) % SIZE] / SIZE * window
        }
        fft(responseRe, responseIm)
    }

    /** Blocks may be up to [MAX_BLOCK] samples long. */
    fun process(block: FloatArray): FloatArray {
        require(block.size <= MAX_BLOCK)
        val re = DoubleArray(SIZE)
        val im = DoubleArray(SIZE)
        for (i in block.indices) re[i] = block[i].toDouble()
        fft(re, im)
        for (i in 0 until SIZE) {
            val r = re[i] * responseRe[i] - im[i] * responseIm[i]
            // Conjugated, so that a second forward transform acts as the inverse.
            im[i] = -(re[i] * responseIm[i] + im[i] * responseRe[i])
            re[i] = r
        }
        fft(re, im)
        for (i in 0 until SIZE) tail[i] += re[i] / SIZE
        val out = FloatArray(block.size) { tail[it].toFloat() }
        tail.copyInto(tail, 0, block.size, SIZE)
        tail.fill(0.0, SIZE - block.size, SIZE)
        return out
    }

    companion object {
        private const val SIZE = 16384
        const val DELAY = 2048
        const val MAX_BLOCK = SIZE - 2 * DELAY
    }
}
