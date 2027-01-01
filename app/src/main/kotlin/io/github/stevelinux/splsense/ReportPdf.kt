package io.github.stevelinux.splsense

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import io.github.stevelinux.splsense.core.DayScheme
import io.github.stevelinux.splsense.core.SessionSummary
import io.github.stevelinux.splsense.core.SpectrumAnalyzer
import io.github.stevelinux.splsense.core.dailyExposure
import io.github.stevelinux.splsense.ui.db
import io.github.stevelinux.splsense.ui.duration
import io.github.stevelinux.splsense.ui.loadPicture
import io.github.stevelinux.splsense.ui.markLabels
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** A4 report of a saved session: one page, more only for many notes or for photos. */
class ReportPdf(
    private val context: Context,
    private val summary: SessionSummary,
    private val note: String,
    private val scheme: DayScheme,
    private val photos: List<SessionPhoto> = emptyList(),
) {
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val shape = Paint(Paint.ANTI_ALIAS_FLAG)

    fun write(file: File) {
        val document = PdfDocument()
        try {
            var written = 0
            var number = 1
            do {
                val page = document.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, number).create())
                written = if (number == 1) draw(page.canvas) else page.canvas.markers(written, MARGIN + 18f, HEIGHT - MARGIN)
                document.finishPage(page)
                number++
            } while (written < summary.markers.size)
            var shown = 0
            while (shown < minOf(photos.size, MAX_PHOTOS)) {
                val page = document.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, number++).create())
                shown = drawPhotos(page.canvas, shown)
                document.finishPage(page)
            }
            file.outputStream().use(document::writeTo)
        } finally {
            document.close()
        }
    }

    /** Draws the first page and returns how many notes found room on it. */
    fun draw(canvas: Canvas): Int {
        canvas.drawColor(Color.WHITE)
        val info = summary.info
        var y = MARGIN + 18f
        canvas.label(context.getString(R.string.report_title), MARGIN, y, 20f, INK, bold = true)
        canvas.label(context.getString(R.string.app_name), RIGHT, y, 11f, ACCENT, bold = true, align = Paint.Align.RIGHT)

        y += 26
        val date = DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT).format(Date(info.startedAtMillis))
        y = canvas.field(R.string.report_date, date, y)
        y = canvas.field(R.string.time, duration(summary.seconds), y)
        val microphone = if (info.device == "built-in") context.getString(R.string.builtin_mic) else info.device
        y = canvas.field(R.string.cal_mic, microphone, y)
        y = canvas.field(
            R.string.tab_calibration,
            context.getString(if (info.calibrated) R.string.calibrated_tag else R.string.uncalibrated_tag),
            y,
        )
        if (info.frequencyCorrection.isNotEmpty()) {
            y = canvas.field(
                R.string.freq_title, info.frequencyCorrection
                    .replace("octaves", context.getString(R.string.report_bands_correction))
                    .replace("thirds", context.getString(R.string.report_thirds_correction)),
                y,
            )
        }
        summary.alert?.let {
            y = canvas.field(
                R.string.alert_title,
                context.getString(R.string.report_alert, it.rule.thresholdDb, it.events, duration(it.secondsAbove)),
                y,
            )
        }
        summary.place?.let {
            val at = String.format(Locale.ROOT, "%.5f, %.5f (±%.0f m)", it.latitude, it.longitude, it.accuracyMeters)
            y = canvas.field(R.string.place_title, at, y)
        }
        if (note.isNotBlank()) y = canvas.field(R.string.report_note, note.trim(), y, maxLines = 4)

        y += 8
        val main = listOf(
            "LAeq" to summary.laeq.db(), "LAFmax" to summary.lafMax.db(), "LCpeak" to summary.lcPeak.db(),
            "LEX,8h" to dailyExposure(summary.laeq, summary.seconds.toDouble()).db(),
        )
        val secondary = listOf(
            "L10" to summary.l10.db(), "L50" to summary.l50.db(), "L90" to summary.l90.db(),
            context.getString(R.string.dose_niosh) to "${summary.nioshDose.db()}%",
            context.getString(R.string.dose_osha) to "${summary.oshaDose.db()}%",
        )
        y = canvas.values(main, y, 22f)
        y = canvas.values(secondary, y, 14f)
        if (summary.isLong) {
            val levels = summary.hourly.levels(scheme)
            fun hours(from: Int, to: Int) = String.format(Locale.ROOT, " %02d-%02d", from, to)
            y = canvas.values(
                listOf(
                    "Lden" to (levels.lden?.db() ?: "–"),
                    "Lday" + hours(scheme.day, scheme.evening) to (levels.day.db?.db() ?: "–"),
                    "Levening" + hours(scheme.evening, scheme.night) to (levels.evening.db?.db() ?: "–"),
                    "Lnight" + hours(scheme.night, scheme.day) to (levels.night.db?.db() ?: "–"),
                ),
                y, 14f,
            )
        }

        y += 14
        canvas.label(context.getString(R.string.report_curve), MARGIN, y, 11f, INK, bold = true)
        y = canvas.curve(y + 14, 150f)

        summary.bands?.let { bands ->
            y += 30
            canvas.label(context.getString(R.string.report_bands), MARGIN, y, 11f, INK, bold = true)
            canvas.bands(bands, y + 12, 130f)
            y += 12 + 130 + 12
        }

        val method = if (summary.isLong) context.getString(R.string.monitor_note) + " " else ""
        val footer = context.getString(R.string.report_method) + " " + method + context.getString(R.string.disclaimer)
        val layout = paragraph(footer, 8f, MUTED, (RIGHT - MARGIN).toInt())
        val footerTop = HEIGHT - MARGIN - layout.height
        canvas.drawAt(layout, MARGIN, footerTop)
        return if (summary.markers.isEmpty()) 0 else canvas.markers(0, y + 26, footerTop - 10)
    }

    /** Fills a page with photos from [first] on; returns the index of the next one. */
    fun drawPhotos(canvas: Canvas, first: Int): Int {
        val end = minOf(first + PHOTOS_PER_PAGE, photos.size, MAX_PHOTOS)
        canvas.drawColor(Color.WHITE)
        canvas.label(context.getString(R.string.report_photos_title), MARGIN, MARGIN + 18f, 11f, INK, bold = true)
        val width = (RIGHT - MARGIN - PHOTO_GAP) / 2
        val height = (HEIGHT - 2 * MARGIN - 34) / 3
        for (i in first until end) {
            val left = MARGIN + (i - first) % 2 * (width + PHOTO_GAP)
            val top = MARGIN + 34 + (i - first) / 2 * height
            val photo = photos[i]
            val caption = context.getString(R.string.photo_mark, i + 1)
            canvas.label(caption, left, top + 10, 10f, ACCENT, bold = true)
            val how = if (photo.automatic) " · " + context.getString(R.string.photo_automatic) else ""
            canvas.label(duration(photo.second) + how, left + 28, top + 10, 10f, MUTED)
            // The document stores pixels almost uncompressed, so no more than needed.
            val picture = loadPicture(photo.file, PHOTO_PIXELS) ?: continue
            val scale = minOf(width / picture.width, (height - 32) / picture.height)
            val box = RectF(left, top + 16, left + picture.width * scale, top + 16 + picture.height * scale)
            canvas.drawBitmap(picture, null, box, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        if (end == MAX_PHOTOS && photos.size > MAX_PHOTOS) {
            val more = context.getString(R.string.report_photos_more, photos.size - MAX_PHOTOS)
            canvas.label(more, MARGIN, HEIGHT - MARGIN + 12, 9f, MUTED)
        }
        return end
    }

    /** Writes notes from [first] on until [bottom]; returns the index of the next one. */
    private fun Canvas.markers(first: Int, top: Float, bottom: Float): Int {
        var y = top
        if (y + 16 > bottom) return first
        label(context.getString(R.string.marker_title), MARGIN, y, 11f, INK, bold = true)
        y += 16
        for (i in first until summary.markers.size) {
            val marker = summary.markers[i]
            val layout = paragraph(marker.text, 10f, INK, (RIGHT - MARGIN - 80).toInt(), maxLines = 3)
            if (y + layout.height - 10 > bottom) return i
            label("${i + 1}", MARGIN, y, 10f, ACCENT, bold = true)
            label(duration(marker.second), MARGIN + 24, y, 10f, MUTED)
            drawAt(layout, MARGIN + 80, y - layout.getLineBaseline(0))
            y += layout.height + 3
        }
        return summary.markers.size
    }

    private fun Canvas.field(label: Int, value: String, y: Float, maxLines: Int = 1): Float {
        label(context.getString(label), MARGIN, y, 10f, MUTED)
        val layout = paragraph(value, 10f, INK, (RIGHT - FIELD_X).toInt(), maxLines)
        drawAt(layout, FIELD_X, y - layout.getLineBaseline(0))
        return y + layout.height + 4
    }

    private fun Canvas.values(items: List<Pair<String, String>>, y: Float, size: Float): Float {
        val step = (RIGHT - MARGIN) / items.size
        items.forEachIndexed { i, (name, value) ->
            label(name, MARGIN + i * step, y + 10, 9f, MUTED)
            label(value, MARGIN + i * step, y + 14 + size, size, INK, bold = true)
        }
        return y + size + 28
    }

    private fun Canvas.curve(top: Float, height: Float): Float {
        val values = summary.curve
        val low = (values.min() - 5).let { (it / 10).toInt() * 10 }.coerceAtLeast(0)
        val high = maxOf(low + 30, ((values.max() + 9) / 10).toInt() * 10)
        grid(top, height, low, high)
        fun y(db: Double) = (top + height * (1 - (db.coerceIn(low.toDouble(), high.toDouble()) - low) / (high - low))).toFloat()
        val path = Path()
        values.forEachIndexed { i, db ->
            val x = PLOT_X + (RIGHT - PLOT_X) * i / (values.size - 1).coerceAtLeast(1)
            if (i == 0) path.moveTo(x, y(db)) else path.lineTo(x, y(db))
        }
        shape.color = ACCENT
        shape.style = Paint.Style.STROKE
        shape.strokeWidth = 1.2f
        drawPath(path, shape)
        shape.strokeWidth = 0.5f
        fun lines(seconds: List<Int>, color: Int, y: Float, name: (Int) -> String) {
            val xs = seconds.map { PLOT_X + (RIGHT - PLOT_X) * (it / summary.seconds.toFloat()).coerceAtMost(1f) }
            shape.color = color
            xs.forEach { drawLine(it, top, it, top + height, shape) }
            val paint = Paint().apply { textSize = 7f }
            markLabels(xs, RIGHT, 2f, name, paint::measureText).forEach { (text, x) -> label(text, x, y, 7f, color) }
        }
        lines(summary.markers.map { it.second }, MUTED, top - 2) { "${it + 1}" }
        val bottom = top + height + if (photos.isEmpty()) 12 else 20
        lines(photos.map { it.second }, ACCENT, top + height + 8) { context.getString(R.string.photo_mark, it + 1) }
        label("00:00", PLOT_X, bottom, 8f, MUTED)
        label(duration(summary.seconds), RIGHT, bottom, 8f, MUTED, align = Paint.Align.RIGHT)
        return bottom
    }

    private fun Canvas.bands(values: List<Double>, top: Float, height: Float) {
        val high = maxOf(60, ((values.max() + 9) / 10).toInt() * 10)
        grid(top, height, 0, high)
        val slot = (RIGHT - PLOT_X) / values.size
        shape.color = ACCENT
        shape.style = Paint.Style.FILL
        values.forEachIndexed { i, db ->
            val x = PLOT_X + i * slot
            val y = (top + height * (1 - db.coerceIn(0.0, high.toDouble()) / high)).toFloat()
            drawRect(x + 1, y, x + slot - 1, top + height, shape)
            if (i % 3 == 0) {
                label(SpectrumAnalyzer.LABELS[i], x + slot / 2, top + height + 12, 8f, MUTED, align = Paint.Align.CENTER)
            }
        }
    }

    private fun Canvas.grid(top: Float, height: Float, low: Int, high: Int) {
        val step = if (high - low > 60) 20 else 10
        shape.color = GRID
        shape.style = Paint.Style.STROKE
        shape.strokeWidth = 0.5f
        for (tick in low..high step step) {
            val y = top + height * (1 - (tick - low) / (high - low).toFloat())
            drawLine(PLOT_X, y, RIGHT, y, shape)
            label(tick.toString(), PLOT_X - 6, y + 3, 8f, MUTED, align = Paint.Align.RIGHT)
        }
    }

    private fun Canvas.label(
        value: String, x: Float, y: Float, size: Float, color: Int,
        bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT,
    ) {
        text.textSize = size
        text.color = color
        text.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        text.textAlign = align
        drawText(value, x, y, text)
    }

    private fun paragraph(value: String, size: Float, color: Int, width: Int, maxLines: Int = Int.MAX_VALUE): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
        }
        return StaticLayout.Builder.obtain(value, 0, value.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(maxLines)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .build()
    }

    private fun Canvas.drawAt(layout: StaticLayout, x: Float, y: Float) {
        save()
        translate(x, y)
        layout.draw(this)
        restore()
    }

    companion object {
        /** A4 in PDF points. */
        const val WIDTH = 595
        const val HEIGHT = 842
        private const val MARGIN = 48f
        private const val RIGHT = WIDTH - MARGIN
        private const val FIELD_X = 180f
        private const val PLOT_X = 72f
        private const val MAX_PHOTOS = 24
        private const val PHOTOS_PER_PAGE = 6
        private const val PHOTO_GAP = 16f
        private const val PHOTO_PIXELS = 800
        private val INK = Color.rgb(20, 29, 30)
        private val MUTED = Color.rgb(90, 105, 107)
        private val ACCENT = Color.rgb(0, 105, 94)
        private val GRID = Color.rgb(205, 215, 215)
    }
}
