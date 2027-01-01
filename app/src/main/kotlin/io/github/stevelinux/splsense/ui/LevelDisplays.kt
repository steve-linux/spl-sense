package io.github.stevelinux.splsense.ui

import androidx.annotation.StringRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.stevelinux.splsense.EventSettings
import io.github.stevelinux.splsense.MeterState
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.core.LevelScale
import io.github.stevelinux.splsense.core.LevelStep
import io.github.stevelinux.splsense.core.Speed
import io.github.stevelinux.splsense.core.WeightedLevels
import io.github.stevelinux.splsense.core.Weighting
import kotlin.math.cos
import kotlin.math.sin

/** Ways to show the live level on the measuring screen. */
enum class LevelDisplay(@param:StringRes val label: Int) {
    ARC(R.string.display_arc),
    NEEDLE(R.string.display_needle),
    LARGE(R.string.display_large),
    BARS(R.string.display_bars),
    TREND(R.string.display_trend),
    TABLE(R.string.display_table),
}

internal const val SCALE_MIN = 20.0
internal const val SCALE_MAX = 120.0
internal const val EMPTY = "–"

/** How long the instrument keeps a mark at the highest level it has shown. */
enum class PeakHold(val seconds: Int) {
    OFF(0), S1(1), S3(3), S5(5), S10(10),
    /** Until the user clears it. */
    FIXED(0);

    fun level(state: MeterState, weighting: Weighting, speed: Speed): Double? = when (this) {
        OFF -> null
        FIXED -> state.held?.get(weighting, speed)
        else -> {
            val now = state.trace.lastOrNull()?.seconds ?: return null
            state.trace.asReversed().asSequence().takeWhile { now - it.seconds < seconds }
                .maxOf { it[weighting][speed].current }
        }
    }
}

private fun fraction(db: Double) = ((db - SCALE_MIN) / (SCALE_MAX - SCALE_MIN)).coerceIn(0.0, 1.0).toFloat()

@Composable
fun LevelDisplayView(
    display: LevelDisplay, state: MeterState, weighting: Weighting, speed: Speed,
    peakHold: PeakHold = PeakHold.S3, onResetHold: () -> Unit = {}, event: EventSettings = EventSettings(),
) {
    // A limit in dBA says nothing about levels in dBC, and the other way round.
    fun scale(shown: Weighting) =
        if (event.enabled && shown == event.rule.weighting) LevelScale.of(event.rule) else LevelScale.HEARING
    val hold = peakHold.level(state, weighting, speed)
    val level = state.snapshot?.get(weighting)?.get(speed)?.current
    val unit = "dB$weighting"
    // The table grows with the font size; the drawn displays share one shape.
    if (display == LevelDisplay.TABLE) return Table(state)
    // The trend already shows a whole minute of maxima.
    val clearable = peakHold == PeakHold.FIXED && hold != null && display != LevelDisplay.TREND
    val tap = if (clearable) Modifier.clickable(onClickLabel = stringResource(R.string.hold_reset), onClick = onResetHold) else Modifier
    Box(Modifier.widthIn(max = 420.dp).fillMaxWidth().aspectRatio(1.4f).then(tap), Alignment.Center) {
        when (display) {
            LevelDisplay.ARC -> Arc(level, unit, hold, scale(weighting))
            LevelDisplay.NEEDLE -> Needle(level, unit, hold, scale(weighting))
            LevelDisplay.LARGE -> Large(level, unit, hold, scale(weighting))
            LevelDisplay.BARS -> Bars(state, speed, peakHold, ::scale)
            LevelDisplay.TREND -> Trend(state, weighting, speed, scale(weighting))
            LevelDisplay.TABLE -> Unit
        }
    }
}

@Composable
fun LevelDisplayPicker(selected: LevelDisplay, onSelect: (LevelDisplay) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LevelDisplay.entries.forEach {
            FilterChip(it == selected, { onSelect(it) }, { Text(stringResource(it.label)) })
        }
    }
}

/** Chooses how long the mark stays; also tells its value, which a mark alone does not. */
@Composable
fun PeakHoldPicker(
    selected: PeakHold, onSelect: (PeakHold) -> Unit, held: Double?, unit: String, onReset: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    @Composable
    fun name(hold: PeakHold) = when (hold) {
        PeakHold.OFF -> stringResource(R.string.hold_off)
        PeakHold.FIXED -> stringResource(R.string.hold_fixed)
        else -> "${hold.seconds} s"
    }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            FilterChip(
                selected != PeakHold.OFF, { open = true },
                { Text(stringResource(R.string.hold_title) + ": " + name(selected)) },
            )
            DropdownMenu(open, { open = false }) {
                PeakHold.entries.forEach {
                    DropdownMenuItem({ Text(name(it)) }, { open = false; onSelect(it) })
                }
            }
        }
        if (selected != PeakHold.OFF) Text("${held?.db() ?: EMPTY} $unit", style = MaterialTheme.typography.titleMedium.tabular())
        if (selected == PeakHold.FIXED) {
            TextButton(onReset, enabled = held != null) { Text(stringResource(R.string.hold_reset)) }
        }
    }
}

/** The reading as text, sized to the display and not to the font setting: it is huge already. */
@Composable
private fun Reading(level: Double?, size: Dp, color: Color, modifier: Modifier = Modifier) {
    val fontSize = with(LocalDensity.current) { size.toSp() }
    Text(
        level?.db() ?: EMPTY,
        modifier.testTag("level"),
        style = TextStyle(fontSize = fontSize, lineHeight = fontSize * 1.05f, fontWeight = FontWeight.SemiBold).tabular(),
        color = color,
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
private fun animatedFraction(level: Double?): Float {
    // The meter updates ten times a second; glide between two readings.
    val value by animateFloatAsState(
        if (level == null) 0f else fraction(level), tween(100, easing = LinearEasing), label = "level",
    )
    return value
}

@Composable
private fun readingColor(level: Double?, scale: LevelScale) =
    if (level == null) MaterialTheme.colorScheme.onSurfaceVariant else levelColor(level, scale)

@Composable
private fun Arc(level: Double?, unit: String, hold: Double?, scale: LevelScale) {
    val ink = MaterialTheme.colorScheme.onSurface
    val track = MaterialTheme.colorScheme.surfaceVariant
    val label = MaterialTheme.colorScheme.onSurfaceVariant
    val color = readingColor(level, scale)
    val value = animatedFraction(level)
    val measurer = rememberTextMeasurer()
    val tickStyle = MaterialTheme.typography.labelSmall.copy(color = label)
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 16.dp.toPx()
            val radius = minOf(size.width / 2, size.height / 1.36f) - stroke / 2
            val center = Offset(size.width / 2, radius + stroke / 2)
            val corner = Offset(center.x - radius, center.y - radius)
            val box = Size(radius * 2, radius * 2)
            val style = Stroke(stroke, cap = StrokeCap.Round)
            drawArc(track, 160f, 220f, false, corner, box, style = style)
            if (level != null) drawArc(color, 160f, 220 * value, false, corner, box, style = style)
            if (hold != null) {
                val angle = Math.toRadians(160.0 + 220 * fraction(hold))
                fun at(r: Float) = Offset(center.x + r * cos(angle).toFloat(), center.y + r * sin(angle).toFloat())
                drawLine(ink, at(radius - stroke / 2 - 4.dp.toPx()), at(radius + stroke / 2), 3.dp.toPx(), StrokeCap.Round)
            }
            for (tick in 20..120 step 20) {
                val angle = Math.toRadians(160.0 + 220 * fraction(tick.toDouble()))
                val text = measurer.measure(tick.toString(), tickStyle)
                val r = radius - stroke / 2 - 16.dp.toPx()
                drawText(
                    text,
                    topLeft = Offset(
                        center.x + r * cos(angle).toFloat() - text.size.width / 2,
                        center.y + r * sin(angle).toFloat() - text.size.height / 2,
                    ),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Reading(level, this@BoxWithConstraints.maxWidth * 0.2f, color)
            Text(unit, style = MaterialTheme.typography.titleMedium, color = label)
        }
    }
}

/** Analogue instrument: a needle over a graduated fan. */
@Composable
private fun Needle(level: Double?, unit: String, hold: Double?, scale: LevelScale) {
    val mark = MaterialTheme.colorScheme.error
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val low = stepColor(LevelStep.LOW)
    val middle = stepColor(LevelStep.MEDIUM)
    val high = stepColor(LevelStep.HIGH)
    val value = animatedFraction(level)
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelMedium.copy(color = muted)
    BoxWithConstraints(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(16.dp)),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.width * 0.5f
            val pivot = Offset(size.width / 2, size.height * 0.86f)
            fun at(fraction: Float, r: Float): Offset {
                val angle = Math.toRadians(-150.0 + 120 * fraction)
                return Offset(pivot.x + r * cos(angle).toFloat(), pivot.y + r * sin(angle).toFloat())
            }
            fun zone(from: Double, to: Double, color: Color) = drawArc(
                color, -150f + 120 * fraction(from), 120 * (fraction(to) - fraction(from)), false,
                Offset(pivot.x - radius, pivot.y - radius), Size(radius * 2, radius * 2),
                style = Stroke(5.dp.toPx()),
            )
            val medium = scale.mediumDb.coerceIn(SCALE_MIN, SCALE_MAX)
            val top = scale.highDb.coerceIn(SCALE_MIN, SCALE_MAX)
            zone(SCALE_MIN, medium, low)
            zone(medium, top, middle)
            zone(top, SCALE_MAX, high)
            for (tick in 20..120 step 2) {
                val f = fraction(tick.toDouble())
                val length = when {
                    tick % 20 == 0 -> 16.dp
                    tick % 10 == 0 -> 12.dp
                    else -> 6.dp
                }.toPx()
                val outer = radius - 6.dp.toPx()
                drawLine(if (tick % 10 == 0) ink else muted, at(f, outer), at(f, outer - length), 1.5.dp.toPx())
                if (tick % 20 == 0) {
                    val text = measurer.measure(tick.toString(), style)
                    val spot = at(f, outer - 30.dp.toPx())
                    drawText(text, topLeft = Offset(spot.x - text.size.width / 2, spot.y - text.size.height / 2))
                }
            }
            // A second, short needle, as on instruments with a maximum pointer.
            if (hold != null) {
                drawLine(mark, at(fraction(hold), radius * 0.72f), at(fraction(hold), radius + 4.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
            }
            if (level != null) {
                drawLine(ink, at(value, radius * 0.36f), at(value, radius - 8.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Reading(level, this@BoxWithConstraints.maxWidth * 0.12f, readingColor(level, scale), Modifier.alignByBaseline())
            Text(unit, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleMedium, color = muted)
        }
    }
}

/** Figures as large as possible on the colour of the level, readable across a room. */
@Composable
private fun Large(level: Double?, unit: String, hold: Double?, scale: LevelScale) {
    val fill = if (level == null) MaterialTheme.colorScheme.surfaceVariant else levelColor(level, scale)
    val content = when {
        level == null -> MaterialTheme.colorScheme.onSurfaceVariant
        fill.luminance() > 0.3f -> Color(0xFF0A1214)
        else -> Color.White
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(fill, RoundedCornerShape(16.dp)), Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Reading(level, this@BoxWithConstraints.maxWidth * 0.36f, content)
            Text(unit, style = MaterialTheme.typography.headlineSmall, color = content)
            if (hold != null) {
                Text("Max ${hold.db()}", style = MaterialTheme.typography.headlineSmall.tabular(), color = content)
            }
        }
    }
}

/** A, C and Z side by side as segmented bars; the line marks the highest recent level. */
@Composable
private fun Bars(state: MeterState, speed: Speed, peakHold: PeakHold, scales: (Weighting) -> LevelScale) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val low = stepColor(LevelStep.LOW)
    val middle = stepColor(LevelStep.MEDIUM)
    val high = stepColor(LevelStep.HIGH)
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Weighting.entries.forEach { weighting ->
            val level = state.snapshot?.get(weighting)?.get(speed)?.current
            val value = animatedFraction(level)
            val scale = scales(weighting)
            val hold = peakHold.level(state, weighting, speed)?.let(::fraction)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.weight(1f).fillMaxWidth()) {
                    // Every bar carries its scale: no eye travel to a distant axis.
                    val left = 26.dp.toPx()
                    val segments = 40
                    val step = size.height / segments
                    for (i in 0 until segments) {
                        val from = i / segments.toFloat()
                        val db = SCALE_MIN + (SCALE_MAX - SCALE_MIN) * from
                        val color = if (level == null || from >= value) track
                        else if (db < scale.mediumDb) low else if (db < scale.highDb) middle else high
                        drawRoundRect(
                            color,
                            Offset(left, size.height - (i + 1) * step + 1.dp.toPx()),
                            Size(size.width - left, step - 2.dp.toPx()),
                            CornerRadius(1.5.dp.toPx()),
                        )
                    }
                    for (tick in 40..100 step 20) {
                        val text = measurer.measure(tick.toString(), style)
                        val y = size.height * (1 - fraction(tick.toDouble()))
                        drawText(text, topLeft = Offset(left - 6.dp.toPx() - text.size.width, y - text.size.height / 2))
                    }
                    if (hold != null) {
                        val y = size.height * (1 - hold)
                        drawLine(ink, Offset(left, y), Offset(size.width, y), 2.dp.toPx())
                    }
                }
                Text(
                    level?.db() ?: EMPTY,
                    Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.titleLarge.tabular(),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Text("dB$weighting", style = MaterialTheme.typography.labelMedium, color = style.color)
            }
        }
    }
}

/** Last minute as coloured columns, with the Leq of the session as a dashed line. */
@Composable
private fun Trend(state: MeterState, weighting: Weighting, speed: Speed, scale: LevelScale) {
    val levels = state.snapshot?.get(weighting)
    val level = levels?.get(speed)?.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val grid = MaterialTheme.colorScheme.outlineVariant
    val low = stepColor(LevelStep.LOW)
    val middle = stepColor(LevelStep.MEDIUM)
    val high = stepColor(LevelStep.HIGH)
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = muted)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val reading = maxWidth * 0.14f
        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Reading(level, reading, readingColor(level, scale), Modifier.alignByBaseline())
                Text("dB$weighting", Modifier.alignByBaseline(), style = MaterialTheme.typography.titleMedium, color = muted)
                Text(
                    "- - Leq ${levels?.leq?.db() ?: EMPTY}",
                    Modifier.weight(1f).alignByBaseline(),
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }
            Canvas(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
                val left = 28.dp.toPx()
                fun y(db: Double) = size.height * (1 - fraction(db))
                for (tick in 40..100 step 20) {
                    val text = measurer.measure(tick.toString(), style)
                    drawText(text, topLeft = Offset(0f, y(tick.toDouble()) - text.size.height / 2))
                    drawLine(grid, Offset(left, y(tick.toDouble())), Offset(size.width, y(tick.toDouble())), 1.dp.toPx())
                }
                // Two columns a second, each at the highest of its five readings. Cutting at
                // fixed times keeps the finished columns still while new ones arrive.
                val columns = state.trace
                    .groupBy { (it.seconds * 2).toInt() }
                    .map { (_, group) -> group.maxOf { it[weighting][speed].current } }
                    .takeLast(120)
                val slot = (size.width - left) / 120
                columns.forEachIndexed { i, db ->
                    drawRect(
                        if (db < scale.mediumDb) low else if (db < scale.highDb) middle else high,
                        Offset(size.width - (columns.size - i) * slot, y(db)),
                        Size(slot * 0.75f, size.height - y(db)),
                    )
                }
                levels?.let {
                    drawLine(
                        ink, Offset(left, y(it.leq)), Offset(size.width, y(it.leq)), 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
                    )
                }
            }
        }
    }
}

/** Every broadband quantity for the three weightings at once, like a laboratory meter. */
@Composable
private fun Table(state: MeterState) {
    val rows = listOf<Pair<String, (WeightedLevels) -> Double>>(
        stringResource(R.string.fast) to { it.fast.current },
        stringResource(R.string.slow) to { it.slow.current },
        "Leq" to { it.leq },
        "F max" to { it.fast.max },
        "F min" to { it.fast.min },
        "S max" to { it.slow.max },
        "S min" to { it.slow.min },
    )
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.widthIn(max = 420.dp).fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row {
            Text("", Modifier.weight(1.2f))
            Weighting.entries.forEach {
                Text("dB$it", Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelLarge, color = muted)
            }
        }
        rows.forEach { (label, value) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1.2f), style = MaterialTheme.typography.bodyMedium, color = muted, maxLines = 1)
                Weighting.entries.forEach { weighting ->
                    Text(
                        state.snapshot?.get(weighting)?.let(value)?.db() ?: EMPTY,
                        Modifier.weight(1f),
                        textAlign = TextAlign.End,
                        style = MaterialTheme.typography.titleMedium.tabular(),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
