package io.github.stevelinux.splsense

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface

/** Texts burnt into photos and videos. */
data class OverlayText(val level: String, val unit: String, val details: List<String>)

/** Draws an [OverlayText] in the bottom left corner. Not thread safe. */
class LevelOverlay {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Draws upright on a picture of [width] x [height] pixels. */
    fun draw(canvas: Canvas, width: Int, height: Int, overlay: OverlayText) {
        val unit = minOf(width, height) / 100f
        val margin = 4 * unit
        val padding = 3 * unit
        val levelSize = 15 * unit
        val unitSize = 6 * unit
        val detailSize = 3.6f * unit
        val lineHeight = detailSize * 1.35f

        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = levelSize
        val levelWidth = paint.measureText(overlay.level)
        paint.textSize = unitSize
        val firstLine = levelWidth + 2 * unit + paint.measureText(overlay.unit)
        paint.typeface = Typeface.DEFAULT
        paint.textSize = detailSize
        val textWidth = maxOf(firstLine, overlay.details.maxOfOrNull(paint::measureText) ?: 0f)

        val boxHeight = 2 * padding + levelSize * 0.8f + overlay.details.size * lineHeight + unit
        val box = RectF(margin, height - margin - boxHeight, margin + textWidth + 2 * padding, height - margin)
        paint.color = Color.argb(170, 0, 0, 0)
        canvas.drawRoundRect(box, 2 * unit, 2 * unit, paint)

        paint.color = Color.WHITE
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = levelSize
        var y = box.top + padding + levelSize * 0.75f
        canvas.drawText(overlay.level, box.left + padding, y, paint)
        paint.textSize = unitSize
        canvas.drawText(overlay.unit, box.left + padding + levelWidth + 2 * unit, y, paint)

        paint.typeface = Typeface.DEFAULT
        paint.textSize = detailSize
        y += unit
        for (line in overlay.details) {
            y += lineHeight
            canvas.drawText(line, box.left + padding, y, paint)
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
