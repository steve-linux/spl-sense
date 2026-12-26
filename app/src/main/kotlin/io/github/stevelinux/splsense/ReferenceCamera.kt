package io.github.stevelinux.splsense

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.util.Rational
import android.util.Size
import android.view.Surface
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import io.github.stevelinux.splsense.core.DigitTemplate
import io.github.stevelinux.splsense.core.DisplayReader
import io.github.stevelinux.splsense.core.DisplayReading
import io.github.stevelinux.splsense.core.Glyph
import io.github.stevelinux.splsense.core.GrayImage
import io.github.stevelinux.splsense.core.SevenSegment
import java.util.concurrent.Executors
import kotlin.coroutines.cancellation.CancellationException

/** Digit shapes of the graphic displays found on recent instruments. */
object FontTemplates {
    private const val SIZE = 96

    fun create(): List<DigitTemplate> = listOf(
        Typeface.create("sans-serif", Typeface.NORMAL),
        Typeface.create("sans-serif", Typeface.BOLD),
        Typeface.create("sans-serif-condensed", Typeface.BOLD),
        Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL),
    ).flatMap { typeface -> (0..9).map { DigitTemplate(it, draw(it, typeface)) } }

    private fun draw(digit: Int, typeface: Typeface): Glyph {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = SIZE.toFloat()
            color = Color.WHITE
            this.typeface = typeface
        }
        val text = digit.toString()
        val bounds = Rect()
        paint.getTextBounds(text, 0, 1, bounds)
        val bitmap = Bitmap.createBitmap(bounds.width(), bounds.height(), Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawText(text, -bounds.left.toFloat(), -bounds.top.toFloat(), paint)
        return Glyph.of(0, 0, bitmap.width - 1, bitmap.height - 1) { x, y -> Color.alpha(bitmap.getPixel(x, y)) > 127 }
    }
}

/** Reads the display of a reference meter through the back camera. No picture is kept. */
class ReferenceCamera(private val context: Context) {
    private val analysisThread = Executors.newSingleThreadExecutor()
    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var closed = false

    /**
     * Returns false if there is no usable camera. [onReading] runs on the main thread
     * for every picture, with the time in seconds and null if nothing could be read.
     */
    suspend fun open(
        owner: LifecycleOwner,
        surface: Preview.SurfaceProvider,
        onReading: (Double, DisplayReading?) -> Unit,
    ): Boolean {
        val provider = try {
            ProcessCameraProvider.awaitInstance(context)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // CameraX reports every initialisation problem of the device this way.
            return false
        }
        if (closed) return false
        this.provider = provider

        val standard = AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
        val preview = Preview.Builder()
            .setTargetRotation(Surface.ROTATION_0)
            .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(standard).build())
            .build()
        preview.surfaceProvider = surface
        val analysis = ImageAnalysis.Builder()
            .setTargetRotation(Surface.ROTATION_0)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(standard)
                    .setResolutionStrategy(
                        ResolutionStrategy(ANALYSIS_SIZE, ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                    )
                    .build(),
            )
            .build()
        val main = ContextCompat.getMainExecutor(context)
        val reader = lazy { DisplayReader(SevenSegment.templates() + FontTemplates.create()) }
        analysis.setAnalyzer(analysisThread) { image ->
            val time = SystemClock.elapsedRealtime() / 1000.0
            val reading = image.use { reader.value.read(target(it)) }
            main.execute { if (!closed) onReading(time, reading) }
        }
        // The same viewport for both, so that the frame on screen is the area being read.
        val group = UseCaseGroup.Builder().addUseCase(preview).addUseCase(analysis)
            .setViewPort(ViewPort.Builder(Rational(3, 4), Surface.ROTATION_0).build())
            .build()
        return try {
            provider.unbindAll()
            camera = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, group)
            true
        } catch (_: IllegalArgumentException) {
            false
        } catch (_: IllegalStateException) {
            false
        }
    }

    /** Enlarges the display, so that the phone can stay further away. */
    fun zoom(ratio: Float) {
        val camera = camera ?: return
        val highest = camera.cameraInfo.zoomState.value?.maxZoomRatio ?: 1f
        camera.cameraControl.setZoomRatio(ratio.coerceAtMost(highest))
    }

    fun close() {
        closed = true
        provider?.unbindAll()
        analysisThread.shutdown()
    }

    private fun target(image: ImageProxy): GrayImage {
        val plane = image.planes[0]
        val bytes = plane.buffer
        return cutUpright(image.cropRect, image.imageInfo.rotationDegrees, TARGET) { x, y ->
            bytes.get(y * plane.rowStride + x * plane.pixelStride).toInt() and 0xFF
        }
    }

    companion object {
        /** Area to read, as fractions of the upright 3:4 picture. */
        val TARGET = RectF(0.08f, 0.38f, 0.92f, 0.62f)
        private val ANALYSIS_SIZE = Size(1280, 960)

        /** Cuts [target] out of a buffer that is shown after a clockwise turn of [rotation] degrees. */
        fun cutUpright(crop: Rect, rotation: Int, target: RectF, pixel: (Int, Int) -> Int): GrayImage {
            val sideways = rotation % 180 != 0
            val fullWidth = if (sideways) crop.height() else crop.width()
            val fullHeight = if (sideways) crop.width() else crop.height()
            val left = (target.left * fullWidth).toInt()
            val top = (target.top * fullHeight).toInt()
            val width = (target.width() * fullWidth).toInt()
            val height = (target.height() * fullHeight).toInt()
            return GrayImage(width, height, IntArray(width * height) { i ->
                val u = left + i % width
                val v = top + i / width
                when (rotation) {
                    90 -> pixel(crop.left + v, crop.bottom - 1 - u)
                    180 -> pixel(crop.right - 1 - u, crop.bottom - 1 - v)
                    270 -> pixel(crop.right - 1 - v, crop.top + u)
                    else -> pixel(crop.left + u, crop.top + v)
                }
            })
        }
    }
}
