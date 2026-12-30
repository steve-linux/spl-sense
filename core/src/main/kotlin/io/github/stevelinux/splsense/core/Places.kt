package io.github.stevelinux.splsense.core

import java.util.Locale

/** @param accuracyMeters radius within which the device believes to be. */
data class Place(val latitude: Double, val longitude: Double, val accuracyMeters: Double)

/** Hearing-risk steps used for every coloured level. */
enum class LevelStep(val fromDb: Double) {
    LOW(Double.NEGATIVE_INFINITY), MEDIUM(70.0), HIGH(85.0);

    companion object {
        fun of(db: Double) = entries.last { db >= it.fromDb }
    }
}

/** Points for Google Earth and other map programs. */
object Kml {
    data class Point(val name: String, val description: String, val place: Place, val step: LevelStep)

    fun document(title: String, points: List<Point>) = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<kml xmlns=\"http://www.opengis.net/kml/2.2\"><Document><name>${escape(title)}</name>\n")
        for (step in LevelStep.entries) {
            append("<Style id=\"${step.name}\"><IconStyle><color>${COLORS.getValue(step)}</color><Icon><href>$ICON</href></Icon></IconStyle></Style>\n")
        }
        for (p in points) {
            // KML puts the longitude first.
            val at = String.format(Locale.ROOT, "%.6f,%.6f", p.place.longitude, p.place.latitude)
            append("<Placemark><name>${escape(p.name)}</name><description>${escape(p.description)}</description>")
            append("<styleUrl>#${p.step.name}</styleUrl><Point><coordinates>$at</coordinates></Point></Placemark>\n")
        }
        append("</Document></kml>\n")
    }

    private fun escape(text: String) = text
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    /** Alpha, blue, green, red. */
    private val COLORS = mapOf(LevelStep.LOW to "ff8b9e00", LevelStep.MEDIUM to "ff00a5ff", LevelStep.HIGH to "ff2f2fd3")
    private const val ICON = "http://maps.google.com/mapfiles/kml/shapes/placemark_circle.png"
}

/** How a point on a floor plan compares with the others: within 3 dB is even coverage. */
object Coverage {
    fun median(levels: List<Double>): Double {
        val sorted = levels.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[middle] else (sorted[middle - 1] + sorted[middle]) / 2
    }

    fun step(level: Double, median: Double): LevelStep {
        val distance = kotlin.math.abs(level - median)
        return if (distance <= 3) LevelStep.LOW else if (distance <= 6) LevelStep.MEDIUM else LevelStep.HIGH
    }
}
