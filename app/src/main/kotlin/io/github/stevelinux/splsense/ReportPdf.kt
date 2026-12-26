package io.github.stevelinux.splsense

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import io.github.stevelinux.splsense.core.SessionSummary
import io.github.stevelinux.splsense.core.SpectrumAnalyzer
import io.github.stevelinux.splsense.core.dailyExposure
import io.github.stevelinux.splsense.ui.db
import io.github.stevelinux.splsense.ui.duration
import java.io.File
import java.text.DateFormat
import java.util.Date

/** One-page A4 report of a saved session. */
class ReportPdf(private val context: Context, private val summary: SessionSummary, private val note: String) {
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val shape = Paint(Paint.ANTI_ALIAS_FLAG)

    fun write(file: File) {
        val document = PdfDocument()
        try {
            val page = document.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, 1).create())
            draw(page.canvas)
            document.finishPage(page)
            file.outputStream().use(document::writeTo)
        } finally {
            document.close()
        }
    }

    fun draw(canvas: Canvas) {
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
                R.string.freq_title, info.frequencyCorrection.replace("octaves", context.getString(R.string.report_bands_correction)), y,
            )
        }
        summary.alert?.let {
            y = canvas.field(
                R.string.alert_title,
                context.getString(R.string.report_alert, it.rule.thresholdDb, it.events, duration(it.secondsAbove)),
                y,
            )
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

        y += 14
        canvas.label(context.getString(R.string.report_curve), MARGIN, y, 11f, INK, bold = true)
        y = canvas.curve(y + 12, 150f)

        summary.bands?.let { bands ->
            y += 30
            canvas.label(context.getString(R.string.report_bands), MARGIN, y, 11f, INK, bold = true)
            canvas.bands(bands, y + 12, 130f)
        }

        val footer = context.getString(R.string.report_method) + " " + context.getString(R.string.disclaimer)
        val layout = paragraph(footer, 8f, MUTED, (RIGHT - MARGIN).toInt())
        canvas.drawAt(layout, MARGIN, HEIGHT - MARGIN - layout.height)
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
        val bottom = top + height + 12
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
        private val INK = Color.rgb(20, 29, 30)
        private val MUTED = Color.rgb(90, 105, 107)
        private val ACCENT = Color.rgb(0, 105, 94)
        private val GRID = Color.rgb(205, 215, 215)
    }
}
