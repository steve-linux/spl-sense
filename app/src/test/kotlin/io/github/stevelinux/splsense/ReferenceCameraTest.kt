package io.github.stevelinux.splsense

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.stevelinux.splsense.core.DisplayReader
import io.github.stevelinux.splsense.core.DisplayReading
import io.github.stevelinux.splsense.core.SevenSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale
import java.util.Random
import kotlin.math.abs
import kotlin.math.roundToInt

/** From a camera buffer to the value, for displays with printed-looking digits. */
@RunWith(AndroidJUnit4::class)
class ReferenceCameraTest {
    private val reader = DisplayReader(SevenSegment.templates() + FontTemplates.create())

    @Test
    fun `graphic displays are read in every sensor rotation`() {
        val random = Random(11)
        val faces = listOf(
            Typeface.create("sans-serif-medium", Typeface.NORMAL), Typeface.create("sans-serif-condensed", Typeface.NORMAL),
            Typeface.create(Typeface.MONOSPACE, Typeface.BOLD), Typeface.create(Typeface.SERIF, Typeface.BOLD),
        )
        val wrong = ArrayList<String>()
        var right = 0
        val total = 96
        repeat(total) { i ->
            val value = (300 + random.nextInt(1000)) / 10.0
            val text = String.format(Locale.ROOT, "%.1f", value)
            val picture = display(text, faces[i % 4], light = i % 3 == 0, tilt = random.nextFloat() * 6 - 3, random)
            val read = read(picture, rotation = i % 4 * 90, noise = 8.0, random)
            if (read != null && abs(read.value - value) < 0.01) right++
            else if (read != null) wrong += "$text as ${read.value} (${faces[i % 4]})"
        }
        println("right $right of $total, wrong $wrong")
        assertTrue("wrong: $wrong", wrong.size <= 1)
        assertTrue("right: $right", right >= total * 0.8)
    }

    /** Upright 3:4 picture with a display in the middle, captions and a unit. */
    private fun display(text: String, face: Typeface, light: Boolean, tilt: Float, random: Random): Bitmap {
        val bitmap = Bitmap.createBitmap(480, 640, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(70, 70, 75))
        canvas.rotate(tilt, 240f, 320f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val back = if (light) Color.rgb(20, 25, 40) else Color.rgb(170, 180, 160)
        val ink = if (light) Color.rgb(230, 230, 230) else Color.rgb(40, 45, 40)
        paint.color = back
        canvas.drawRect(20f, 200f, 460f, 440f, paint)
        paint.color = ink
        paint.typeface = face
        paint.textSize = 95f + random.nextInt(15)
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(text, 215f, 355f, paint)
        paint.typeface = Typeface.DEFAULT
        paint.textSize = 20f
        canvas.drawText("dBA", 410f, 355f, paint)
        canvas.drawText("LAF", 60f, 230f, paint)
        assertEquals(480, bitmap.width)
        return bitmap
    }

    private fun read(upright: Bitmap, rotation: Int, noise: Double, random: Random): DisplayReading? {
        // The sensor sees the scene turned the other way, inside a larger buffer.
        val turned = Bitmap.createBitmap(
            upright, 0, 0, upright.width, upright.height, Matrix().apply { postRotate(-rotation.toFloat()) }, false,
        )
        val crop = Rect(16, 8, 16 + turned.width, 8 + turned.height)
        val cut = ReferenceCamera.cutUpright(crop, rotation, ReferenceCamera.TARGET) { x, y ->
            (Color.green(turned.getPixel(x - 16, y - 8)) + random.nextGaussian() * noise).roundToInt().coerceIn(0, 255)
        }
        return reader.read(cut)
    }
}
