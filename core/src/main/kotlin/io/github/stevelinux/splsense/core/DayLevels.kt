package io.github.stevelinux.splsense.core

import java.time.Instant
import java.time.ZoneId
import kotlin.math.log10
import kotlin.math.pow

/** Hours at which day, evening and night begin. */
enum class DayScheme(val day: Int, val evening: Int, val night: Int) {
    /** Italian legislative decree 194/2005. */
    ITALY(6, 20, 22),
    /** Default of the European directive 2002/49/EC. */
    EU(7, 19, 23),
}

/** @param db energy average, null if nothing was measured in this period. */
data class PeriodLevel(val db: Double?, val measuredSeconds: Int, val totalSeconds: Int)

/** @param lden null until every period has been measured at least in part. */
data class DayLevels(val day: PeriodLevel, val evening: PeriodLevel, val night: PeriodLevel, val lden: Double?) {
    val complete get() = listOf(day, evening, night).all { it.measuredSeconds >= it.totalSeconds }
}

/** Collects LAeq,1s values by hour of the day. */
class HourlyLevels(private val startMillis: Long, private val zone: ZoneId) {
    private val energy = DoubleArray(24)
    private val seconds = IntArray(24)
    private var minute = -1
    private var hour = 0

    /** [second] counts from the start of the session. */
    fun add(second: Int, laeq: Double) {
        // Looking up the time zone is slow and the hour rarely changes.
        if (second / 60 != minute) {
            minute = second / 60
            hour = Instant.ofEpochMilli(startMillis).plusSeconds(minute * 60L).atZone(zone).hour
        }
        energy[hour] += 10.0.pow(laeq / 10)
        seconds[hour]++
    }

    /** LAeq of each hour, null where nothing was measured. */
    fun hours(): List<Double?> = List(24) { if (seconds[it] == 0) null else 10 * log10(energy[it] / seconds[it]) }

    fun levels(scheme: DayScheme): DayLevels {
        val day = period(scheme.day, scheme.evening)
        val evening = period(scheme.evening, scheme.night)
        val night = period(scheme.night, scheme.day + 24)
        val lden = if (day.db == null || evening.db == null || night.db == null) null
        else 10 * log10(
            (day.totalSeconds * 10.0.pow(day.db / 10) +
                evening.totalSeconds * 10.0.pow((evening.db + 5) / 10) +
                night.totalSeconds * 10.0.pow((night.db + 10) / 10)) / 86400,
        )
        return DayLevels(day, evening, night, lden)
    }

    private fun period(from: Int, until: Int): PeriodLevel {
        val hours = (from until until).map { it % 24 }
        val measured = hours.sumOf { seconds[it] }
        val db = if (measured == 0) null else 10 * log10(hours.sumOf { energy[it] } / measured)
        return PeriodLevel(db, measured, hours.size * 3600)
    }
}
