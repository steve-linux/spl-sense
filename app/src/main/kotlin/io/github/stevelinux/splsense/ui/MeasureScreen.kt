package io.github.stevelinux.splsense.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.stevelinux.splsense.AlertSettings
import io.github.stevelinux.splsense.EventSettings
import io.github.stevelinux.splsense.MeterState
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.core.Marker
import io.github.stevelinux.splsense.core.Speed
import io.github.stevelinux.splsense.core.Weighting

@Composable
fun MeasureScreen(
    state: MeterState,
    weighting: Weighting,
    speed: Speed,
    display: LevelDisplay,
    alert: AlertSettings,
    onWeighting: (Weighting) -> Unit,
    onSpeed: (Speed) -> Unit,
    onDisplay: (LevelDisplay) -> Unit,
    onAlert: (AlertSettings) -> Unit,
    onToggle: () -> Unit,
    onCamera: () -> Unit,
    onMark: (Marker) -> Unit = {},
    autoStopHours: Int = 0,
    savePlace: Boolean = false,
    onSavePlace: (Boolean) -> Unit = {},
    peakHold: PeakHold = PeakHold.S3,
    onPeakHold: (PeakHold) -> Unit = {},
    onResetHold: () -> Unit = {},
    event: EventSettings = EventSettings(),
    onEvent: (EventSettings) -> Unit = {},
) {
    val levels = state.snapshot?.get(weighting)
    val content = @Composable { withButton: Boolean ->
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LevelDisplayView(display, state, weighting, speed, peakHold, onResetHold, event)
            LevelDisplayPicker(display, onDisplay)
            // The other two show the maxima anyway.
            if (display != LevelDisplay.TREND && display != LevelDisplay.TABLE) {
                PeakHoldPicker(peakHold, onPeakHold, peakHold.level(state, weighting, speed), "dB$weighting", onResetHold)
            }
            Status(state)
            if (event.enabled) EventCard(state, event)

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Choice(Weighting.entries, weighting, { it.name }, onWeighting, Modifier.weight(1f))
                Choice(
                    Speed.entries, speed,
                    { stringResource(if (it == Speed.FAST) R.string.fast else R.string.slow) },
                    onSpeed, Modifier.weight(1f),
                )
            }

            if (withButton) StartStopButton(state.running, onToggle)
            if (autoStopHours > 0) {
                Text(
                    stringResource(R.string.auto_stop_active, autoStopHours),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(onCamera, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.camera_open))
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                StatRow(
                    stringResource(R.string.leq) to levels?.leq?.db(),
                    stringResource(R.string.min) to levels?.get(speed)?.min?.db(),
                    stringResource(R.string.max) to levels?.get(speed)?.max?.db(),
                    stringResource(R.string.peak) to state.snapshot?.lcPeak?.db(),
                )
                StatRow(
                    "L10" to levels?.l10?.db(),
                    "L50" to levels?.l50?.db(),
                    "L90" to levels?.l90?.db(),
                    stringResource(R.string.time) to state.snapshot?.let { duration(it.seconds.toInt()) },
                )
            }

            // The trend display shows the same minute already.
            if (display != LevelDisplay.TREND) {
                Panel(stringResource(R.string.last_minute)) {
                    Curve(
                        state.trace.map { it[weighting][speed].current },
                        capacity = 600,
                        Modifier.fillMaxWidth().height(140.dp).padding(top = 12.dp),
                    )
                }
            }

            MarkerPanel(state, onMark)
            AlertPanel(alert, state.alert, onAlert)
            EventPanel(event, state, onEvent)
            LocationPanel(savePlace, state, onSavePlace)

            Panel(stringResource(R.string.exposure)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                    val s = state.snapshot
                    Stat(stringResource(R.string.dose_niosh), s?.nioshDose?.let { "${it.db()}%" } ?: EMPTY, Modifier.weight(1f))
                    Stat(stringResource(R.string.dose_osha), s?.oshaDose?.let { "${it.db()}%" } ?: EMPTY, Modifier.weight(1f))
                    Stat("LEX,8h", s?.lex8h?.db() ?: EMPTY, Modifier.weight(1f))
                }
                Text(
                    stringResource(R.string.dose_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The button stays in reach whatever the rest of the page holds, unless the phone lies on its side.
        val pinned = maxHeight >= 400.dp
        Column {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                content(!pinned)
            }
            if (pinned) {
                HorizontalDivider()
                Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { StartStopButton(state.running, onToggle) }
            }
        }
    }
}

@Composable
private fun Status(state: MeterState) {
    val snapshot = state.snapshot
    val correction = state.microphone?.correctionDb
    val (text, warning) = when {
        state.failed -> stringResource(R.string.error_microphone) to true
        state.running && snapshot?.muted == true -> stringResource(R.string.muted) to true
        state.running && snapshot?.clipping == true -> stringResource(R.string.clipping) to true
        state.running && state.alert?.active == true ->
            stringResource(R.string.alert_active, state.alert.rule.thresholdDb) to true
        state.microphone == null -> return
        correction == null -> stringResource(R.string.not_calibrated) to false
        else -> stringResource(R.string.calibrated, correction.signedDb()) to false
    }
    // Warnings come and go while measuring.
    val others = if (!state.running) emptyList() else listOf(
        stringResource(R.string.clipping), stringResource(R.string.muted),
        stringResource(R.string.alert_active, 100), stringResource(R.string.not_calibrated),
    )
    SteadyText(
        text, others,
        style = MaterialTheme.typography.bodyMedium,
        color = if (warning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun StatRow(vararg stats: Pair<String, String?>) {
    Row(Modifier.fillMaxWidth()) {
        stats.forEach { (label, value) -> Stat(label, value ?: EMPTY, Modifier.weight(1f)) }
    }
}

@Composable
internal fun <T> Choice(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                icon = {},
            ) { Text(label(option), maxLines = 1) }
        }
    }
}

/**
 * Line of levels on a fixed 20-120 dB scale; [capacity] points fill the width.
 * [marks] are numbered positions from 0 to 1.
 */
@Composable
fun Curve(
    values: List<Double>, capacity: Int, modifier: Modifier,
    marks: List<Float> = emptyList(), photos: List<Float> = emptyList(),
) {
    val photoLabels = photos.indices.map { stringResource(R.string.photo_mark, it + 1) }
    val photoStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.primary)
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    Canvas(modifier) {
        val left = 28.dp.toPx()
        fun y(db: Double) =
            (size.height * (1 - (db.coerceIn(SCALE_MIN, SCALE_MAX) - SCALE_MIN) / (SCALE_MAX - SCALE_MIN))).toFloat()
        for (tick in 40..100 step 20) {
            val text = measurer.measure(tick.toString(), style)
            drawText(text, topLeft = Offset(0f, y(tick.toDouble()) - text.size.height / 2))
            drawLine(grid, Offset(left, y(tick.toDouble())), Offset(size.width, y(tick.toDouble())), 1.dp.toPx())
        }
        if (values.size < 2) return@Canvas
        val step = (size.width - left) / (capacity - 1)
        val start = size.width - step * (values.size - 1)
        val path = Path()
        values.forEachIndexed { i, db ->
            if (i == 0) path.moveTo(start, y(db)) else path.lineTo(start + i * step, y(db))
        }
        val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
        drawPath(path, line, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
        val labelHeight = measurer.measure("1", style).size.height.toFloat()
        fun labels(positions: List<Float>, name: (Int) -> String, style: TextStyle, top: Float) {
            val xs = positions.map { left + (size.width - left) * it.coerceIn(0f, 1f) }
            markLabels(xs, size.width, 4.dp.toPx(), name) { measurer.measure(it, style).size.width.toFloat() }
                .forEach { (text, x) -> drawText(measurer.measure(text, style), topLeft = Offset(x, top)) }
        }
        marks.forEach { position ->
            val x = left + (size.width - left) * position.coerceIn(0f, 1f)
            drawLine(style.color, Offset(x, labelHeight), Offset(x, size.height), 1.dp.toPx())
        }
        labels(marks, { "${it + 1}" }, style, 0f)
        // Notes are labelled at the top, photos at the bottom.
        val top = size.height - labelHeight
        photos.forEach { position ->
            val x = left + (size.width - left) * position.coerceIn(0f, 1f)
            drawLine(photoStyle.color, Offset(x, 0f), Offset(x, top), 1.dp.toPx(), pathEffect = dash)
        }
        labels(photos, { photoLabels[it] }, photoStyle, top)
    }
}
