package io.github.stevelinux.splsense

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import io.github.stevelinux.splsense.core.RoomFrame
import io.github.stevelinux.splsense.core.RoomItem
import io.github.stevelinux.splsense.core.RoomObject
import io.github.stevelinux.splsense.core.RoomSketch
import io.github.stevelinux.splsense.core.Spot
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Where a room lies on a canvas: [scale] pixels for each metre. */
data class SketchView(val scale: Float, val x: Float, val y: Float) {
    fun px(spot: Spot) = (x + spot.x * scale).toFloat() to (y + spot.y * scale).toFloat()
    fun spot(px: Float, py: Float) = Spot(((px - x) / scale).toDouble(), ((py - y) / scale).toDouble())

    /** A position beside a wall, on the outer side; [along] runs from 0 to 1, 0.5 being the middle. */
    fun beside(sketch: RoomSketch, wall: Int, distance: Float, along: Double = 0.5): Pair<Float, Float> {
        val (a, b) = sketch.wall(wall)
        val (x, y) = px(Spot(a.x + (b.x - a.x) * along, a.y + (b.y - a.y) * along))
        val k = distance / a.to(b) * sketch.turning
        return (x + (b.y - a.y) * k).toFloat() to (y - (b.x - a.x) * k).toFloat()
    }
}

/** Middles of the labels of all walls, moved along them where two would overlap. */
fun SketchView.labels(sketch: RoomSketch, distance: Float, width: Float, height: Float): List<Pair<Float, Float>> {
    val choices = sketch.corners.indices.map { wall ->
        listOf(0.5, 0.6, 0.4, 0.7, 0.3, 0.8, 0.2, 0.9, 0.1).map { beside(sketch, wall, distance, it) }
    }
    val placed = ArrayList<Pair<Float, Float>>()
    fun free(at: Pair<Float, Float>, except: Int = -1) =
        placed.indices.all { it == except || abs(placed[it].first - at.first) >= width || abs(placed[it].second - at.second) >= height }
    for (wall in choices.indices) {
        val at = choices[wall].firstOrNull { free(it) } ?: choices[wall].firstOrNull { mine ->
            // Nowhere along this wall: perhaps the label in the way can move instead.
            val other = placed.indices.singleOrNull { !free(mine) && free(mine, except = it) } ?: return@firstOrNull false
            val moved = choices[other].firstOrNull {
                free(it, except = other) && (abs(it.first - mine.first) >= width || abs(it.second - mine.second) >= height)
            } ?: return@firstOrNull false
            placed[other] = moved
            true
        }
        placed += at ?: choices[wall].first()
    }
    return placed
}

/**
 * Draws a room, on screen and as the picture of a plan. Always on white, like
 * any other plan. [unit] is one dp, [name] the text written on some objects.
 */
class SketchPainter(private val unit: Float, private val name: (RoomItem) -> String) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    fun draw(canvas: Canvas, sketch: RoomSketch, view: SketchView, selected: Int? = null, lengths: Boolean = true) {
        grid(canvas, view)
        val room = Path().apply {
            sketch.corners.forEachIndexed { i, corner ->
                val (x, y) = view.px(corner)
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        fill.color = FLOOR
        canvas.drawPath(room, fill)
        canvas.save()
        canvas.clipPath(room)
        sketch.objects.forEach { beam(canvas, it, view) }
        canvas.restore()
        line.color = INK
        line.strokeWidth = 5 * unit
        canvas.drawPath(room, line)

        // Areas first, so that they do not hide what stands on them.
        for (i in sketch.objects.indices.sortedBy { LOW.indexOf(sketch.objects[it].item).let { k -> if (k < 0) LOW.size else k } }) {
            val thing = sketch.objects[i]
            val color = if (i == selected) CHOSEN else OBJECT
            val (x, y) = view.px(thing.at)
            val (width, depth) = size(thing, view)
            canvas.save()
            canvas.translate(x, y)
            canvas.rotate(thing.degrees.toFloat())
            glyph(canvas, thing.item, width, depth, color, if (i == selected) CHOSEN_FILL else OBJECT_FILL)
            canvas.restore()
            val label = if (thing.item == RoomItem.LABEL) thing.text else if (thing.item in NAMED) name(thing.item) else ""
            if (label.isNotEmpty()) write(canvas, label, x, y, 14f, if (i == selected) CHOSEN else INK, thing.item == RoomItem.LABEL)
        }
        if (lengths) sketch.corners.indices.forEach { i ->
            if (sketch.length(i) * view.scale > 40 * unit) {
                val (x, y) = view.beside(sketch, i, 17 * unit)
                write(canvas, length(sketch.length(i)), x, y, 12f, OBJECT, false)
            }
        }
    }

    /** Size in pixels; small objects are enlarged so that they stay recognisable. */
    fun size(thing: RoomObject, view: SketchView): Pair<Float, Float> {
        val zoom = if (thing.item.onWall) 1f else max(1f, 20 * unit / (min(thing.width, thing.depth) * view.scale).toFloat())
        return (thing.width * view.scale * zoom).toFloat() to (thing.depth * view.scale * zoom).toFloat()
    }

    private fun grid(canvas: Canvas, view: SketchView) {
        line.color = GRID
        line.strokeWidth = unit
        val step = if (view.scale < 12 * unit) 5 else 1
        val first = view.spot(0f, 0f)
        val last = view.spot(canvas.width.toFloat(), canvas.height.toFloat())
        fun each(from: Double, to: Double, draw: (Double) -> Unit) {
            var at = ceil(from / step) * step
            while (at < to) { draw(at); at += step }
        }
        each(first.x, last.x) { val x = view.px(Spot(it, 0.0)).first; canvas.drawLine(x, 0f, x, canvas.height.toFloat(), line) }
        each(first.y, last.y) { val y = view.px(Spot(0.0, it)).second; canvas.drawLine(0f, y, canvas.width.toFloat(), y, line) }
    }

    private fun beam(canvas: Canvas, thing: RoomObject, view: SketchView) {
        if (thing.item.beam == 0.0) return
        val (x, y) = view.px(thing.at)
        val reach = (thing.item.beam * view.scale).toFloat()
        val side = reach * 0.7f
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(thing.degrees.toFloat())
        fill.color = BEAM
        canvas.drawPath(
            Path().apply {
                moveTo(-6 * unit, 0f)
                lineTo(-side, reach)
                quadTo(0f, reach * 1.25f, side, reach)
                lineTo(6 * unit, 0f)
                close()
            },
            fill,
        )
        canvas.restore()
    }

    private fun write(canvas: Canvas, label: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean) {
        text.textSize = size * unit
        text.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        val base = y + text.textSize * 0.36f
        text.style = Paint.Style.STROKE
        text.strokeWidth = 3 * unit
        text.color = FLOOR
        canvas.drawText(label, x, base, text)
        text.style = Paint.Style.FILL
        text.color = color
        canvas.drawText(label, x, base, text)
    }

    /** One object around the origin, seen from above and facing down. */
    fun glyph(canvas: Canvas, item: RoomItem, width: Float, depth: Float, color: Int, inside: Int) {
        val x = width / 2
        val y = depth / 2
        fill.color = inside
        line.color = color
        line.strokeWidth = 2 * unit
        fun box(dashes: FloatArray? = null) {
            val shape = RectF(-x, -y, x, y)
            canvas.drawRoundRect(shape, 2 * unit, 2 * unit, fill)
            line.pathEffect = dashes?.let { DashPathEffect(it, 0f) }
            canvas.drawRoundRect(shape, 2 * unit, 2 * unit, line)
            line.pathEffect = null
        }
        fun shape(vararg points: Float) {
            val path = Path().apply {
                moveTo(points[0], points[1])
                for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
                close()
            }
            canvas.drawPath(path, fill)
            canvas.drawPath(path, line)
        }
        fun stroke(x1: Float, y1: Float, x2: Float, y2: Float, thickness: Float = 1f) {
            line.strokeWidth = thickness * unit
            canvas.drawLine(x1, y1, x2, y2, line)
            line.strokeWidth = 2 * unit
        }
        when (item) {
            RoomItem.SPEAKER -> {
                shape(-x * 0.67f, -y, x * 0.67f, -y, x, y, -x, y)
                stroke(-x, y, x, y, 5f)
            }
            RoomItem.LINE_ARRAY -> {
                box()
                stroke(-x / 3, -y, -x / 3, y)
                stroke(x / 3, -y, x / 3, y)
                stroke(-x, y, x, y, 5f)
            }
            RoomItem.SUBWOOFER -> {
                box()
                canvas.drawCircle(0f, 0f, min(x, y) * 0.68f, line)
                fill.color = color
                canvas.drawCircle(0f, 0f, min(x, y) * 0.24f, fill)
            }
            RoomItem.MONITOR -> {
                shape(-x, -y, x, -y, x * 0.67f, y, -x * 0.67f, y)
                stroke(-x * 0.67f, y, x * 0.67f, y, 5f)
            }
            RoomItem.MIXER -> {
                box()
                listOf(-0.6f, -0.2f, 0.2f, 0.6f).forEachIndexed { i, at ->
                    stroke(at * x, -y * 0.6f, at * x, y * 0.6f)
                    val knob = y * if (i % 2 == 0) -0.2f else 0.24f
                    stroke(at * x - 3 * unit, knob, at * x + 3 * unit, knob, 3f)
                }
            }
            RoomItem.STAGE -> {
                box()
                stroke(-x, y - 4 * unit, x, y - 4 * unit)
            }
            RoomItem.AUDIENCE -> {
                box(floatArrayOf(6 * unit, 4 * unit))
                // Only on its button: in a room the name is written instead.
                if (width < 50 * unit) {
                    fill.color = color
                    for (at in listOf(-0.5f, 0f, 0.5f)) canvas.drawCircle(at * x, 0f, 2.5f * unit, fill)
                }
            }
            RoomItem.TABLE -> {
                canvas.drawCircle(0f, 0f, min(x, y), fill)
                canvas.drawCircle(0f, 0f, min(x, y), line)
            }
            RoomItem.COLUMN -> {
                fill.color = color
                canvas.drawCircle(0f, 0f, min(x, y), fill)
            }
            RoomItem.COUNTER -> box()
            RoomItem.DOOR -> {
                line.color = inside
                stroke(-x, 0f, x, 0f, 7f)
                line.color = color
                canvas.drawLine(-x, 0f, -x, width, line)
                canvas.drawArc(RectF(-x - width, -width, -x + width, width), 0f, 90f, false, line)
            }
            RoomItem.WINDOW -> {
                fill.color = GLASS
                line.color = GLASS_EDGE
                canvas.drawRect(-x, -4 * unit, x, 4 * unit, fill)
                canvas.drawRect(-x, -4 * unit, x, 4 * unit, line)
            }
            RoomItem.CURTAIN -> {
                val waves = max(2, (width / (12 * unit)).roundToInt())
                val step = width / waves / 2
                line.strokeWidth = 3 * unit
                canvas.drawPath(
                    Path().apply {
                        moveTo(-x, 2 * unit)
                        repeat(waves * 2) { rQuadTo(step / 2, (if (it % 2 == 0) -9 else 9) * unit, step, 0f) }
                    },
                    line,
                )
            }
            RoomItem.BALCONY -> {
                box(floatArrayOf(2 * unit, 4 * unit))
                stroke(-x, y, x, y, 3f)
            }
            RoomItem.LABEL -> Unit
        }
    }

    companion object {
        private val INK = Color.rgb(20, 29, 30)
        private val FLOOR = Color.rgb(242, 247, 246)
        private val GRID = Color.rgb(227, 235, 235)
        private val OBJECT = Color.rgb(76, 95, 97)
        private val OBJECT_FILL = Color.rgb(223, 232, 232)
        private val BEAM = Color.argb(70, 255, 200, 87)
        private val GLASS = Color.rgb(191, 227, 242)
        private val GLASS_EDGE = Color.rgb(43, 122, 153)
        val CHOSEN = Color.rgb(0, 121, 107)
        private val CHOSEN_FILL = Color.rgb(205, 238, 232)
        private val LOW = listOf(RoomItem.STAGE, RoomItem.BALCONY, RoomItem.AUDIENCE)
        private val NAMED = LOW + RoomItem.COUNTER
        private const val LONGEST = 1600

        fun length(metres: Double): String = String.format(Locale.getDefault(), "%.1f", metres)

        /** The picture of a sketched plan, with [frame] filling it. */
        fun picture(sketch: RoomSketch, frame: RoomFrame, name: (RoomItem) -> String): Bitmap {
            val scale = (LONGEST / max(frame.width, frame.height)).toFloat()
            val picture = Bitmap.createBitmap(
                (frame.width * scale).roundToInt().coerceAtLeast(1), (frame.height * scale).roundToInt().coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
            )
            val canvas = Canvas(picture)
            canvas.drawColor(Color.WHITE)
            SketchPainter(LONGEST / 420f, name)
                .draw(canvas, sketch, SketchView(scale, (-frame.x * scale).toFloat(), (-frame.y * scale).toFloat()))
            return picture
        }
    }
}
