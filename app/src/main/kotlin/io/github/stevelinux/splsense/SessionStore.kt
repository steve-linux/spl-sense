package io.github.stevelinux.splsense

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import androidx.core.graphics.scale
import io.github.stevelinux.splsense.core.AlertStatus
import io.github.stevelinux.splsense.core.DayScheme
import io.github.stevelinux.splsense.core.Marker
import io.github.stevelinux.splsense.core.Kml
import io.github.stevelinux.splsense.core.LevelStep
import io.github.stevelinux.splsense.core.PhotoMark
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
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** A copy of a picture in the gallery, kept with the session it belongs to. */
data class SessionPhoto(val file: File, val second: Int, val automatic: Boolean)

data class SavedSession(val file: File, val summary: SessionSummary, val photos: List<SessionPhoto> = emptyList())

/** Sessions as CSV files in private storage. */
class SessionStore(private val context: Context) {
    private val directory get() = File(context.filesDir, "sessions").apply { mkdirs() }

    /** The session being written, left out of [list] until [closeActive]. */
    @Volatile
    private var active: File? = null

    private fun sessionFile(startedAtMillis: Long): File {
        val name = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.ROOT).format(Date(startedAtMillis))
        return File(directory, "spl-sense-$name.csv")
    }

    private fun photoDirectory(session: File) = File(context.filesDir, "photos/${session.nameWithoutExtension}")

    fun open(info: SessionInfo): Writer {
        val file = sessionFile(info.startedAtMillis)
        active = file
        return Writer(file, info, photoDirectory(file))
    }

    /**
     * Keeps a smaller copy of [picture] with the session that began at
     * [startedAtMillis], running or not. Returns false if that session is gone
     * or the copy cannot be written. Call it off the main thread.
     */
    fun addPhoto(startedAtMillis: Long, second: Int, automatic: Boolean, picture: Bitmap): Boolean = synchronized(FILES) {
        val session = sessionFile(startedAtMillis)
        if (!session.exists()) return false
        val folder = photoDirectory(session)
        val file = File(folder, "$second-${UUID.randomUUID().toString().take(8)}.jpg")
        try {
            folder.mkdirs()
            val scale = PHOTO_SIZE / maxOf(picture.width, picture.height).toFloat()
            val small = if (scale >= 1) picture
            else picture.scale((picture.width * scale).toInt().coerceAtLeast(1), (picture.height * scale).toInt().coerceAtLeast(1))
            file.outputStream().use { if (!small.compress(Bitmap.CompressFormat.JPEG, 85, it)) throw IOException("Photo not written") }
            session.appendText(SessionCsv.photo(PhotoMark(second, automatic, file.name)))
            summaries.remove(session)
            true
        } catch (_: IOException) {
            file.delete()
            false
        }
    }

    /** Takes a picture out of a closed session; the one in the gallery stays. */
    fun removePhoto(session: SavedSession, photo: SessionPhoto) = synchronized(FILES) {
        try {
            val rest = session.file.readLines().filterNot { it.startsWith("# photo=") && it.endsWith(";" + photo.file.name) }
            session.file.writeText(rest.joinToString("\n", postfix = "\n"))
        } catch (_: IOException) {
            // Without its file the picture is no longer shown anyway.
        }
        photo.file.delete()
        summaries.remove(session.file)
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
                summary?.let {
                    val folder = photoDirectory(file)
                    // The copies are missing if the session was restored from a backup.
                    val photos = it.photos.map { p -> SessionPhoto(File(folder, p.file), p.second, p.automatic) }
                        .filter { photo -> photo.file.exists() }.sortedBy(SessionPhoto::second)
                    SavedSession(file, it, photos)
                }
            } catch (_: IOException) {
                null
            }
        }

    fun delete(session: SavedSession) {
        session.file.delete()
        photoDirectory(session.file).deleteRecursively()
        summaries.remove(session.file)
    }

    fun shareCsv(session: SavedSession): Intent = share(session.file, "text/csv")

    /** Creates the report; call it off the main thread. */
    @Throws(IOException::class)
    fun shareReport(session: SavedSession, note: String, scheme: DayScheme, withPhotos: Boolean): Intent {
        val file = File(reports(), session.file.nameWithoutExtension + ".pdf")
        ReportPdf(context, session.summary, note, scheme, if (withPhotos) session.photos else emptyList()).write(file)
        return share(file, "application/pdf")
    }

    fun sharePhoto(photo: SessionPhoto): Intent = share(photo.file, "image/jpeg")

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
    class Writer(private val file: File, private val info: SessionInfo, private val photos: File) {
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
        fun forgetPlace() = synchronized(FILES) {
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

        fun discard() = synchronized(FILES) {
            file.delete()
            photos.deleteRecursively()
        }
    }

    private companion object {
        /** Held while a session file is rewritten or gets a picture. */
        val FILES = Any()
        const val PHOTO_SIZE = 1600
    }
}
