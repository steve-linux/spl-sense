package io.github.stevelinux.splsense.ui

import android.Manifest
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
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
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.stevelinux.splsense.LevelCamera
import io.github.stevelinux.splsense.MediaSaver
import io.github.stevelinux.splsense.MeterState
import io.github.stevelinux.splsense.OverlayText
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.core.Speed
import io.github.stevelinux.splsense.core.Weighting
import java.text.DateFormat
import java.util.Date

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
) {
    BackHandler(onBack = onClose)
    CameraPermission(PERMISSIONS, R.string.camera_permission_text, onClose) {
        CameraContent(state, weighting, speed, onToggle, onClose)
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

@Composable
private fun CameraContent(
    state: MeterState,
    weighting: Weighting,
    speed: Speed,
    onToggle: () -> Unit,
    onClose: () -> Unit,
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

    val text = overlayText(state, weighting, speed)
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

    fun done(uri: Uri?, mime: String) {
        saved = uri?.let { SavedMedia(it, mime) }
        message = if (uri == null) R.string.camera_save_error else R.string.camera_saved
    }

    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView({ previewView }, Modifier.fillMaxSize())
            OutlinedButton(
                onClick = onClose,
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
                colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.Black.copy(alpha = 0.5f), contentColor = Color.White,
                ),
            ) { Text(stringResource(R.string.camera_close)) }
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
            if (!state.running) {
                Button(onToggle, Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.start))
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = {
                            busy = true
                            camera.takePhoto {
                                busy = false
                                done(it, "image/jpeg")
                            }
                        },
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

@Composable
private fun overlayText(state: MeterState, weighting: Weighting, speed: Speed): OverlayText {
    val levels = state.snapshot?.get(weighting)
    val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(Date())
    return OverlayText(
        level = levels?.get(speed)?.current?.db() ?: "–",
        unit = "dB$weighting",
        details = listOfNotNull(
            levels?.let { "Leq ${it.leq.db()}  Max ${it[speed].max.db()}" },
            "SPL Sense  $time",
            stringResource(R.string.uncalibrated_tag).takeIf { state.microphone?.correctionDb == null },
        ),
    )
}
