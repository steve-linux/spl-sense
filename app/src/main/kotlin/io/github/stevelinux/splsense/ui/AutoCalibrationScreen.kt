package io.github.stevelinux.splsense.ui

import android.Manifest
import android.content.pm.ActivityInfo
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.stevelinux.splsense.MeterEngine
import io.github.stevelinux.splsense.MeterState
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.ReferenceCamera
import io.github.stevelinux.splsense.core.ComparisonResult
import io.github.stevelinux.splsense.core.ReferenceComparison
import io.github.stevelinux.splsense.core.Speed
import io.github.stevelinux.splsense.core.Weighting

/** A value on the display is shown as current for this long. */
private const val FRESH_SECONDS = 1.0
private const val TIMEOUT_SECONDS = 60.0

private fun now() = SystemClock.elapsedRealtime() / 1000.0

sealed interface AutoCalibration {
    /** Waiting for the user to aim at the display. */
    data object Aiming : AutoCalibration
    data class Comparing(val progress: Float) : AutoCalibration
    /** [result] is null if the display could not be read long enough. */
    data class Finished(val result: ComparisonResult?) : AutoCalibration
}

/** Calibrates against a sound level meter whose display is read by the camera. */
@Composable
fun AutoCalibrationScreen(
    state: MeterState,
    initialWeighting: Weighting,
    initialSpeed: Speed,
    meter: MeterEngine,
    onToggle: () -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    CameraPermission(listOf(Manifest.permission.CAMERA), R.string.auto_permission_text, onClose) {
        var weighting by remember { mutableStateOf(initialWeighting) }
        var speed by remember { mutableStateOf(initialSpeed) }
        var phase by remember { mutableStateOf<AutoCalibration>(AutoCalibration.Aiming) }
        var reference by remember { mutableStateOf<Double?>(null) }
        var lastSeen by remember { mutableStateOf(0.0) }
        var comparison by remember { mutableStateOf<ReferenceComparison?>(null) }
        var started by remember { mutableStateOf(0.0) }
        var error by remember { mutableStateOf(false) }
        var zoom by remember { mutableFloatStateOf(1f) }

        val context = LocalContext.current
        val owner = LocalLifecycleOwner.current
        val camera = remember { ReferenceCamera(context.applicationContext) }
        val previewView = remember { PreviewView(context) }

        val activity = LocalActivity.current
        DisposableEffect(Unit) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            onDispose {
                camera.close()
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
        LaunchedEffect(Unit) {
            error = !camera.open(owner, previewView.surfaceProvider) { time, reading ->
                if (reading != null) {
                    reference = reading.value
                    lastSeen = time
                    comparison?.addReference(time, reading.value)
                } else if (time - lastSeen > FRESH_SECONDS) {
                    reference = null
                }
            }
        }

        // Another microphone or a stopped measurement makes the collected readings useless.
        LaunchedEffect(state.microphone?.key, state.running) {
            if (comparison != null) {
                comparison = null
                phase = AutoCalibration.Aiming
            }
        }
        val snapshot by rememberUpdatedState(state.snapshot)
        LaunchedEffect(state.snapshot) {
            val current = comparison ?: return@LaunchedEffect
            snapshot?.let { current.addPhone(now(), it[weighting][speed].current) }
            phase = when {
                current.done -> AutoCalibration.Finished(current.result())
                now() - started > TIMEOUT_SECONDS -> AutoCalibration.Finished(null)
                else -> AutoCalibration.Comparing(current.progress)
            }
            if (phase is AutoCalibration.Finished) comparison = null
        }

        AutoCalibrationContent(
            state, weighting, speed, phase, reference, error, zoom,
            onWeighting = { weighting = it },
            onSpeed = { speed = it },
            onZoom = {
                zoom = if (zoom == 1f) 2f else 1f
                camera.zoom(zoom)
            },
            onStart = {
                started = now()
                comparison = ReferenceComparison()
                phase = AutoCalibration.Comparing(0f)
            },
            onCancel = {
                comparison = null
                phase = AutoCalibration.Aiming
            },
            onApply = {
                meter.setCorrection((state.microphone?.correctionDb ?: 0.0) + it)
                onClose()
            },
            onToggle = onToggle,
            onClose = onClose,
        ) {
            AndroidView({ previewView }, Modifier.fillMaxSize())
        }
    }
}

@Composable
fun AutoCalibrationContent(
    state: MeterState,
    weighting: Weighting,
    speed: Speed,
    phase: AutoCalibration,
    reference: Double?,
    cameraError: Boolean,
    zoom: Float,
    onWeighting: (Weighting) -> Unit,
    onSpeed: (Speed) -> Unit,
    onZoom: () -> Unit,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onApply: (Double) -> Unit,
    onToggle: () -> Unit,
    onClose: () -> Unit,
    preview: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.auto_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onClose) { Text(stringResource(R.string.camera_close)) }
        }

        if (phase !is AutoCalibration.Finished) {
            Text(stringResource(R.string.auto_aim))
            Box(Modifier.widthIn(max = 300.dp).fillMaxWidth().aspectRatio(0.75f)) {
                preview()
                Target(reference != null)
                OutlinedButton(
                    onClick = onZoom,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                    colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.5f), contentColor = Color.White,
                    ),
                ) { Text(if (zoom == 1f) "2×" else "1×") }
            }
            if (cameraError) Text(stringResource(R.string.camera_error), color = MaterialTheme.colorScheme.error)
            Row(Modifier.fillMaxWidth()) {
                Stat(stringResource(R.string.auto_reference), reference?.db() ?: EMPTY, Modifier.weight(1f))
                Stat(
                    stringResource(R.string.auto_phone, "dB$weighting"),
                    state.snapshot?.get(weighting)?.get(speed)?.current?.db() ?: EMPTY,
                    Modifier.weight(1f),
                )
            }
        }

        when (phase) {
            AutoCalibration.Aiming -> Aiming(
                state, weighting, speed, reference != null, onWeighting, onSpeed, onStart, onToggle,
            )
            is AutoCalibration.Comparing -> {
                LinearProgressIndicator({ phase.progress }, Modifier.fillMaxWidth())
                Text(stringResource(R.string.auto_running))
                OutlinedButton(onCancel) { Text(stringResource(R.string.cancel)) }
            }
            is AutoCalibration.Finished -> Result(phase.result, onApply, onCancel)
        }
    }
}

/** Frame for the digits; everything outside is dimmed. */
@Composable
private fun Target(found: Boolean) {
    val color = if (found) Color(0xFF7FE3D4) else Color.White
    Canvas(Modifier.fillMaxSize()) {
        val area = ReferenceCamera.TARGET
        val topLeft = Offset(area.left * size.width, area.top * size.height)
        val box = Size(area.width() * size.width, area.height() * size.height)
        val shade = Color.Black.copy(alpha = 0.45f)
        drawRect(shade, Offset.Zero, Size(size.width, topLeft.y))
        drawRect(shade, Offset(0f, topLeft.y + box.height), Size(size.width, size.height - topLeft.y - box.height))
        drawRect(shade, Offset(0f, topLeft.y), Size(topLeft.x, box.height))
        drawRect(shade, Offset(topLeft.x + box.width, topLeft.y), Size(size.width - topLeft.x - box.width, box.height))
        drawRoundRect(color, topLeft, box, CornerRadius(8.dp.toPx()), style = Stroke(3.dp.toPx()))
    }
}

@Composable
private fun Aiming(
    state: MeterState,
    weighting: Weighting,
    speed: Speed,
    readable: Boolean,
    onWeighting: (Weighting) -> Unit,
    onSpeed: (Speed) -> Unit,
    onStart: () -> Unit,
    onToggle: () -> Unit,
) {
    Text(stringResource(R.string.auto_same_settings))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Choice(Weighting.entries, weighting, { it.name }, onWeighting, Modifier.weight(1f))
        Choice(
            Speed.entries, speed,
            { stringResource(if (it == Speed.FAST) R.string.fast else R.string.slow) },
            onSpeed, Modifier.weight(1f),
        )
    }
    if (!state.running) {
        StartStopButton(false, onToggle)
    } else {
        Button(onStart, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = readable && state.snapshot != null) {
            Text(stringResource(R.string.auto_start))
        }
    }
    Text(
        stringResource(R.string.auto_tips),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Result(result: ComparisonResult?, onApply: (Double) -> Unit, onRepeat: () -> Unit) {
    if (result != null) {
        Row(Modifier.fillMaxWidth()) {
            Stat(stringResource(R.string.auto_reference), result.referenceDb.db(), Modifier.weight(1f))
            Stat(stringResource(R.string.auto_difference), result.differenceDb.signedDb(), Modifier.weight(1f))
            Stat(stringResource(R.string.auto_spread), "±" + result.spreadDb.db(), Modifier.weight(1f))
        }
    }
    val problem = when {
        result == null -> R.string.auto_timeout
        result.issue == ComparisonResult.Issue.TOO_QUIET -> R.string.auto_quiet
        result.issue == ComparisonResult.Issue.INCONSISTENT -> R.string.auto_inconsistent
        result.issue == ComparisonResult.Issue.NOT_LINEAR -> R.string.auto_not_linear
        else -> null
    }
    if (problem != null) {
        Text(stringResource(problem), color = MaterialTheme.colorScheme.error)
        Button(onRepeat, Modifier.fillMaxWidth()) { Text(stringResource(R.string.auto_repeat)) }
    } else if (result != null) {
        Text(stringResource(R.string.auto_ok))
        Button({ onApply(result.differenceDb) }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(stringResource(R.string.cal_apply))
        }
        OutlinedButton(onRepeat, Modifier.fillMaxWidth()) { Text(stringResource(R.string.auto_repeat)) }
        Text(
            stringResource(R.string.cal_restart_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
