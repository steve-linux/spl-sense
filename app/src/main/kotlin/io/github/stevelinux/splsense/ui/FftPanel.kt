package io.github.stevelinux.splsense.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.core.FftTrace
import io.github.stevelinux.splsense.core.SpectrumFrame
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

private const val LOW_DB = 0.0
private const val HIGH_DB = 120.0
private const val PEAKS = 5

/** Averaging times in seconds; 0 shows every frame as it comes. */
private val AVERAGES = listOf(0, 1, 5)

private enum class Range(val low: Double, val high: Double, val label: String, val ticks: List<Int>) {
    FULL(20.0, 20000.0, "20 – 20k", listOf(50, 100, 200, 500, 1000, 2000, 5000, 10000)),
    LOW(20.0, 300.0, "20 – 300", listOf(30, 50, 100, 200)),
    MIDDLE(200.0, 3000.0, "200 – 3k", listOf(300, 500, 1000, 2000)),
    HIGH(2000.0, 20000.0, "2k – 20k", listOf(3000, 5000, 10000)),
}

internal fun hertz(value: Double): String =
    if (value < 1000) String.format(Locale.getDefault(), "%.1f Hz", value)
    else String.format(Locale.getDefault(), "%.3f kHz", value / 1000)

/** Narrow-band spectrum with averaging, maximum hold, cursor and a list of tones. */
@Composable
fun FftPanel(frame: SpectrumFrame) {
    var range by rememberSaveable { mutableStateOf(Range.FULL) }
    var average by rememberSaveable { mutableStateOf(1) }
    var hold by rememberSaveable { mutableStateOf(false) }
    var restarts by remember { mutableStateOf(0) }
    var cursor by rememberSaveable { mutableStateOf<Double?>(null) }

    val trace = remember(average, restarts) { FftTrace(average.toDouble()).apply { add(frame.lines) } }
    var lines by remember(trace) { mutableStateOf(trace.average) }
    LaunchedEffect(trace, frame) {
        trace.add(frame.lines)
        lines = trace.average
    }

    Panel(stringResource(R.string.fft_title)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Range.entries.forEach {
                FilterChip(it == range, { range = it; cursor = null }, { Text(it.label) })
            }
        }
        Plot(
            lines, if (hold) trace.highest else null, range, cursor,
            onCursor = { cursor = it },
            Modifier.fillMaxWidth().height(280.dp).padding(top = 8.dp),
        )
        val at = cursor
        Text(
            if (at == null) stringResource(R.string.fft_cursor_hint)
            else {
                val step = (range.high / range.low).pow(1 / 200.0)
                val level = FftTrace.columns(lines, at / step, at * step, 1)[0].toDouble()
                stringResource(R.string.fft_cursor, hertz(at), level.db())
            },
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyMedium.tabular(),
        )

        Text(stringResource(R.string.fft_average), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium)
        val live = stringResource(R.string.fft_live)
        Choice(AVERAGES, average, { if (it == 0) live else "$it s" }, { average = it }, Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(hold, { hold = !hold }, { Text(stringResource(R.string.fft_hold)) })
            if (hold) TextButton({ restarts++ }) { Text(stringResource(R.string.fft_reset)) }
        }

        Text(stringResource(R.string.fft_peaks), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
        val peaks = FftTrace.peaks(lines, range.low, range.high, PEAKS)
        Column(Modifier.padding(top = 4.dp)) {
            if (peaks.isEmpty()) Text(stringResource(R.string.fft_no_peaks), style = MaterialTheme.typography.bodyMedium)
            peaks.forEach { peak ->
                Row(Modifier.fillMaxWidth()) {
                    Text(hertz(peak.hz), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge.tabular())
                    Text("${peak.db.db()} dBZ", style = MaterialTheme.typography.bodyLarge.tabular())
                }
            }
        }
        Text(
            stringResource(R.string.fft_note),
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Plot(
    lines: FloatArray,
    highest: FloatArray?,
    range: Range,
    cursor: Double?,
    onCursor: (Double) -> Unit,
    modifier: Modifier,
) {
    val ink = MaterialTheme.colorScheme.primary
    val holdColor = levelColor(75.0)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val strong = MaterialTheme.colorScheme.onSurface
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val left = 28.dp

    val gestures = Modifier.pointerInput(range) {
        fun hz(x: Float): Double {
            val start = left.toPx()
            val t = ((x - start) / (size.width - start)).coerceIn(0f, 1f)
            return range.low * (range.high / range.low).pow(t.toDouble())
        }
        detectTapGestures { onCursor(hz(it.x)) }
    }.pointerInput(range) {
        // Only sideways, so that the page can still be scrolled from here.
        detectHorizontalDragGestures { change, _ ->
            val start = left.toPx()
            val t = ((change.position.x - start) / (size.width - start)).coerceIn(0f, 1f)
            onCursor(range.low * (range.high / range.low).pow(t.toDouble()))
        }
    }
    Canvas(modifier.then(gestures)) {
        val start = left.toPx()
        val bottom = size.height - 20.dp.toPx()
        val width = size.width - start
        fun y(db: Double) = (bottom * (1 - (db.coerceIn(LOW_DB, HIGH_DB) - LOW_DB) / (HIGH_DB - LOW_DB))).toFloat()
        fun x(hz: Double) = start + width * (ln(hz / range.low) / ln(range.high / range.low)).toFloat()

        for (tick in 20..100 step 20) {
            val text = measurer.measure(tick.toString(), style)
            drawText(text, topLeft = Offset(0f, y(tick.toDouble()) - text.size.height / 2))
            drawLine(grid, Offset(start, y(tick.toDouble())), Offset(size.width, y(tick.toDouble())), 1.dp.toPx())
        }
        for (tick in range.ticks) {
            val text = measurer.measure(if (tick < 1000) "$tick" else "${tick / 1000}k", style)
            val at = x(tick.toDouble())
            drawLine(grid, Offset(at, 0f), Offset(at, bottom), 1.dp.toPx())
            drawText(text, topLeft = Offset(at - text.size.width / 2, bottom + 4.dp.toPx()))
        }
        highest?.let { curve(it, range, start, width, ::y, holdColor, 1.dp.toPx()) }
        curve(lines, range, start, width, ::y, ink, 1.5.dp.toPx())
        if (cursor != null) drawLine(strong, Offset(x(cursor), 0f), Offset(x(cursor), bottom), 1.dp.toPx())
    }
}

private fun DrawScope.curve(
    lines: FloatArray, range: Range, start: Float, width: Float, y: (Double) -> Float,
    color: androidx.compose.ui.graphics.Color, stroke: Float,
) {
    val points = (width / 2).toInt().coerceAtLeast(2)
    val levels = FftTrace.columns(lines, range.low, range.high, points)
    val path = Path()
    levels.forEachIndexed { i, db ->
        val at = start + width * i / (points - 1)
        if (i == 0) path.moveTo(at, y(db.toDouble())) else path.lineTo(at, y(db.toDouble()))
    }
    drawPath(path, color, style = Stroke(stroke))
}
