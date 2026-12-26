package io.github.stevelinux.splsense

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import io.github.stevelinux.splsense.core.AlertStatus
import io.github.stevelinux.splsense.core.SecondRecord
import io.github.stevelinux.splsense.core.SessionCsv
import io.github.stevelinux.splsense.core.SessionInfo
import io.github.stevelinux.splsense.core.SessionSummary
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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

    fun list(): List<SavedSession> = directory.listFiles { f -> f.extension == "csv" }.orEmpty()
        .filter { it != active }
        .sortedByDescending { it.name }
        .mapNotNull { file ->
            try {
                file.useLines { SessionCsv.summarize(it) }?.let { SavedSession(file, it) }
            } catch (_: IOException) {
                null
            }
        }

    fun delete(session: SavedSession) {
        session.file.delete()
    }

    fun shareCsv(session: SavedSession): Intent = share(session.file, "text/csv")

    /** Creates the report; call it off the main thread. */
    @Throws(IOException::class)
    fun shareReport(session: SavedSession, note: String): Intent {
        val directory = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(directory, session.file.nameWithoutExtension + ".pdf")
        ReportPdf(context, session.summary, note).write(file)
        return share(file, "application/pdf")
    }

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
