package io.github.stevelinux.splsense

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class LevelOverlayTest {
    private val text = OverlayText("72,4", "dBA", listOf("Leq 70,1  Max 81,3", "SPL Sense  26/12/26, 08:15:00"),
        warning = true, charts = listOf(OverlayChart("Prova", List(300) { 50.0 + it / 10 }, 600, limit = 70.0)),
    )

    /** A camera buffer turned the way CameraX shows it must equal the picture drawn upright. */
    @Test
    fun `overlay is upright for every sensor rotation`() {
        for (rotation in listOf(0, 90, 180, 270)) {
            val sideways = rotation % 180 != 0
            val width = if (sideways) 360 else 640
            val height = if (sideways) 640 else 360
            val expected = background(width, height)
            LevelOverlay().draw(Canvas(expected), width, height, text)

            val crop = Rect(20, 10, 660, 370)
            val buffer = background(680, 380)
            LevelOverlay().drawOnBuffer(Canvas(buffer), crop, rotation, text)
            val shown = Bitmap.createBitmap(
                buffer, crop.left, crop.top, crop.width(), crop.height(),
                Matrix().apply { postRotate(rotation.toFloat()) }, false,
            )
            assertEquals(width, shown.width)
            assertEquals(height, shown.height)
            var different = 0
            for (y in 0 until height) for (x in 0 until width) {
                val gap = abs(Color.red(shown.getPixel(x, y)) - Color.red(expected.getPixel(x, y)))
                if (gap > 100) different++
            }
            // Only the smoothing of glyph edges may differ.
            assertTrue("$rotation: $different pixels differ", different < width * height / 200)
            if (rotation == 90) {
                val file = File("build/screenshots/overlay.png").apply { parentFile!!.mkdirs() }
                file.outputStream().use { shown.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    private fun background(width: Int, height: Int) =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(90, 130, 160)) }
}
