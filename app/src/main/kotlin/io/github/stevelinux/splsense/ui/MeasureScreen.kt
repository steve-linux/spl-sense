package io.github.stevelinux.splsense.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.stevelinux.splsense.MeterState
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.core.Speed
import io.github.stevelinux.splsense.core.Weighting

private const val SCALE_MIN = 20.0
private const val SCALE_MAX = 120.0
private const val EMPTY = "–"

@Composable
fun MeasureScreen(
    state: MeterState,
    weighting: Weighting,
    speed: Speed,
    onWeighting: (Weighting) -> Unit,
    onSpeed: (Speed) -> Unit,
    onToggle: () -> Unit,
    onCamera: () -> Unit,
) {
    val levels = state.snapshot?.get(weighting)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Gauge(levels?.get(speed)?.current, "dB$weighting")
        Status(state)

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Choice(Weighting.entries, weighting, { it.name }, onWeighting, Modifier.weight(1f))
            Choice(
                Speed.entries, speed,
                { stringResource(if (it == Speed.FAST) R.string.fast else R.string.slow) },
                onSpeed, Modifier.weight(1f),
            )
        }

        StartStopButton(state.running, onToggle)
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

        Panel(stringResource(R.string.last_minute)) {
            Curve(
                state.trace.map { it[weighting][speed].current },
                capacity = 600,
                Modifier.fillMaxWidth().height(140.dp).padding(top = 12.dp),
            )
        }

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

@Composable
private fun Status(state: MeterState) {
    val snapshot = state.snapshot
    val correction = state.microphone?.correctionDb
    val (text, warning) = when {
        state.failed -> stringResource(R.string.error_microphone) to true
        state.running && snapshot?.muted == true -> stringResource(R.string.muted) to true
        state.running && snapshot?.clipping == true -> stringResource(R.string.clipping) to true
        state.microphone == null -> return
        correction == null -> stringResource(R.string.not_calibrated) to false
        else -> stringResource(R.string.calibrated, correction.signedDb()) to false
    }
    Text(
        text,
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
private fun <T> Choice(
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

@Composable
private fun Gauge(level: Double?, unit: String) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val label = MaterialTheme.colorScheme.onSurfaceVariant
    val color = levelColor(level ?: 0.0)
    val measurer = rememberTextMeasurer()
    val tickStyle = MaterialTheme.typography.labelSmall.copy(color = label)

    Box(Modifier.widthIn(max = 340.dp).fillMaxWidth().aspectRatio(1.4f), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 16.dp.toPx()
            val radius = size.width / 2 - stroke / 2
            val center = Offset(size.width / 2, radius + stroke / 2)
            val corner = Offset(center.x - radius, center.y - radius)
            val box = Size(radius * 2, radius * 2)
            val style = Stroke(stroke, cap = StrokeCap.Round)
            drawArc(track, 160f, 220f, false, corner, box, style = style)
            if (level != null) {
                val fraction = ((level - SCALE_MIN) / (SCALE_MAX - SCALE_MIN)).coerceIn(0.0, 1.0)
                drawArc(color, 160f, (220 * fraction).toFloat(), false, corner, box, style = style)
            }
            for (tick in 20..120 step 20) {
                val angle = Math.toRadians(160 + 220 * (tick - SCALE_MIN) / (SCALE_MAX - SCALE_MIN))
                val text = measurer.measure(tick.toString(), tickStyle)
                val r = radius - stroke / 2 - 16.dp.toPx()
                drawText(
                    text,
                    topLeft = Offset(
                        center.x + r * kotlin.math.cos(angle).toFloat() - text.size.width / 2,
                        center.y + r * kotlin.math.sin(angle).toFloat() - text.size.height / 2,
                    ),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                level?.db() ?: EMPTY,
                Modifier.testTag("level"),
                fontSize = 72.sp,
                lineHeight = 76.sp,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.displayLarge.tabular(),
                color = if (level == null) label else color,
                maxLines = 1,
            )
            Text(unit, style = MaterialTheme.typography.titleMedium, color = label)
        }
    }
}

/** Line of levels on a fixed 20-120 dB scale; [capacity] points fill the width. */
@Composable
fun Curve(values: List<Double>, capacity: Int, modifier: Modifier) {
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
        drawPath(path, line, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
    }
}
