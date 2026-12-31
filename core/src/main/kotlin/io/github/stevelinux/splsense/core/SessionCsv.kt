package io.github.stevelinux.splsense.core

import java.time.ZoneId
import java.util.Locale
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

data class SessionInfo(
    val startedAtMillis: Long,
    val source: String,
    val device: String,
    val offsetDb: Double,
    val calibrated: Boolean,
    /** What corrects the frequency response, empty if nothing does. */
    val frequencyCorrection: String = "",
)

/** A note written while measuring. */
data class Marker(val second: Int, val text: String)

/** A picture taken while measuring; [file] is only a name. */
data class PhotoMark(val second: Int, val automatic: Boolean, val file: String)

data class SessionSummary(
    val info: SessionInfo,
    val seconds: Int,
    val laeq: Double,
    val lafMax: Double,
    val lcPeak: Double,
    /** Percentiles of LAeq,1s. */
    val l10: Double,
    val l50: Double,
    val l90: Double,
    val nioshDose: Double,
    val oshaDose: Double,
    /** Average third-octave levels, null if the session was interrupted. */
    val bands: List<Double>?,
    /** Final state of the threshold alert, null if it was off. */
    val alert: AlertStatus?,
    /** LAeq values for plotting, each covering one or more seconds. */
    val curve: List<Double>,
    val markers: List<Marker>,
    /** Levels by hour of the day, for long measurements. */
    val hourly: HourlyLevels,
    /** Null unless the user chose to save it. */
    val place: Place?,
    val photos: List<PhotoMark> = emptyList(),
) {
    /** Long enough for levels by time of day to say something. */
    val isLong get() = seconds >= 3 * 3600
}

/**
 * Session file: `# key=value` lines, then one CSV row per second. Rows are
 * appended while measuring, so an interrupted session stays readable.
 */
object SessionCsv {
    /** Start of the line that holds the position. */
    const val PLACE = "# place="

    fun header(info: SessionInfo) = buildString {
        appendLine("# started_at_ms=${info.startedAtMillis}")
        appendLine("# source=${clean(info.source)}")
        appendLine("# device=${clean(info.device)}")
        appendLine("# offset_db=${format(info.offsetDb)}")
        appendLine("# calibrated=${info.calibrated}")
        appendLine("# frequency_correction=${clean(info.frequencyCorrection)}")
        appendLine("second,LAeq_1s,LAFmax,LCpeak")
    }

    fun row(r: SecondRecord) =
        "${r.second},${format(r.laeq)},${format(r.lafMax)},${format(r.lcPeak)}\n"

    /** Written as soon as it is known; a later, better one replaces it. */
    fun place(p: Place) =
        String.format(Locale.ROOT, PLACE + "%.6f;%.6f;%.0f\n", p.latitude, p.longitude, p.accuracyMeters)

    /** Goes between the rows, so it is kept even if the session is interrupted. */
    fun marker(m: Marker) = "# marker=${m.second};${clean(m.text)}\n"

    /** Also written after the end, if the picture took longer than the session. */
    fun photo(p: PhotoMark) = "# photo=${p.second};${if (p.automatic) "auto" else "manual"};${clean(p.file)}\n"

    /** Last lines of a session that ended normally. */
    fun footer(averageBands: List<Double>, alert: AlertStatus? = null) = buildString {
        append("# bands_dbz=${averageBands.joinToString(";", transform = ::format)}\n")
        if (alert != null) {
            append("# alert=${alert.rule.thresholdDb};${alert.rule.holdSeconds};${alert.events};${alert.secondsAbove}\n")
        }
    }

    /** Null when the file holds no complete row. */
    fun summarize(lines: Sequence<String>, maxPoints: Int = 300, zone: ZoneId = ZoneId.systemDefault()): SessionSummary? {
        val meta = HashMap<String, String>()
        val markers = ArrayList<Marker>()
        val photos = ArrayList<PhotoMark>()
        var hourly: HourlyLevels? = null
        var count = 0
        var energy = 0.0
        var lafMax = Double.NEGATIVE_INFINITY
        var lcPeak = Double.NEGATIVE_INFINITY
        val histogram = IntArray(2000)
        val niosh = DoseMeter(DoseStandard.NIOSH)
        val osha = DoseMeter(DoseStandard.OSHA)

        // Merge neighbouring points whenever the curve grows past twice its budget.
        val curve = ArrayList<Double>()
        var perPoint = 1
        var pending = 0.0
        var pendingCount = 0

        for (line in lines) {
            if (line.startsWith("#")) {
                val parts = line.removePrefix("#").trim().split("=", limit = 2)
                if (parts.size != 2) continue
                if (parts[0] == "marker") {
                    val (second, text) = parts[1].split(";", limit = 2).takeIf { it.size == 2 } ?: continue
                    second.toIntOrNull()?.let { markers += Marker(it, text) }
                } else if (parts[0] == "photo") {
                    val (second, kind, file) = parts[1].split(";", limit = 3).takeIf { it.size == 3 } ?: continue
                    second.toIntOrNull()?.let { photos += PhotoMark(it, kind == "auto", file) }
                } else meta[parts[0]] = parts[1]
                continue
            }
            val cells = line.split(",")
            if (cells.size != 4) continue
            val laeq = cells[1].toDoubleOrNull() ?: continue
            val max = cells[2].toDoubleOrNull() ?: continue
            val peak = cells[3].toDoubleOrNull() ?: continue
            val hours = hourly ?: HourlyLevels(meta["started_at_ms"]?.toLongOrNull() ?: 0, zone).also { hourly = it }
            hours.add(cells[0].toIntOrNull() ?: count, laeq)
            val e = 10.0.pow(laeq / 10)
            count++
            energy += e
            histogram[(laeq * 10).roundToInt().coerceIn(histogram.indices)]++
            niosh.add(laeq, 1.0)
            osha.add(laeq, 1.0)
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
        if (count == 0 || hourly == null) return null
        val info = SessionInfo(
            startedAtMillis = meta["started_at_ms"]?.toLongOrNull() ?: 0,
            source = meta["source"].orEmpty(),
            device = meta["device"].orEmpty(),
            offsetDb = meta["offset_db"]?.toDoubleOrNull() ?: 0.0,
            calibrated = meta["calibrated"].toBoolean(),
            frequencyCorrection = meta["frequency_correction"].orEmpty(),
        )
        return SessionSummary(
            info = info,
            seconds = count,
            laeq = 10 * log10(energy / count),
            lafMax = lafMax,
            lcPeak = lcPeak,
            l10 = exceededBy(histogram, count * 0.10),
            l50 = exceededBy(histogram, count * 0.50),
            l90 = exceededBy(histogram, count * 0.90),
            nioshDose = niosh.percent,
            oshaDose = osha.percent,
            bands = meta["bands_dbz"]?.split(";")?.mapNotNull { it.toDoubleOrNull() }
                ?.takeIf { it.size == SpectrumAnalyzer.LABELS.size },
            alert = meta["alert"]?.split(";")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 4 }
                ?.let { AlertStatus(AlertRule(it[0], it[1]), events = it[2], secondsAbove = it[3]) },
            curve = curve.map { 10 * log10(it) },
            markers = markers,
            hourly = hourly,
            place = meta["place"]?.split(";")?.mapNotNull { it.toDoubleOrNull() }?.takeIf { it.size == 3 }
                ?.let { Place(it[0], it[1], it[2]) },
            photos = photos,
        )
    }

    private fun exceededBy(histogram: IntArray, target: Double): Double {
        var seen = 0
        for (bin in histogram.indices.reversed()) {
            seen += histogram[bin]
            if (seen > 0 && seen >= target) return bin / 10.0
        }
        return 0.0
    }

    private fun format(value: Double) = String.format(Locale.ROOT, "%.1f", value)
    private fun clean(text: String) = text.replace(Regex("[\\r\\n]"), " ")
}
