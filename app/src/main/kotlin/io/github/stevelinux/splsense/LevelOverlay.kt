package io.github.stevelinux.splsense

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface

/** What the user can add next to the level. */
enum class OverlayItem { STATS, PEAK, DURATION, DATE, ALERT, TREND, BANDS }

data class OverlayOptions(
    val items: Set<OverlayItem> = setOf(OverlayItem.STATS, OverlayItem.DATE, OverlayItem.ALERT),
    val note: String = "",
    /** Only has an effect while the position is saved with the measurement. */
    val place: Boolean = false,
)

/** A small chart; bars have one label under every third one. */
class OverlayChart(
    val title: String,
    val values: List<Double>,
    /** Points that fill the whole width; fewer are drawn on the right. */
    val capacity: Int,
    val barLabels: List<String>? = null,
    /** Drawn as a dashed line. */
    val limit: Double? = null,
)

/** Everything burnt into photos and videos. */
data class OverlayText(
    val level: String,
    val unit: String,
    val details: List<String>,
    /** The level is at or above the threshold of the alert. */
    val warning: Boolean = false,
    val charts: List<OverlayChart> = emptyList(),
)

/** Draws an [OverlayText] at the bottom, starting from the left corner. Not thread safe. */
class LevelOverlay {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    /** Draws upright on a picture of [width] x [height] pixels. */
    fun draw(canvas: Canvas, width: Int, height: Int, overlay: OverlayText) {
        val unit = minOf(width, height) / 100f
        val margin = 4 * unit
        val padding = 3 * unit
        val levelSize = 15 * unit
        val unitSize = 6 * unit
        val detailSize = 3.6f * unit
        val lineHeight = detailSize * 1.35f
        // On a wide picture the charts go in the right corner, otherwise above the text.
        val beside = width > height * 1.4f
        val chartWidth = CHART_WIDTH * unit
        val chartHeight = overlay.charts.size * CHART_HEIGHT * unit
        val maxText = width - 2 * margin - 2 * padding - if (beside && overlay.charts.isNotEmpty()) chartWidth + 3 * padding else 0f

        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = levelSize
        val levelWidth = paint.measureText(overlay.level)
        paint.textSize = unitSize
        val firstLine = levelWidth + 2 * unit + paint.measureText(overlay.unit)
        paint.typeface = Typeface.DEFAULT
        paint.textSize = detailSize
        val lines = overlay.details.flatMap { wrap(it, maxText) }
        val textWidth = maxOf(firstLine, lines.maxOfOrNull(paint::measureText) ?: 0f)

        val stacked = overlay.charts.isNotEmpty() && !beside
        val textHeight = levelSize * 0.8f + lines.size * lineHeight + unit
        val boxHeight = 2 * padding + textHeight + if (stacked) chartHeight + unit else 0f
        val boxWidth = 2 * padding + if (stacked) maxOf(textWidth, chartWidth) else textWidth
        val box = RectF(margin, height - margin - boxHeight, margin + boxWidth, height - margin)
        canvas.box(box, unit)
        val x = box.left + padding
        var y = box.top + padding
        if (stacked) {
            canvas.charts(overlay.charts, x, y, boxWidth - 2 * padding, unit)
            y += chartHeight + unit
        }

        paint.color = if (overlay.warning) WARNING else Color.WHITE
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = levelSize
        y += levelSize * 0.75f
        canvas.drawText(overlay.level, x, y, paint)
        paint.textSize = unitSize
        canvas.drawText(overlay.unit, x + levelWidth + 2 * unit, y, paint)

        paint.color = Color.WHITE
        paint.typeface = Typeface.DEFAULT
        paint.textSize = detailSize
        y += unit
        for (line in lines) {
            y += lineHeight
            canvas.drawText(line, x, y, paint)
        }

        if (beside && overlay.charts.isNotEmpty()) {
            val right = width - margin
            val side = RectF(right - chartWidth - 2 * padding, height - margin - chartHeight - 2 * padding, right, height - margin)
            canvas.box(side, unit)
            canvas.charts(overlay.charts, side.left + padding, side.top + padding, chartWidth, unit)
        }
    }

    private fun Canvas.box(box: RectF, unit: Float) {
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(170, 0, 0, 0)
        drawRoundRect(box, 2 * unit, 2 * unit, paint)
    }

    /** At most two lines, broken at a space where possible. */
    private fun wrap(text: String, width: Float): List<String> {
        val fits = paint.breakText(text, true, width, null)
        if (fits >= text.length) return listOf(text)
        val space = text.lastIndexOf(' ', fits)
        val end = if (space > 0) space else fits.coerceAtLeast(1)
        val rest = text.substring(end).trim()
        val second = paint.breakText(rest, true, width, null)
        return listOf(text.substring(0, end), if (second >= rest.length) rest else rest.take(second - 1).trim() + "…")
    }

    private fun Canvas.charts(charts: List<OverlayChart>, left: Float, top: Float, width: Float, unit: Float) =
        charts.forEachIndexed { i, chart -> chart(chart, left, top + i * CHART_HEIGHT * unit, width, unit) }

    private fun Canvas.chart(chart: OverlayChart, left: Float, top: Float, width: Float, unit: Float) {
        val labelSize = 2.6f * unit
        paint.typeface = Typeface.DEFAULT
        paint.textSize = labelSize
        paint.color = Color.WHITE
        drawText(chart.title, left, top + labelSize, paint)

        val plotTop = top + labelSize * 1.7f
        val plotLeft = left + 6 * unit
        val right = left + width
        val bottom = top + CHART_HEIGHT * unit - if (chart.barLabels != null) 5 * unit else 2.5f * unit
        fun y(db: Double) = (bottom - (bottom - plotTop) * (db.coerceIn(LOW, HIGH) - LOW) / (HIGH - LOW)).toFloat()
        for (tick in 40..100 step 30) {
            paint.color = Color.argb(90, 255, 255, 255)
            paint.strokeWidth = 0.2f * unit
            drawLine(plotLeft, y(tick.toDouble()), right, y(tick.toDouble()), paint)
            paint.color = Color.WHITE
            drawText("$tick", left, y(tick.toDouble()) + labelSize * 0.35f, paint)
        }

        paint.color = ACCENT
        if (chart.barLabels != null) {
            val slot = (right - plotLeft) / chart.values.size
            chart.values.forEachIndexed { i, db ->
                paint.color = ACCENT
                drawRect(plotLeft + (i + 0.1f) * slot, y(db), plotLeft + (i + 0.9f) * slot, bottom, paint)
                if (i % 6 == 3) {
                    paint.color = Color.WHITE
                    paint.textAlign = Paint.Align.CENTER
                    drawText(chart.barLabels[i], plotLeft + (i + 0.5f) * slot, bottom + labelSize * 1.2f, paint)
                    paint.textAlign = Paint.Align.LEFT
                }
            }
        } else if (chart.values.size > 1) {
            val step = (right - plotLeft) / (chart.capacity - 1)
            val start = right - step * (chart.values.size - 1)
            path.rewind()
            chart.values.forEachIndexed { i, db ->
                if (i == 0) path.moveTo(start, y(db)) else path.lineTo(start + i * step, y(db))
            }
            paint.style = Paint.Style.STROKE
            paint.strokeJoin = Paint.Join.ROUND
            paint.strokeWidth = 0.5f * unit
            drawPath(path, paint)
            paint.style = Paint.Style.FILL
        }
        chart.limit?.let { limit ->
            paint.color = WARNING
            paint.strokeWidth = 0.35f * unit
            var x = plotLeft
            while (x < right) {
                drawLine(x, y(limit), minOf(x + 1.5f * unit, right), y(limit), paint)
                x += 2.5f * unit
            }
        }
    }

    /** Draws on a camera buffer that is shown after a clockwise turn of [rotationDegrees]. */
    fun drawOnBuffer(canvas: Canvas, crop: Rect, rotationDegrees: Int, overlay: OverlayText) {
        val sideways = rotationDegrees % 180 != 0
        canvas.save()
        canvas.concat(uprightToBuffer(crop, rotationDegrees))
        draw(
            canvas,
            if (sideways) crop.height() else crop.width(),
            if (sideways) crop.width() else crop.height(),
            overlay,
        )
        canvas.restore()
    }

    companion object {
        /** In hundredths of the shorter side of the picture. */
        private const val CHART_WIDTH = 60
        private const val CHART_HEIGHT = 21
        private const val LOW = 20.0
        private const val HIGH = 120.0
        private val WARNING = Color.rgb(255, 120, 105)
        private val ACCENT = Color.rgb(127, 227, 212)

        fun uprightToBuffer(crop: Rect, rotationDegrees: Int) = Matrix().apply {
            postRotate(-rotationDegrees.toFloat())
            when (rotationDegrees) {
                90 -> postTranslate(0f, crop.height().toFloat())
                180 -> postTranslate(crop.width().toFloat(), crop.height().toFloat())
                270 -> postTranslate(crop.width().toFloat(), 0f)
            }
            postTranslate(crop.left.toFloat(), crop.top.toFloat())
        }
    }
}
