package io.github.stevelinux.splsense.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.core.SessionSummary
import io.github.stevelinux.splsense.core.SpectrumAnalyzer
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs
import kotlin.math.ceil

/** Two saved sessions side by side; differences are [after] minus [before]. */
@Composable
fun CompareScreen(before: SessionSummary, after: SessionSummary, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val first = MaterialTheme.colorScheme.primary
    val second = if (isSystemInDarkTheme()) Color(0xFFFFC857) else Color(0xFF9A6200)
    val date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Panel(stringResource(R.string.compare_title)) {
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Line("", stringResource(R.string.compare_before), stringResource(R.string.compare_after), stringResource(R.string.compare_change), first, second)
                Line(
                    "", date.format(Date(before.info.startedAtMillis)), date.format(Date(after.info.startedAtMillis)), "",
                    small = true,
                )
                Line(stringResource(R.string.time), duration(before.seconds), duration(after.seconds), "")
                Level("LAeq", before.laeq, after.laeq)
                Level("LAFmax", before.lafMax, after.lafMax)
                Level("LCpeak", before.lcPeak, after.lcPeak)
                Level("L10", before.l10, after.l10)
                Level("L50", before.l50, after.l50)
                Level("L90", before.l90, after.l90)
                val sameChain = before.info.let { a ->
                    after.info.let { a.device == it.device && a.offsetDb == it.offsetDb && a.frequencyCorrection == it.frequencyCorrection }
                }
                if (!sameChain) Text(stringResource(R.string.compare_setup), color = MaterialTheme.colorScheme.error)
            }
        }
        Panel(stringResource(R.string.report_curve)) {
            Curves(before, after, first, second, Modifier.fillMaxWidth().height(200.dp).padding(top = 12.dp))
        }
        val a = before.bands
        val b = after.bands
        if (a != null && b != null) {
            Panel(stringResource(R.string.compare_bands)) {
                Differences(a.indices.map { b[it] - a[it] }, Modifier.fillMaxWidth().height(200.dp).padding(top = 12.dp))
                Text(
                    stringResource(R.string.compare_bands_note),
                    Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        OutlinedButton(onClose, Modifier.fillMaxWidth()) { Text(stringResource(R.string.camera_close)) }
    }
}

@Composable
private fun Level(name: String, before: Double, after: Double) =
    Line(name, before.db(), after.db(), (after - before).signedDb(), bold = true)

@Composable
private fun Line(
    name: String, before: String, after: String, change: String,
    first: Color = Color.Unspecified, second: Color = Color.Unspecified,
    small: Boolean = false, bold: Boolean = false,
) {
    val style = (if (small) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge).tabular()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(name, Modifier.width(64.dp), style = MaterialTheme.typography.bodyMedium)
        Text(before, Modifier.weight(1f), color = first, style = style, textAlign = TextAlign.End)
        Text(after, Modifier.weight(1f), color = second, style = style, textAlign = TextAlign.End)
        Text(change, Modifier.weight(1f), style = style, textAlign = TextAlign.End, fontWeight = if (bold) FontWeight.SemiBold else null)
    }
}

/** Both curves start together, on the time axis of the longer one. */
@Composable
private fun Curves(before: SessionSummary, after: SessionSummary, first: Color, second: Color, modifier: Modifier) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val all = before.curve + after.curve
    val low = (all.min() / 10).toInt() * 10
    val high = maxOf(low + 20, ceil(all.max() / 10).toInt() * 10)
    val seconds = maxOf(before.seconds, after.seconds)
    Canvas(modifier) {
        val left = 28.dp.toPx()
        val bottom = size.height - 18.dp.toPx()
        fun y(db: Double) = (bottom * (1 - (db - low) / (high - low))).toFloat()
        for (tick in low..high step 10) {
            val text = measurer.measure(tick.toString(), style)
            drawText(text, topLeft = Offset(0f, (y(tick.toDouble()) - text.size.height / 2).coerceAtLeast(0f)))
            drawLine(grid, Offset(left, y(tick.toDouble())), Offset(size.width, y(tick.toDouble())), 1.dp.toPx())
        }
        val end = measurer.measure(duration(seconds), style)
        drawText(measurer.measure("00:00", style), topLeft = Offset(left, bottom + 2.dp.toPx()))
        drawText(end, topLeft = Offset(size.width - end.size.width, bottom + 2.dp.toPx()))
        for ((session, color) in listOf(before to first, after to second)) {
            val width = (size.width - left) * session.seconds / seconds
            val path = Path()
            session.curve.forEachIndexed { i, db ->
                val x = left + width * i / (session.curve.size - 1).coerceAtLeast(1)
                if (i == 0) path.moveTo(x, y(db)) else path.lineTo(x, y(db))
            }
            drawPath(path, color, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
        }
    }
}

/** Bars above zero where the second session is louder. */
@Composable
private fun Differences(values: List<Double>, modifier: Modifier) {
    val louder = MaterialTheme.colorScheme.error
    val quieter = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val reach = (ceil(values.maxOf { abs(it) } / 10).toInt() * 10).coerceIn(10, 60)
    Canvas(modifier) {
        val left = 32.dp.toPx()
        val bottom = size.height - 18.dp.toPx()
        fun y(db: Double) = (bottom * (0.5 - db.coerceIn(-reach.toDouble(), reach.toDouble()) / reach / 2)).toFloat()
        for (tick in listOf(-reach, -reach / 2, 0, reach / 2, reach)) {
            val text = measurer.measure(if (tick > 0) "+$tick" else "$tick", style)
            drawText(text, topLeft = Offset(0f, (y(tick.toDouble()) - text.size.height / 2).coerceIn(0f, bottom - text.size.height / 2)))
            drawLine(grid, Offset(left, y(tick.toDouble())), Offset(size.width, y(tick.toDouble())), 1.dp.toPx())
        }
        val slot = (size.width - left) / values.size
        values.forEachIndexed { i, db ->
            val top = minOf(y(db), y(0.0))
            drawRect(
                if (db > 0) louder else quieter,
                Offset(left + i * slot + 1.dp.toPx(), top),
                Size(slot - 2.dp.toPx(), maxOf(y(db), y(0.0)) - top),
            )
            if (i % 3 == 0) {
                val text = measurer.measure(SpectrumAnalyzer.LABELS[i], style)
                val x = (left + (i + 0.5f) * slot - text.size.width / 2).coerceAtMost(size.width - text.size.width)
                drawText(text, topLeft = Offset(x, bottom + 2.dp.toPx()))
            }
        }
    }
}
