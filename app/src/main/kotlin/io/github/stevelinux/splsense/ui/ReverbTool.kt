package io.github.stevelinux.splsense.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stevelinux.splsense.MeterEngine
import io.github.stevelinux.splsense.MeterState
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.core.ReverbAnalysis
import io.github.stevelinux.splsense.core.ReverbCapture
import io.github.stevelinux.splsense.core.ReverbResult
import java.util.Locale

@Composable
fun ReverbTool(meter: MeterEngine, state: MeterState, onToggle: () -> Unit) {
    val results by meter.reverbs.collectAsStateWithLifecycle()
    ReverbContent(
        state, results, onToggle,
        onStart = meter::startReverb, onCancel = meter::cancelReverb,
        onRemoveLast = meter::removeLastReverb, onClear = meter::clearReverbs,
    )
}

@Composable
fun ReverbContent(
    state: MeterState,
    results: List<ReverbResult>,
    onToggle: () -> Unit,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onRemoveLast: () -> Unit,
    onClear: () -> Unit,
) {
    Panel(stringResource(R.string.reverb_title)) {
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.reverb == null) {
                Text(stringResource(R.string.reverb_intro))
                if (state.running) {
                    Button(onStart, Modifier.fillMaxWidth()) {
                        Text(stringResource(if (results.isEmpty()) R.string.reverb_start else R.string.reverb_again))
                    }
                } else {
                    StartStopButton(false, onToggle)
                }
            } else {
                if (state.reverbRejected) Text(stringResource(R.string.reverb_rejected), color = MaterialTheme.colorScheme.error)
                Text(
                    stringResource(
                        when (state.reverb) {
                            ReverbCapture.Phase.SETTLING -> R.string.reverb_settling
                            ReverbCapture.Phase.READY -> R.string.reverb_ready
                            else -> R.string.reverb_capturing
                        },
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    color = if (state.reverb == ReverbCapture.Phase.READY) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                )
                if (state.reverb != ReverbCapture.Phase.READY) LinearProgressIndicator(Modifier.fillMaxWidth())
                TextButton(onCancel) { Text(stringResource(R.string.cancel)) }
            }
        }
    }
    if (results.isEmpty()) return

    val average = ReverbAnalysis.average(results)
    val last = results.last()
    Panel(stringResource(R.string.reverb_result)) {
        Text(
            ReverbAnalysis.middle(average)?.let { "${it.seconds()} s" } ?: EMPTY,
            style = MaterialTheme.typography.displayMedium.tabular(),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            stringResource(R.string.reverb_middle) + " · " +
                pluralStringResource(R.plurals.reverb_count, results.size, results.size),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val longest = average.filterNotNull().maxOrNull() ?: 1.0
            average.forEachIndexed { band, seconds -> BandRow(ReverbAnalysis.LABELS[band], seconds, longest) }
        }
        val warnings = buildList {
            if (last.clipped) add(R.string.reverb_clipped)
            if (last.bands.any { it.seconds == null }) add(R.string.reverb_noisy)
            if (last.bands.any { !it.straight }) add(R.string.reverb_curved)
        }
        warnings.forEach {
            Text(stringResource(it), Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error)
        }
        val context = LocalContext.current
        FlowRow(Modifier.padding(top = 4.dp)) {
            TextButton({ share(context, results, average) }) { Text(stringResource(R.string.camera_share)) }
            TextButton(onRemoveLast) { Text(stringResource(R.string.reverb_remove_last)) }
            TextButton(onClear) { Text(stringResource(R.string.reverb_clear)) }
        }
    }

    Panel(stringResource(R.string.reverb_curve)) {
        var band by rememberSaveable { mutableStateOf(3) }
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chips(ReverbAnalysis.LABELS.indices.toList(), band, { ReverbAnalysis.LABELS[it] }) { band = it }
            val decay = last.bands[band]
            DecayCurve(decay.curve, Modifier.fillMaxWidth().height(200.dp))
            Text(
                decay.range?.let { stringResource(R.string.reverb_headroom, it.name, decay.headroomDb.db()) }
                    ?: stringResource(R.string.reverb_headroom_low, decay.headroomDb.db()),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                stringResource(R.string.reverb_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BandRow(label: String, seconds: Double?, longest: Double) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(hertz(label), Modifier.width(64.dp), style = MaterialTheme.typography.bodyMedium)
        Box(Modifier.weight(1f)) {
            if (seconds != null) {
                Box(
                    Modifier.fillMaxWidth((seconds / longest).toFloat()).height(12.dp)
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(3.dp)),
                )
            }
        }
        Text(
            seconds?.let { "${it.seconds()} s" } ?: EMPTY,
            Modifier.width(72.dp),
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodyLarge.tabular(),
        )
    }
}

/** Decay from 0 to -60 dB; the time axis fits the curve. */
@Composable
private fun DecayCurve(curve: List<Float>, modifier: Modifier) {
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val shown = remember(curve) { curve.indexOfFirst { it < -60 }.let { if (it < 0) curve else curve.take(it + 1) } }
    Canvas(modifier) {
        val left = 32.dp.toPx()
        val bottom = size.height - 18.dp.toPx()
        val top = 6.dp.toPx()
        fun y(db: Float) = top + (bottom - top) * (-db / 60).coerceIn(0f, 1f)
        for (db in 0 downTo -60 step 20) {
            val text = measurer.measure(db.toString(), style)
            drawText(text, topLeft = Offset(left - text.size.width - 6.dp.toPx(), y(db.toFloat()) - text.size.height / 2))
            drawLine(grid, Offset(left, y(db.toFloat())), Offset(size.width, y(db.toFloat())), 1.dp.toPx())
        }
        if (shown.size < 2) return@Canvas
        val seconds = shown.size * ReverbAnalysis.STEP_SECONDS
        val unit = listOf(0.05, 0.1, 0.25, 0.5, 1.0, 2.0, 5.0).first { seconds / it <= 5 }
        var tick = 0.0
        while (tick <= seconds) {
            val x = left + (size.width - left) * (tick / seconds).toFloat()
            val text = measurer.measure("${tick.seconds()} s", style)
            drawText(text, topLeft = Offset((x - text.size.width / 2).coerceIn(left, size.width - text.size.width), bottom + 2.dp.toPx()))
            tick += unit
        }
        val path = Path()
        shown.forEachIndexed { i, db ->
            val x = left + (size.width - left) * i / (shown.size - 1)
            if (i == 0) path.moveTo(x, y(db)) else path.lineTo(x, y(db))
        }
        drawPath(path, line, style = Stroke(2.dp.toPx()))
    }
}

private fun hertz(label: String) = if (label.endsWith("k")) label.dropLast(1) + " kHz" else "$label Hz"

private fun Double.seconds() = String.format(Locale.getDefault(), "%.2f", this)

private fun share(context: Context, results: List<ReverbResult>, average: List<Double?>) {
    val text = buildString {
        appendLine(context.getString(R.string.reverb_title) + " - SPL Sense")
        ReverbAnalysis.middle(average)?.let {
            appendLine("${it.seconds()} s (${context.getString(R.string.reverb_middle)})")
        }
        appendLine(context.resources.getQuantityString(R.plurals.reverb_count, results.size, results.size))
        average.forEachIndexed { band, seconds ->
            val single = results.joinToString(", ") { it.bands[band].seconds?.seconds() ?: EMPTY }
            appendLine("${hertz(ReverbAnalysis.LABELS[band])}: ${seconds?.let { "${it.seconds()} s" } ?: EMPTY} ($single)")
        }
    }
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null))
}
