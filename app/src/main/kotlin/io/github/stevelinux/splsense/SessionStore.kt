package io.github.stevelinux.splsense

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import io.github.stevelinux.splsense.core.AlertStatus
import io.github.stevelinux.splsense.core.DayScheme
import io.github.stevelinux.splsense.core.Marker
import io.github.stevelinux.splsense.core.Kml
import io.github.stevelinux.splsense.core.LevelStep
import io.github.stevelinux.splsense.core.Place
import io.github.stevelinux.splsense.core.SecondRecord
import io.github.stevelinux.splsense.core.SessionCsv
import io.github.stevelinux.splsense.core.SessionInfo
import io.github.stevelinux.splsense.core.SessionSummary
import io.github.stevelinux.splsense.ui.db
import io.github.stevelinux.splsense.ui.duration
import java.io.File
import java.io.IOException
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class SavedSession(val file: File, val summary: SessionSummary)

/** Sessions as CSV files in private storage. */
class SessionStore(private val context: Context) {
    private val directory get() = File(context.filesDir, "sessions").apply { mkdirs() }

    /** The session being written, left out of [list] until [closeActive]. */
    @Volatile
    private var active: File? = null

    fun open(info: SessionInfo): Writer {
        val name = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.ROOT).format(Date(info.startedAtMillis))
        val file = File(directory, "spl-sense-$name.csv")
        active = file
        return Writer(file, info)
    }

    fun closeActive() {
        active = null
    }

    /** A day-long file takes a while to read and never changes once closed. */
    private val summaries = ConcurrentHashMap<File, SessionSummary>()

    fun list(): List<SavedSession> = directory.listFiles { f -> f.extension == "csv" }.orEmpty()
        .filter { it != active }
        .sortedByDescending { it.name }
        .mapNotNull { file ->
            try {
                val summary = summaries[file]
                    ?: file.useLines { SessionCsv.summarize(it) }?.also { summaries[file] = it }
                summary?.let { SavedSession(file, it) }
            } catch (_: IOException) {
                null
            }
        }

    fun delete(session: SavedSession) {
        session.file.delete()
        summaries.remove(session.file)
    }

    fun shareCsv(session: SavedSession): Intent = share(session.file, "text/csv")

    /** Creates the report; call it off the main thread. */
    @Throws(IOException::class)
    fun shareReport(session: SavedSession, note: String, scheme: DayScheme): Intent {
        val file = File(reports(), session.file.nameWithoutExtension + ".pdf")
        ReportPdf(context, session.summary, note, scheme).write(file)
        return share(file, "application/pdf")
    }

    /** Every session with a position, for a map program; call it off the main thread. */
    @Throws(IOException::class)
    fun sharePlaces(sessions: List<SavedSession>): Intent {
        val dates = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        val points = sessions.mapNotNull { session ->
            val summary = session.summary
            val place = summary.place ?: return@mapNotNull null
            Kml.Point(
                name = "${summary.laeq.db()} dBA",
                description = "${dates.format(Date(summary.info.startedAtMillis))}, ${duration(summary.seconds)}, " +
                    "LAFmax ${summary.lafMax.db()} dB, ±${place.accuracyMeters.toInt()} m",
                place = place,
                step = LevelStep.of(summary.laeq),
            )
        }
        val file = File(reports(), "spl-sense.kml")
        file.writeText(Kml.document(context.getString(R.string.app_name), points))
        return share(file, "application/vnd.google-earth.kml+xml")
    }

    /** Hands an exported file to [write] and shares it. */
    @Throws(IOException::class)
    fun shareExport(name: String, mime: String, write: (File) -> Unit): Intent {
        val file = File(reports(), name)
        write(file)
        return share(file, mime)
    }

    private fun reports() = File(context.cacheDir, "reports").apply { mkdirs() }

    private fun share(file: File, mime: String): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType(mime)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri(null, uri)
        return Intent.createChooser(send, null)
    }

    /** Appends rows as they are measured; the file appears with the first one. */
    class Writer(private val file: File, private val info: SessionInfo) {
        private var started = false

        fun append(record: SecondRecord) {
            try {
                if (!started) {
                    file.writeText(SessionCsv.header(info))
                    started = true
                }
                file.appendText(SessionCsv.row(record))
            } catch (_: IOException) {
                // A full disk must not stop the live reading.
            }
        }

        fun mark(marker: Marker) = addLine(SessionCsv.marker(marker))

        fun locate(place: Place) = addLine(SessionCsv.place(place))

        /** The user turned the position off while measuring. */
        fun forgetPlace() {
            try {
                val rest = file.readLines().filterNot { it.startsWith(SessionCsv.PLACE) }
                file.writeText(rest.joinToString("\n", postfix = "\n"))
            } catch (_: IOException) {
                // As for the rows.
            }
        }

        private fun addLine(line: String) {
            if (!started) return
            try {
                file.appendText(line)
            } catch (_: IOException) {
                // As for the rows.
            }
        }

        fun finish(averageBands: List<Double>?, alert: AlertStatus?) {
            if (!started || averageBands == null) return
            try {
                file.appendText(SessionCsv.footer(averageBands, alert))
            } catch (_: IOException) {
                // The rows are already safe; only the average spectrum is missing.
            }
        }

        fun discard() {
            file.delete()
        }
    }
}
