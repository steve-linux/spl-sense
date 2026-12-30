package io.github.stevelinux.splsense.core

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Speed(val seconds: Double) { FAST(0.125), SLOW(1.0) }

data class Levels(
    val current: Double,
    val min: Double,
    val max: Double,
)

data class WeightedLevels(
    val fast: Levels,
    val slow: Levels,
    val leq: Double,
    val l10: Double,
    val l50: Double,
    val l90: Double,
    /** Energy average of the last processed block. */
    val block: Double,
) {
    operator fun get(speed: Speed) = if (speed == Speed.FAST) fast else slow
}

/** One row of a saved session. */
data class SecondRecord(
    val second: Int,
    val laeq: Double,
    val lafMax: Double,
    val lcPeak: Double,
    /** Not saved in the file. */
    val lceq: Double = Double.NaN,
)

data class Snapshot(
    val seconds: Double,
    val a: WeightedLevels,
    val c: WeightedLevels,
    val z: WeightedLevels,
    val lcPeak: Double,
    val nioshDose: Double,
    val oshaDose: Double,
    val lex8h: Double,
    /** Samples reached digital full scale in the last second. */
    val clipping: Boolean,
    /** Only digital zeros arrive: the microphone is muted or blocked. */
    val muted: Boolean,
) {
    operator fun get(weighting: Weighting) = when (weighting) {
        Weighting.A -> a
        Weighting.C -> c
        Weighting.Z -> z
    }
}

/**
 * Sound level meter. Feed it consecutive blocks of samples in -1..1.
 * All weightings run in parallel, so changing the displayed one loses no data.
 */
class LevelMeter(private val sampleRate: Int, private val offsetDb: Double) {
    private val channels = Weighting.entries.map { Channel(it) }
    private val a = channels[Weighting.A.ordinal]
    private val c = channels[Weighting.C.ordinal]
    private val z = channels[Weighting.Z.ordinal]
    private val niosh = DoseMeter(DoseStandard.NIOSH)
    private val osha = DoseMeter(DoseStandard.OSHA)

    private var warmupLeft = (sampleRate * WARMUP_SECONDS).toInt()
    private var samples = 0L
    private var peakC = 0.0
    private var sinceClip = Int.MAX_VALUE
    private var zeroRun = 0

    private var secondSamples = 0
    private var secondSumA = 0.0
    private var secondSumC = 0.0
    private var secondMaxA = 0.0
    private var secondPeakC = 0.0
    private var secondIndex = 0

    /**
     * Returns the one-second records completed by this block. [raw] is the block as
     * the microphone delivered it, used to detect clipping and a muted microphone.
     */
    fun process(block: FloatArray, raw: FloatArray = block): List<SecondRecord> {
        val records = ArrayList<SecondRecord>(1)
        channels.forEach { it.beginBlock() }
        for (i in block.indices) {
            val x = block[i].toDouble()
            val magnitude = abs(raw[i].toDouble())
            if (magnitude >= CLIP_LEVEL) sinceClip = 0 else if (sinceClip < Int.MAX_VALUE) sinceClip++
            if (magnitude == 0.0) { if (zeroRun < Int.MAX_VALUE) zeroRun++ } else zeroRun = 0

            if (warmupLeft > 0) {
                channels.forEach { it.warmUp(x) }
                if (--warmupLeft == 0) channels.forEach { it.start() }
                continue
            }

            val squareA = a.add(x)
            z.add(x)
            val squareC = c.add(x)
            samples++
            if (squareC > peakC) peakC = squareC
            if (squareC > secondPeakC) secondPeakC = squareC
            if (a.fast > secondMaxA) secondMaxA = a.fast
            secondSumA += squareA
            secondSumC += squareC
            if (++secondSamples == sampleRate) records += finishSecond()
        }
        channels.forEach { it.endBlock() }
        return records
    }

    /** Null until the filters have settled. */
    fun snapshot(): Snapshot? {
        if (samples == 0L) return null
        val seconds = samples / sampleRate.toDouble()
        val levelsA = a.levels()
        return Snapshot(
            seconds = seconds,
            a = levelsA,
            c = c.levels(),
            z = z.levels(),
            lcPeak = toDb(peakC),
            nioshDose = niosh.percent,
            oshaDose = osha.percent,
            lex8h = dailyExposure(levelsA.leq, seconds),
            clipping = sinceClip < sampleRate,
            muted = zeroRun >= sampleRate / 2,
        )
    }

    private fun finishSecond(): SecondRecord {
        val laeq = toDb(secondSumA / sampleRate)
        niosh.add(laeq, 1.0)
        osha.add(laeq, 1.0)
        val record = SecondRecord(secondIndex++, laeq, toDb(secondMaxA), toDb(secondPeakC), toDb(secondSumC / sampleRate))
        secondSamples = 0
        secondSumA = 0.0
        secondSumC = 0.0
        secondMaxA = 0.0
        secondPeakC = 0.0
        return record
    }

    private fun toDb(meanSquare: Double) = 10 * log10(max(meanSquare, FLOOR)) + offsetDb

    private inner class Channel(weighting: Weighting) {
        private val filter = WeightingFilter(weighting, sampleRate)
        private val fastStep = 1 - exp(-1 / (Speed.FAST.seconds * sampleRate))
        private val slowStep = 1 - exp(-1 / (Speed.SLOW.seconds * sampleRate))
        private val histogram = IntArray(HISTOGRAM_BINS)
        private var histogramCount = 0

        var fast = 0.0
            private set
        private var slow = 0.0
        private var fastMin = Double.MAX_VALUE
        private var fastMax = 0.0
        private var slowMin = Double.MAX_VALUE
        private var slowMax = 0.0
        private var sum = 0.0
        private var count = 0L
        private var blockSum = 0.0
        private var blockCount = 0
        private var blockDb = 0.0

        fun warmUp(x: Double) {
            val y = filter.process(x)
            fast += fastStep * (y * y - fast)
        }

        /** Starts both detectors from the settled level, so Min is not a start-up artefact. */
        fun start() {
            slow = fast
        }

        fun add(x: Double): Double {
            val y = filter.process(x)
            val square = y * y
            fast += fastStep * (square - fast)
            slow += slowStep * (square - slow)
            fastMin = min(fastMin, fast)
            fastMax = max(fastMax, fast)
            slowMin = min(slowMin, slow)
            slowMax = max(slowMax, slow)
            sum += square
            count++
            blockSum += square
            blockCount++
            return square
        }

        fun beginBlock() {
            blockSum = 0.0
            blockCount = 0
        }

        fun endBlock() {
            if (blockCount == 0) return
            blockDb = toDb(blockSum / blockCount)
            val bin = (toDb(fast) * BINS_PER_DB).roundToInt().coerceIn(0, HISTOGRAM_BINS - 1)
            histogram[bin]++
            histogramCount++
        }

        fun levels() = WeightedLevels(
            fast = Levels(toDb(fast), toDb(fastMin), toDb(fastMax)),
            slow = Levels(toDb(slow), toDb(slowMin), toDb(slowMax)),
            leq = toDb(sum / count),
            l10 = exceededBy(0.10),
            l50 = exceededBy(0.50),
            l90 = exceededBy(0.90),
            block = blockDb,
        )

        /** Level exceeded for the given fraction of the time. */
        private fun exceededBy(fraction: Double): Double {
            val target = max(1.0, histogramCount * fraction)
            var seen = 0
            for (bin in HISTOGRAM_BINS - 1 downTo 0) {
                seen += histogram[bin]
                if (seen >= target) return bin / BINS_PER_DB
            }
            return 0.0
        }
    }

    private companion object {
        const val WARMUP_SECONDS = 0.5
        const val CLIP_LEVEL = 0.999
        const val FLOOR = 1e-14
        const val BINS_PER_DB = 10.0
        const val HISTOGRAM_BINS = 1600
    }
}
