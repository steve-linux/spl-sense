package io.github.stevelinux.splsense.core

import kotlin.math.log10
import kotlin.math.pow

/** Noise dose criterion: 100 % is reached after 8 hours at [criterionDb]. */
enum class DoseStandard(val criterionDb: Double, val exchangeDb: Double, val thresholdDb: Double) {
    NIOSH(85.0, 3.0, 80.0),
    OSHA(90.0, 5.0, 80.0),
}

class DoseMeter(private val standard: DoseStandard) {
    var percent = 0.0
        private set

    fun add(levelDb: Double, seconds: Double) {
        if (levelDb < standard.thresholdDb) return
        val allowed = EIGHT_HOURS / 2.0.pow((levelDb - standard.criterionDb) / standard.exchangeDb)
        percent += 100 * seconds / allowed
    }
}

const val EIGHT_HOURS = 8 * 3600.0

/** Daily exposure level LEX,8h (ISO 9612), assuming silence for the rest of the day. */
fun dailyExposure(laeq: Double, seconds: Double) = laeq + 10 * log10(seconds / EIGHT_HOURS)
