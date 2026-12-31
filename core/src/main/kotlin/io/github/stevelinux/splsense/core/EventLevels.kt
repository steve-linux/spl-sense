package io.github.stevelinux.splsense.core

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** What to keep under control during an event. */
data class EventRule(
    val windowMinutes: Int = 15,
    /** A or C. */
    val weighting: Weighting = Weighting.A,
    val limitDb: Int = 95,
    /** Level where the audience is minus level where the phone is. */
    val audienceA: Double = 0.0,
    val audienceC: Double = 0.0,
) {
    val audienceDb get() = if (weighting == Weighting.C) audienceC else audienceA
}

data class EventStatus(
    val rule: EventRule,
    /** Rolling Leq where the audience is. */
    val leq: Double,
    /** Seconds in the window so far; it slides once it is full. */
    val filledSeconds: Int,
    /**
     * Seconds until the limit is crossed, upwards or back downwards, if the level
     * stays as it has been lately. Null if it would not be crossed.
     */
    val crossingSeconds: Int?,
) {
    /** What is left before the limit, negative beyond it. Computed on the values as shown. */
    val marginDb get() = rule.limitDb - (leq * 10).roundToInt() / 10.0
    val over get() = marginDb < 0
}

/** Average level of the last minutes, for every window up to an hour. */
class RollingLeq {
    private val energyA = DoubleArray(MAX_SECONDS)
    private val energyC = DoubleArray(MAX_SECONDS)
    private var count = 0L

    /** Takes the LAeq and LCeq of one second. */
    fun add(laeq: Double, lceq: Double) {
        val at = (count++ % MAX_SECONDS).toInt()
        energyA[at] = 10.0.pow(laeq / 10)
        energyC[at] = 10.0.pow(lceq / 10)
    }

    /** Null before the first second. */
    fun status(rule: EventRule): EventStatus? {
        if (count == 0L) return null
        val energy = if (rule.weighting == Weighting.C) energyC else energyA
        val window = rule.windowMinutes * 60
        val filled = min(count, window.toLong()).toInt()
        // Energy of the second that lies [age] seconds back, 0 being the latest.
        fun past(age: Int) = energy[((count - 1 - age) % MAX_SECONDS).toInt()]

        var sum = 0.0
        for (age in 0 until filled) sum += past(age)
        val leq = 10 * log10(sum / filled) + rule.audienceDb

        val recent = min(filled, (window / 4).coerceAtMost(60))
        var lately = 0.0
        for (age in 0 until recent) lately += past(age)
        lately /= recent
        val status = EventStatus(rule, leq, filled, null)
        // The limit as an energy where the phone is; what reads as the limit is still within it.
        val limit = 10.0.pow((rule.limitDb + 0.05 - rule.audienceDb) / 10)
        var crossing: Int? = null
        if (filled >= MIN_FORECAST_SECONDS) {
            for (ahead in 1..window) {
                sum += lately
                val size = min(filled + ahead, window)
                if (filled + ahead > window) sum -= past(window - ahead)
                if (sum / size >= limit != status.over) {
                    crossing = ahead
                    break
                }
            }
        }
        return status.copy(crossingSeconds = crossing)
    }

    private companion object {
        const val MAX_SECONDS = 3600
        const val MIN_FORECAST_SECONDS = 10
    }
}

/** Where the colours of a level change. */
data class LevelScale(val mediumDb: Double, val highDb: Double) {
    fun step(db: Double) = if (db >= highDb) LevelStep.HIGH else if (db >= mediumDb) LevelStep.MEDIUM else LevelStep.LOW

    companion object {
        /** The usual hearing-risk steps. */
        val HEARING = LevelScale(LevelStep.MEDIUM.fromDb, LevelStep.HIGH.fromDb)
        private const val NEAR_DB = 3.0

        /** For levels read where the phone is; amber begins shortly below the limit. */
        fun of(rule: EventRule): LevelScale {
            val high = max(0.0, rule.limitDb - rule.audienceDb)
            return LevelScale(high - NEAR_DB, high)
        }
    }
}
