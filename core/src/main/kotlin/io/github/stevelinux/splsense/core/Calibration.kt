package io.github.stevelinux.splsense.core

import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Offsets that turn dBFS (RMS relative to digital full scale) into dB SPL.
 *
 * The defaults come from the Android Compatibility Definition Document:
 *  - UNPROCESSED: 94 dB SPL at 1 kHz must read RMS 520 on 16-bit samples (section 5.11);
 *  - VOICE_RECOGNITION: 90 dB SPL at 1 kHz should read RMS 2500 (section 5.4.2).
 */
object Calibration {
    val DEFAULT_OFFSET_UNPROCESSED = 94 - 20 * log10(520 / 32768.0)
    val DEFAULT_OFFSET_VOICE_RECOGNITION = 90 - 20 * log10(2500 / 32768.0)

    fun correctedOffset(currentOffset: Double, measuredDb: Double, referenceDb: Double) =
        currentOffset + referenceDb - measuredDb
}

data class CalibrationReading(val levelDb: Double, val spreadDb: Double) {
    /** A drifting source gives an unreliable offset. */
    val stable: Boolean get() = spreadDb <= 1.0
}

/** Averages consecutive block levels while the reference source is playing. */
class CalibrationCapture(private val blocks: Int) {
    private val levels = ArrayList<Double>(blocks)

    val progress: Float get() = levels.size / blocks.toFloat()
    val done: Boolean get() = levels.size >= blocks

    fun add(blockLevelDb: Double) {
        if (!done) levels += blockLevelDb
    }

    fun result(): CalibrationReading {
        check(done) { "Capture not finished" }
        val mean = 10 * log10(levels.sumOf { 10.0.pow(it / 10) } / levels.size)
        val average = levels.average()
        val spread = sqrt(levels.sumOf { (it - average) * (it - average) } / levels.size)
        return CalibrationReading(mean, spread)
    }
}
