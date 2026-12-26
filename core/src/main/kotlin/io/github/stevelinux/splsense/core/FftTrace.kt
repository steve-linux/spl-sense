package io.github.stevelinux.splsense.core

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

data class SpectralPeak(val hz: Double, val db: Double)

/** Averages FFT frames and keeps the highest value of every line. */
class FftTrace(private val averageSeconds: Double) {
    /** Smoothed power per line, empty before the first frame. */
    var average = FloatArray(0)
        private set
    var highest = FloatArray(0)
        private set

    fun add(lines: FloatArray) {
        if (average.size != lines.size) {
            average = lines.copyOf()
            highest = lines.copyOf()
            return
        }
        val step = if (averageSeconds <= 0) 1f
        else (1 - exp(-SpectrumAnalyzer.FRAME_SECONDS / averageSeconds)).toFloat()
        // New arrays: the previous ones may still be on screen.
        average = FloatArray(lines.size) { average[it] + step * (lines[it] - average[it]) }
        highest = FloatArray(lines.size) { max(highest[it], lines[it]) }
    }

    companion object {
        /**
         * Levels for [columns] points from [lowHz] to [highHz] on a logarithmic axis.
         * Where many lines share a point the highest wins, so no tone is hidden.
         */
        fun columns(lines: FloatArray, lowHz: Double, highHz: Double, columns: Int): FloatArray {
            val lineWidth = SpectrumAnalyzer.LINE_HZ
            fun line(column: Double) = lowHz * (highHz / lowHz).pow(column / columns) / lineWidth
            return FloatArray(columns) { i ->
                val from = line(i.toDouble())
                val to = line(i + 1.0)
                val first = ceil(from).toInt()
                val last = ceil(to).toInt() - 1
                if (first > last) {
                    // Less than one line per point: draw a slope between the neighbours.
                    val middle = (from + to) / 2
                    val left = middle.toInt().coerceIn(0, lines.size - 2)
                    val t = (middle - left).toFloat().coerceIn(0f, 1f)
                    (toDb(lines[left]) * (1 - t) + toDb(lines[left + 1]) * t).toFloat()
                } else {
                    var highest = 0f
                    for (k in first.coerceAtLeast(0)..last.coerceAtMost(lines.size - 1)) highest = max(highest, lines[k])
                    toDb(highest).toFloat()
                }
            }
        }

        /** The strongest separate tones between two frequencies, loudest first. */
        fun peaks(lines: FloatArray, lowHz: Double, highHz: Double, count: Int): List<SpectralPeak> {
            val first = (lowHz / SpectrumAnalyzer.LINE_HZ).toInt().coerceAtLeast(4)
            val last = (highHz / SpectrumAnalyzer.LINE_HZ).toInt().coerceAtMost(lines.size - 5)
            val found = (first..last).filter { k ->
                lines[k] >= lines[k - 1] && lines[k] > lines[k + 1] &&
                    lines[k] > 2 * (lines[k - 4] + lines[k + 4]) && lines[k] > PROMINENCE * floorAround(lines, k)
            }
            val chosen = ArrayList<Int>()
            for (k in found.sortedByDescending { lines[it] }) {
                if (chosen.none { abs(it - k) < 5 }) chosen += k
                if (chosen.size == count) break
            }
            return chosen.map { k ->
                var sum = 0.0
                var moment = 0.0
                for (i in k - 2..k + 2) {
                    sum += lines[i]
                    moment += lines[i].toDouble() * i
                }
                // Lines are scaled for tones: undo the bandwidth of the Hann window.
                SpectralPeak(moment / sum * SpectrumAnalyzer.LINE_HZ, toDb((sum / 1.5).toFloat()))
            }
        }

        /** Median of the lines around a peak, leaving out the peak itself. */
        private fun floorAround(lines: FloatArray, k: Int): Float {
            val around = ((k - 20..k - 4) + (k + 4..k + 20)).filter { it in lines.indices }
            return around.map { lines[it] }.sorted()[around.size / 2]
        }

        fun toDb(power: Float): Double = 10 * log10(max(power, 1e-3f).toDouble())

        /** 15 dB above the floor: random noise hardly ever gets there. */
        private const val PROMINENCE = 32f
    }
}
