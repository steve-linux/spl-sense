package io.github.stevelinux.splsense.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as SystemSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.activity.compose.LocalActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stevelinux.splsense.AlertSettings
import io.github.stevelinux.splsense.SplSenseApp
import io.github.stevelinux.splsense.MeasureService
import io.github.stevelinux.splsense.R

private enum class Tab(@param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
    MEASURE(R.string.tab_measure, R.drawable.ic_meter),
    SPECTRUM(R.string.tab_spectrum, R.drawable.ic_spectrum),
    TOOLS(R.string.tab_tools, R.drawable.ic_tools),
    HISTORY(R.string.tab_history, R.drawable.ic_history),
    CALIBRATION(R.string.tab_calibration, R.drawable.ic_calibrate),
}

private enum class FullScreen { CAMERA, AUTO_CALIBRATION, PLAN }

@Composable
fun SplSenseScreen(app: SplSenseApp) {
    val state by app.meter.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.MEASURE) }
    var weighting by remember { mutableStateOf(app.settings.weighting) }
    var speed by remember { mutableStateOf(app.settings.speed) }
    var display by remember { mutableStateOf(app.settings.display) }
    var peakHold by remember { mutableStateOf(app.settings.peakHold) }
    var event by remember { mutableStateOf(app.settings.event) }
    var savePlace by remember { mutableStateOf(app.settings.savePlace) }
    var alert by remember { mutableStateOf(app.settings.alert) }
    var overlay by remember { mutableStateOf(app.settings.overlay) }
    val toggle = rememberToggle(app, state.running)
    val changeAlert = { value: AlertSettings -> alert = value; app.meter.setAlert(value) }
    val changeSavePlace = { value: Boolean ->
        savePlace = value
        app.settings.savePlace = value
        if (!value) app.meter.setPlace(null)
        // A running measurement starts looking at once.
        else if (state.running) MeasureService.start(app)
    }
    var fullScreen by rememberSaveable { mutableStateOf<FullScreen?>(null) }

    val view = LocalView.current
    val generating by app.generator.playing.collectAsStateWithLifecycle()
    // A measurement of many hours should not keep the display lit, unless the camera is waiting for a noise.
    val keepOn = generating || state.running && (app.settings.autoStopHours < 8 || fullScreen == FullScreen.CAMERA)
    DisposableEffect(keepOn) {
        view.keepScreenOn = keepOn
        onDispose { view.keepScreenOn = false }
    }

    val tabs = rememberSaveableStateHolder()
    var planId by rememberSaveable { mutableStateOf("") }
    val close = { fullScreen = null }
    when (fullScreen) {
        FullScreen.CAMERA -> return CameraScreen(
            state, weighting, speed, toggle, close,
            options = overlay, onOptions = { overlay = it; app.settings.overlay = it },
            alert = alert, onAlert = changeAlert, alerts = app.meter.alerts,
            savePlace = savePlace, onSavePlace = changeSavePlace, onPhoto = app.sessions::addPhoto,
        )
        FullScreen.AUTO_CALIBRATION ->
            return AutoCalibrationScreen(state, weighting, speed, app.meter, toggle, close)
        FullScreen.PLAN -> return PlanScreen(planId, app.plans, app.sessions, state, toggle, close)
        null -> Unit
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach {
                    NavigationBarItem(
                        selected = tab == it,
                        onClick = { tab = it },
                        icon = { Icon(painterResource(it.icon), contentDescription = null) },
                        label = {
                            // Five labels have to share the width of a small phone.
                            Text(
                                stringResource(it.label), maxLines = 1, softWrap = false,
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                            )
                        },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            // Every tab comes back as it was left.
            tabs.SaveableStateProvider(tab) { when (tab) {
                Tab.MEASURE -> MeasureScreen(
                    state, weighting, speed, display, alert,
                    onWeighting = { weighting = it; app.settings.weighting = it },
                    onSpeed = { speed = it; app.settings.speed = it },
                    onDisplay = { display = it; app.settings.display = it },
                    onAlert = changeAlert,
                    onToggle = toggle,
                    onCamera = { fullScreen = FullScreen.CAMERA },
                    onMark = app.meter::mark,
                    autoStopHours = app.settings.autoStopHours,
                    savePlace = savePlace,
                    onSavePlace = changeSavePlace,
                    peakHold = peakHold,
                    onPeakHold = {
                        // A fixed mark starts from now, not from an old maximum.
                        if (it == PeakHold.FIXED) app.meter.resetHold()
                        peakHold = it
                        app.settings.peakHold = it
                    },
                    onResetHold = app.meter::resetHold,
                    event = event,
                    onEvent = { event = it; app.meter.setEvent(it) },
                )
                Tab.SPECTRUM -> SpectrumScreen(state, toggle)
                Tab.TOOLS -> ToolsScreen(app, state, toggle) {
                    planId = it
                    fullScreen = FullScreen.PLAN
                }
                Tab.HISTORY -> HistoryScreen(app.sessions, state.running, app.settings.dayScheme)
                Tab.CALIBRATION -> CalibrationScreen(
                    state, weighting, app.meter, app.settings.inputKey, toggle,
                    onAuto = { fullScreen = FullScreen.AUTO_CALIBRATION },
                )
            } }
        }
    }
}

/** Starts or stops the measurement, asking for the microphone when needed. */
@Composable
private fun rememberToggle(app: SplSenseApp, running: Boolean): () -> Unit {
    val activity: Activity = LocalActivity.current ?: return {}
    var explain by rememberSaveable { mutableStateOf(false) }
    var blocked by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result[Manifest.permission.RECORD_AUDIO] == true) {
            MeasureService.start(activity)
        } else {
            blocked = !ActivityCompat.shouldShowRequestPermissionRationale(
                activity, Manifest.permission.RECORD_AUDIO,
            )
            explain = true
        }
    }
    val request = {
        val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.POST_NOTIFICATIONS)
        } else emptyArray()
        launcher.launch(arrayOf(Manifest.permission.RECORD_AUDIO) + notifications)
    }

    if (explain) {
        AlertDialog(
            onDismissRequest = { explain = false },
            title = { Text(stringResource(R.string.permission_title)) },
            text = { Text(stringResource(R.string.permission_text)) },
            confirmButton = {
                TextButton(onClick = {
                    explain = false
                    if (blocked) {
                        activity.startActivity(
                            Intent(
                                SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", activity.packageName, null),
                            ),
                        )
                    } else request()
                }) {
                    Text(stringResource(if (blocked) R.string.open_settings else R.string.permission_grant))
                }
            },
            dismissButton = {
                TextButton(onClick = { explain = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    return {
        when {
            running -> app.meter.stop()
            ContextCompat.checkSelfPermission(activity, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED -> MeasureService.start(activity)
            else -> request()
        }
    }
}
