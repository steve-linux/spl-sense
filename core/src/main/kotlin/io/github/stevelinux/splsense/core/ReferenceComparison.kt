package io.github.stevelinux.splsense.core

import kotlin.math.abs

/** Outcome of measuring the same sound with this app and a reference meter. */
data class ComparisonResult(
    /** dB to add to this app's readings. */
    val differenceDb: Double,
    /** Typical disagreement left after the correction. */
    val spreadDb: Double,
    val referenceDb: Double,
    /** Seconds by which the reference display trails the sound. */
    val lagSeconds: Double,
    val issue: Issue?,
) {
    enum class Issue {
        /** Below this level the phone's own noise takes part in the reading. */
        TOO_QUIET,
        /** The two instruments do not follow each other. */
        INCONSISTENT,
        /** The gap depends on the level: no single correction can be right. */
        NOT_LINEAR,
    }
}

/**
 * Collects the readings of both instruments over time. The reference display
 * updates late and slowly, so the delay is searched for along with the offset.
 */
class ReferenceComparison {
    private class Sample(val time: Double, val db: Double)

    private val phone = ArrayList<Sample>()
    private val reference = ArrayList<Sample>()
    private var candidate: Double? = null

    /** Seconds of usable readings over [NEEDED_SECONDS]. */
    val progress: Float get() = (coveredSeconds() / NEEDED_SECONDS.toFloat()).coerceAtMost(1f)
    val done: Boolean get() = coveredSeconds() >= NEEDED_SECONDS

    fun addPhone(time: Double, db: Double) {
        phone += Sample(time, db)
    }

    /** A value counts once two pictures in a row agree: digits may change mid-picture. */
    fun addReference(time: Double, db: Double) {
        if (candidate == db) reference += Sample(time, db)
        candidate = db
    }

    /** Null until [done] or if the two series never overlap. */
    fun result(): ComparisonResult? {
        if (!done) return null
        val options = LAGS.mapNotNull { lag ->
            val pairs = pairs(lag)
            if (pairs.size < reference.size / 2 || pairs.isEmpty()) return@mapNotNull null
            val middle = median(pairs.map { it.second - it.first })
            Triple(lag, middle, 1.4826 * median(pairs.map { abs(it.second - it.first - middle) }))
        }
        val tightest = options.minOfOrNull { it.third } ?: return null
        // A steady sound fits every delay equally well: then keep the shortest.
        val (lag, middle, spread) = options.first { it.third <= tightest + 0.05 }
        val tolerance = maxOf(1.0, 3 * spread)
        val all = pairs(lag)
        val good = all.filter { abs(it.second - it.first - middle) <= tolerance }
        val level = median(good.map { it.second })
        val issue = when {
            level < MIN_LEVEL -> ComparisonResult.Issue.TOO_QUIET
            !linear(all) -> ComparisonResult.Issue.NOT_LINEAR
            spread > MAX_SPREAD || good.size < 0.7 * all.size -> ComparisonResult.Issue.INCONSISTENT
            else -> null
        }
        return ComparisonResult(good.map { it.second - it.first }.average(), spread, level, lag, issue)
    }

    private fun coveredSeconds() = reference.map { it.time.toLong() }.distinct().size

    /** Phone and reference level for each reference reading. */
    private fun pairs(lag: Double): List<Pair<Double, Double>> {
        var i = 0
        return reference.mapNotNull { r ->
            val time = r.time - lag
            while (i + 1 < phone.size && abs(phone[i + 1].time - time) <= abs(phone[i].time - time)) i++
            phone.getOrNull(i)?.takeIf { abs(it.time - time) < 0.3 }?.let { it.db to r.db }
        }
    }

    /**
     * False if the points lie on a line that is clearly not parallel to the diagonal.
     * Uses the median of the slopes between points, which misread values can't tilt.
     */
    private fun linear(pairs: List<Pair<Double, Double>>): Boolean {
        val points = pairs.filterIndexed { i, _ -> i % (pairs.size / 60 + 1) == 0 }
        val slopes = points.flatMapIndexed { i, a ->
            points.drop(i + 1).filter { b -> abs(b.first - a.first) > 3 }
                .map { b -> (b.second - a.second) / (b.first - a.first) }
        }
        // With a steady sound there is nothing to judge.
        if (slopes.size < points.size) return true
        val slope = median(slopes)
        val intercepts = points.map { it.second - slope * it.first }
        val middle = median(intercepts)
        val scatter = 1.4826 * median(intercepts.map { abs(it - middle) })
        return slope in 0.85..1.15 || scatter > MAX_SPREAD
    }

    private fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        val half = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[half] else (sorted[half - 1] + sorted[half]) / 2
    }

    companion object {
        const val NEEDED_SECONDS = 15
        const val MIN_LEVEL = 50.0
        private const val MAX_SPREAD = 1.0
        private val LAGS = (0..30).map { it / 10.0 }
    }
}
