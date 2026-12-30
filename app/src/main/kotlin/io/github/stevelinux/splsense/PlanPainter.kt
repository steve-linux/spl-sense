package io.github.stevelinux.splsense

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import io.github.stevelinux.splsense.core.Coverage
import io.github.stevelinux.splsense.core.LevelStep
import io.github.stevelinux.splsense.ui.db
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Draws measured points, on screen and in the exported picture alike. */
class PlanPainter(private val points: List<PlanPoint>, private val evenness: Boolean) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = INK
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = INK
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val median = if (points.isEmpty()) 0.0 else Coverage.median(points.map { it.laeq })

    /** [place] turns a position on the plan into canvas coordinates. */
    fun draw(canvas: Canvas, radius: Float, place: (x: Float, y: Float) -> Pair<Float, Float>) {
        edge.strokeWidth = radius / 10
        text.textSize = radius * 0.9f
        for (point in points) {
            val (x, y) = place(point.x, point.y)
            // Coloured by the figure shown, so the two never disagree.
            val shown = (if (evenness) point.laeq - median else point.laeq).roundToInt()
            val step = if (evenness) Coverage.step(shown.toDouble(), 0.0) else LevelStep.of(shown.toDouble())
            fill.color = COLORS.getValue(step)
            canvas.drawCircle(x, y, radius, fill)
            canvas.drawCircle(x, y, radius, edge)
            val label = if (evenness && shown > 0) "+$shown" else shown.toString()
            canvas.drawText(label, x, y + text.textSize * 0.36f, text)
        }
    }

    /** The plan with its points, a summary line and the key to the colours. */
    fun export(context: Context, plan: Plan, picture: Bitmap): Bitmap {
        // Small pictures are enlarged so that the text stays sharp.
        val scale = (1600f / picture.width).coerceAtLeast(1f)
        val width = (picture.width * scale).roundToInt()
        val height = (picture.height * scale).roundToInt()
        val unit = width / 60f
        val footer = (unit * 7).roundToInt()
        val out = Bitmap.createBitmap(width, height + footer, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(picture, null, android.graphics.Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
        draw(canvas, unit * 1.3f) { x, y -> x * width to y * height }

        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK
            textSize = unit * 1.3f
        }
        val date = DateFormat.getDateInstance(DateFormat.LONG).format(Date(points.maxOfOrNull { it.atMillis } ?: System.currentTimeMillis()))
        canvas.drawText("${plan.name} · $date · SPL Sense", unit * 1.5f, height + unit * 2.2f, line)
        if (points.isNotEmpty()) canvas.drawText(summary(context, points), unit * 1.5f, height + unit * 4.1f, line)
        var x = unit * 1.5f
        for ((step, label) in legend(context, evenness)) {
            fill.color = COLORS.getValue(step)
            canvas.drawCircle(x + unit * 0.6f, height + unit * 5.55f, unit * 0.6f, fill)
            canvas.drawText(label, x + unit * 1.7f, height + unit * 6f, line)
            x += unit * 3.2f + line.measureText(label)
        }
        return out
    }

    companion object {
        /** Light enough for dark text, on any plan. */
        val COLORS = mapOf(
            LevelStep.LOW to Color.rgb(127, 227, 212),
            LevelStep.MEDIUM to Color.rgb(255, 200, 87),
            LevelStep.HIGH to Color.rgb(255, 138, 122),
        )
        private val INK = Color.rgb(20, 29, 30)

        fun summary(context: Context, points: List<PlanPoint>): String {
            val levels = points.map { it.laeq }
            return String.format(
                Locale.getDefault(), context.getString(R.string.plan_summary),
                points.size, levels.min().db(), levels.max().db(), Coverage.median(levels).db(),
            )
        }

        fun legend(context: Context, evenness: Boolean): List<Pair<LevelStep, String>> {
            val labels = if (evenness) listOf(R.string.plan_even_low, R.string.plan_even_medium, R.string.plan_even_high)
            else listOf(R.string.plan_level_low, R.string.plan_level_medium, R.string.plan_level_high)
            return LevelStep.entries.zip(labels.map(context::getString))
        }
    }
}
