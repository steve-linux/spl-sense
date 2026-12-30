package io.github.stevelinux.splsense

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.PorterDuff
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import android.util.Size
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraEffect
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.effects.OverlayEffect
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.IOException
import java.util.concurrent.Executors
import kotlin.coroutines.cancellation.CancellationException

/**
 * Back camera with the sound level burnt into preview, photos and videos.
 * Videos have no audio track: a second recording could disturb the measurement.
 */
class LevelCamera(private val context: Context) {
    /** Texts to draw, read from the camera threads. */
    @Volatile
    var overlay = OverlayText("–", "", emptyList())

    private val main = ContextCompat.getMainExecutor(context)
    private val photoThread = Executors.newSingleThreadExecutor()
    private val effectThread = HandlerThread("overlay").apply { start() }
    private var provider: ProcessCameraProvider? = null
    private var effect: OverlayEffect? = null
    private var photo: ImageCapture? = null
    private var video: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private var closed = false

    val canRecord get() = video != null

    /** Returns false if there is no usable camera. */
    suspend fun open(owner: LifecycleOwner, surface: Preview.SurfaceProvider): Boolean {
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
        // Low-end cameras may not support photos and videos together.
        return bind(provider, owner, surface, withVideo = true) || bind(provider, owner, surface, withVideo = false)
    }

    private fun bind(
        provider: ProcessCameraProvider,
        owner: LifecycleOwner,
        surface: Preview.SurfaceProvider,
        withVideo: Boolean,
    ): Boolean {
        val wide = AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
        val preview = Preview.Builder()
            .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(wide).build())
            .build()
        preview.surfaceProvider = surface
        val image = ImageCapture.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(wide)
                    .setResolutionStrategy(
                        ResolutionStrategy(PHOTO_SIZE, ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER),
                    )
                    .build(),
            )
            .build()
        val recorder = Recorder.Builder()
            .setQualitySelector(
                QualitySelector.from(Quality.HD, FallbackStrategy.lowerQualityOrHigherThan(Quality.HD)),
            )
            .setAspectRatio(AspectRatio.RATIO_16_9)
            .build()
        val movie = VideoCapture.withOutput(recorder)

        val targets = CameraEffect.PREVIEW or if (withVideo) CameraEffect.VIDEO_CAPTURE else 0
        val overlayEffect = OverlayEffect(targets, 0, Handler(effectThread.looper)) {}
        val painter = LevelOverlay()
        overlayEffect.setOnDrawListener { frame ->
            val canvas = frame.overlayCanvas
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            painter.drawOnBuffer(canvas, frame.cropRect, frame.rotationDegrees, overlay)
            true
        }
        val group = UseCaseGroup.Builder().addUseCase(preview).addUseCase(image).addEffect(overlayEffect)
        if (withVideo) group.addUseCase(movie)
        return try {
            provider.unbindAll()
            provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, group.build())
            effect = overlayEffect
            photo = image
            video = movie.takeIf { withVideo }
            true
        } catch (_: IllegalArgumentException) {
            overlayEffect.close()
            false
        } catch (_: IllegalStateException) {
            overlayEffect.close()
            false
        }
    }

    /**
     * [keep] gets the finished picture on a background thread and tells whether
     * it was kept; [onResult] runs on the main thread, with null on failure.
     */
    fun takePhoto(keep: (Bitmap) -> Boolean, onResult: (Uri?, Boolean) -> Unit) {
        val capture = photo ?: return onResult(null, false)
        val shown = overlay
        capture.takePicture(
            photoThread,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val picture = image.use(::upright).also { stamp(it, shown) }
                    val uri = try {
                        MediaSaver.savePhoto(context, picture)
                    } catch (_: IOException) {
                        null
                    }
                    val kept = uri != null && keep(picture)
                    main.execute { onResult(uri, kept) }
                }

                override fun onError(exception: ImageCaptureException) = main.execute { onResult(null, false) }
            },
        )
    }

    private fun stamp(photo: Bitmap, text: OverlayText) =
        LevelOverlay().draw(Canvas(photo), photo.width, photo.height, text)

    private fun upright(image: ImageProxy): Bitmap {
        val source = image.toBitmap()
        val crop = image.cropRect
        val turned = Bitmap.createBitmap(
            source, crop.left, crop.top, crop.width(), crop.height(),
            Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }, true,
        )
        return if (turned.isMutable) turned else turned.copy(Bitmap.Config.ARGB_8888, true)
    }

    /** [onResult] runs on the main thread when the file is complete, with null on failure. */
    fun startRecording(onResult: (Uri?) -> Unit) {
        val capture = video ?: return onResult(null)
        val output = MediaStoreOutputOptions
            .Builder(context.contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            .setContentValues(MediaSaver.videoValues())
            .build()
        recording = capture.output.prepareRecording(context, output).start(main) { event ->
            if (event is VideoRecordEvent.Finalize) {
                recording = null
                // Leaving the app ends the video early, but the file is good.
                val usable = !event.hasError() || event.error == VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE
                onResult(event.outputResults.outputUri.takeIf { usable && it != Uri.EMPTY })
            }
        }
    }

    fun stopRecording() {
        recording?.stop()
    }

    fun close() {
        closed = true
        recording?.stop()
        provider?.unbindAll()
        effect?.close()
        effectThread.quitSafely()
        photoThread.shutdown()
    }

    private companion object {
        val PHOTO_SIZE = Size(3840, 2160)
    }
}
