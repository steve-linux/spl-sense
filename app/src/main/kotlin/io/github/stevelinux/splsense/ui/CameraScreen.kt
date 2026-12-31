package io.github.stevelinux.splsense.ui

import android.Manifest
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.stevelinux.splsense.AlertSettings
import io.github.stevelinux.splsense.LevelCamera
import io.github.stevelinux.splsense.MediaSaver
import io.github.stevelinux.splsense.MeterState
import io.github.stevelinux.splsense.OverlayOptions
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.core.Speed
import io.github.stevelinux.splsense.core.Weighting
import kotlinx.coroutines.flow.Flow

private val PERMISSIONS = buildList {
    add(Manifest.permission.CAMERA)
    // Newer versions let an app add its own photos without a permission.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
}

@Composable
fun CameraScreen(
    state: MeterState,
    weighting: Weighting,
    speed: Speed,
    onToggle: () -> Unit,
    onClose: () -> Unit,
    options: OverlayOptions,
    onOptions: (OverlayOptions) -> Unit,
    alert: AlertSettings,
    onAlert: (AlertSettings) -> Unit,
    alerts: Flow<Double>,
    savePlace: Boolean,
    onSavePlace: (Boolean) -> Unit,
    /** Keeps a picture with the session: its start, the second, whether it was automatic. */
    onPhoto: (Long, Int, Boolean, Bitmap) -> Boolean,
) {
    BackHandler(onBack = onClose)
    CameraPermission(PERMISSIONS, R.string.camera_permission_text, onClose) {
        CameraContent(
            state, weighting, speed, onToggle, onClose, options, onOptions,
            alert, onAlert, alerts, savePlace, onSavePlace, onPhoto,
        )
    }
}

/** Shows [content] once all [permissions] are granted, and asks for them until then. */
@Composable
fun CameraPermission(
    permissions: List<String>,
    @StringRes reason: Int,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    fun allowed() = permissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
    var granted by remember { mutableStateOf(allowed()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = allowed()
    }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(permissions.toTypedArray()) }
    // The permission may have been granted in the system settings meanwhile.
    LifecycleResumeEffect(Unit) {
        granted = allowed()
        onPauseOrDispose {}
    }
    if (granted) return content()

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(stringResource(R.string.camera_permission_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(reason))
        Button(onClick = {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                ),
            )
        }) { Text(stringResource(R.string.open_settings)) }
        TextButton(onClick = onClose) { Text(stringResource(R.string.camera_close)) }
    }
}

private class SavedMedia(val uri: Uri, val mime: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CameraContent(
    state: MeterState,
    weighting: Weighting,
    speed: Speed,
    onToggle: () -> Unit,
    onClose: () -> Unit,
    options: OverlayOptions,
    onOptions: (OverlayOptions) -> Unit,
    alert: AlertSettings,
    onAlert: (AlertSettings) -> Unit,
    alerts: Flow<Double>,
    savePlace: Boolean,
    onSavePlace: (Boolean) -> Unit,
    /** Keeps a picture with the session: its start, the second, whether it was automatic. */
    onPhoto: (Long, Int, Boolean, Bitmap) -> Boolean,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val camera = remember { LevelCamera(context.applicationContext) }
    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FIT_CENTER }
    }
    var ready by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }
    var saved by remember { mutableStateOf<SavedMedia?>(null) }

    var choosing by remember { mutableStateOf(false) }
    // Off again whenever the camera is closed, so it never shoots unexpectedly.
    var automatic by remember { mutableStateOf(false) }

    val text = overlayText(context, state, weighting, speed, options)
    SideEffect { camera.overlay = text }

    // Turning the phone would restart the screen and cut the video.
    val activity = LocalActivity.current
    DisposableEffect(Unit) {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
        onDispose {
            camera.close()
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    LaunchedEffect(Unit) {
        ready = camera.open(owner, previewView.surfaceProvider)
        if (!ready) message = R.string.camera_error
    }

    fun done(uri: Uri?, mime: String, kept: Boolean = false) {
        saved = uri?.let { SavedMedia(it, mime) }
        message = when {
            uri == null -> R.string.camera_save_error
            kept -> R.string.camera_kept
            else -> R.string.camera_saved
        }
    }

    val latest by rememberUpdatedState(state)
    fun shoot(auto: Boolean) {
        val session = latest.startedAtMillis
        val second = latest.snapshot?.seconds?.toInt()
        busy = true
        camera.takePhoto({ session != null && second != null && onPhoto(session, second, auto, it) }) { uri, kept ->
            busy = false
            done(uri, "image/jpeg", kept)
        }
    }

    val watching = automatic && alert.enabled && ready
    LaunchedEffect(watching) {
        if (!watching) return@LaunchedEffect
        val limiter = AutoPhotoLimiter()
        alerts.collect {
            val visible = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (visible && !busy && !recording && limiter.allows(SystemClock.elapsedRealtime())) shoot(auto = true)
        }
    }

    if (choosing) {
        ModalBottomSheet({ choosing = false }) {
            OverlayOptionsPanel(
                state, options, onOptions, savePlace, onSavePlace, automatic, { automatic = it }, alert, onAlert,
            )
        }
    }

    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView({ previewView }, Modifier.fillMaxSize())
            val colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color.Black.copy(alpha = 0.5f), contentColor = Color.White,
            )
            OutlinedButton(onClose, Modifier.align(Alignment.TopStart).padding(12.dp), colors = colors) {
                Text(stringResource(R.string.camera_close))
            }
            OutlinedButton({ choosing = true }, Modifier.align(Alignment.TopEnd).padding(12.dp), colors = colors) {
                Text(stringResource(R.string.camera_options))
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val note = message
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(note ?: R.string.camera_no_audio),
                    Modifier.weight(1f),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                )
                saved?.let { media ->
                    TextButton(onClick = { context.startActivity(MediaSaver.shareIntent(media.uri, media.mime)) }) {
                        Text(stringResource(R.string.camera_share), color = Color(0xFF7FE3D4))
                    }
                }
            }
            if (automatic && alert.enabled) {
                Text(
                    stringResource(R.string.auto_photo_on, alert.rule.thresholdDb, alert.rule.holdSeconds),
                    color = Color(0xFF7FE3D4),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (!state.running) {
                Button(onToggle, Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.start))
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { shoot(auto = false) },
                        enabled = ready && !busy && !recording,
                        modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                    ) { Text(stringResource(R.string.camera_photo)) }
                    if (!ready || camera.canRecord) {
                        Button(
                            onClick = {
                                if (recording) camera.stopRecording()
                                else {
                                    recording = true
                                    saved = null
                                    message = null
                                    camera.startRecording {
                                        recording = false
                                        done(it, "video/mp4")
                                    }
                                }
                            },
                            enabled = ready && !busy,
                            modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                        ) {
                            Text(stringResource(if (recording) R.string.camera_stop else R.string.camera_record))
                        }
                    }
                }
            }
        }
    }
}

/** Keeps a noise that hovers around the threshold from filling the memory. */
class AutoPhotoLimiter {
    private var count = 0
    private var last = 0L

    /** Whether a picture may be taken at [now], in milliseconds; if so, it counts. */
    fun allows(now: Long): Boolean {
        if (count == MAX_PHOTOS || count > 0 && now - last < MIN_GAP_MS) return false
        count++
        last = now
        return true
    }

    private companion object {
        const val MAX_PHOTOS = 50
        const val MIN_GAP_MS = 10_000
    }
}
