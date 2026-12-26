package io.github.stevelinux.splsense.core

import java.util.Locale
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

data class SessionInfo(
    val startedAtMillis: Long,
    val source: String,
    val device: String,
    val offsetDb: Double,
    val calibrated: Boolean,
)

data class SessionSummary(
    val info: SessionInfo,
    val seconds: Int,
    val laeq: Double,
    val lafMax: Double,
    val lcPeak: Double,
    /** LAeq values for plotting, each covering one or more seconds. */
    val curve: List<Double>,
)

/**
 * Session file: `# key=value` lines, then one CSV row per second. Rows are
 * appended while measuring, so an interrupted session stays readable.
 */
object SessionCsv {
    fun header(info: SessionInfo) = buildString {
        appendLine("# started_at_ms=${info.startedAtMillis}")
        appendLine("# source=${clean(info.source)}")
        appendLine("# device=${clean(info.device)}")
        appendLine("# offset_db=${format(info.offsetDb)}")
        appendLine("# calibrated=${info.calibrated}")
        appendLine("second,LAeq_1s,LAFmax,LCpeak")
    }

    fun row(r: SecondRecord) =
        "${r.second},${format(r.laeq)},${format(r.lafMax)},${format(r.lcPeak)}\n"

    /** Null when the file holds no complete row. */
    fun summarize(lines: Sequence<String>, maxPoints: Int = 300): SessionSummary? {
        val meta = HashMap<String, String>()
        var count = 0
        var energy = 0.0
        var lafMax = Double.NEGATIVE_INFINITY
        var lcPeak = Double.NEGATIVE_INFINITY

        // Merge neighbouring points whenever the curve grows past twice its budget.
        val curve = ArrayList<Double>()
        var perPoint = 1
        var pending = 0.0
        var pendingCount = 0

        for (line in lines) {
            if (line.startsWith("#")) {
                val parts = line.removePrefix("#").trim().split("=", limit = 2)
                if (parts.size == 2) meta[parts[0]] = parts[1]
                continue
            }
            val cells = line.split(",")
            if (cells.size != 4) continue
            val laeq = cells[1].toDoubleOrNull() ?: continue
            val max = cells[2].toDoubleOrNull() ?: continue
            val peak = cells[3].toDoubleOrNull() ?: continue
            val e = 10.0.pow(laeq / 10)
            count++
            energy += e
            lafMax = max(lafMax, max)
            lcPeak = max(lcPeak, peak)
            pending += e
            if (++pendingCount == perPoint) {
                curve += pending / perPoint
                pending = 0.0
                pendingCount = 0
                if (curve.size == maxPoints * 2) {
                    for (i in 0 until maxPoints) curve[i] = (curve[2 * i] + curve[2 * i + 1]) / 2
                    curve.subList(maxPoints, curve.size).clear()
                    perPoint *= 2
                }
            }
        }
        if (count == 0) return null
        val info = SessionInfo(
            startedAtMillis = meta["started_at_ms"]?.toLongOrNull() ?: 0,
            source = meta["source"].orEmpty(),
            device = meta["device"].orEmpty(),
            offsetDb = meta["offset_db"]?.toDoubleOrNull() ?: 0.0,
            calibrated = meta["calibrated"].toBoolean(),
        )
        return SessionSummary(info, count, 10 * log10(energy / count), lafMax, lcPeak, curve.map { 10 * log10(it) })
    }

    private fun format(value: Double) = String.format(Locale.ROOT, "%.1f", value)
    private fun clean(text: String) = text.replace(Regex("[\\r\\n]"), " ")
}
