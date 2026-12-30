package io.github.stevelinux.splsense.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings as SystemSettings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.stevelinux.splsense.MeterState
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.Settings
import io.github.stevelinux.splsense.core.DayLevels
import io.github.stevelinux.splsense.core.DayScheme
import io.github.stevelinux.splsense.core.PeriodLevel
import java.util.Locale

private val STOP_HOURS = listOf(0, 1, 8, 24, 168)

@Composable
fun MonitorTool(settings: Settings, state: MeterState, onToggle: () -> Unit) {
    val context = LocalContext.current
    var scheme by remember { mutableStateOf(settings.dayScheme) }
    var stop by remember { mutableStateOf(settings.autoStopHours) }

    Panel(stringResource(R.string.monitor_title)) {
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.monitor_intro))
            Text(stringResource(R.string.monitor_stop_after), style = MaterialTheme.typography.bodyMedium)
            // Chips move to a second line instead of cutting their text.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                STOP_HOURS.forEach {
                    val label = when (it) {
                        0 -> stringResource(R.string.monitor_never)
                        168 -> stringResource(R.string.monitor_week)
                        else -> "$it h"
                    }
                    FilterChip(it == stop, { stop = it; settings.autoStopHours = it }, { Text(label) })
                }
            }
            StartStopButton(state.running, onToggle)
            state.snapshot?.takeIf { state.running }?.let {
                Text(stringResource(R.string.monitor_elapsed, duration(it.seconds.toInt())))
            }
        }
    }

    Panel(stringResource(R.string.monitor_levels)) {
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Chips(DayScheme.entries, scheme, {
                stringResource(if (it == DayScheme.ITALY) R.string.scheme_italy else R.string.scheme_eu)
            }) { scheme = it; settings.dayScheme = it }
            val hourly = state.hourly
            if (hourly == null) {
                Text(stringResource(R.string.monitor_empty))
            } else {
                DayLevelsTable(hourly[scheme], scheme)
                HourBars(hourly.hours, Modifier.fillMaxWidth().height(160.dp))
            }
            Text(
                stringResource(R.string.monitor_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    Panel(stringResource(R.string.monitor_prepare)) {
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.monitor_prepare_text))
            OutlinedButton({
                try {
                    context.startActivity(Intent(SystemSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                } catch (_: ActivityNotFoundException) {
                    context.startActivity(Intent(SystemSettings.ACTION_SETTINGS))
                }
            }) { Text(stringResource(R.string.monitor_battery)) }
        }
    }
}

@Composable
fun DayLevelsTable(levels: DayLevels, scheme: DayScheme) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Lden " + (levels.lden?.db() ?: EMPTY),
            style = MaterialTheme.typography.headlineMedium.tabular(),
            fontWeight = FontWeight.SemiBold,
        )
        PeriodRow(stringResource(R.string.period_day), scheme.day, scheme.evening, levels.day)
        PeriodRow(stringResource(R.string.period_evening), scheme.evening, scheme.night, levels.evening)
        PeriodRow(stringResource(R.string.period_night), scheme.night, scheme.day, levels.night)
        if (!levels.complete) {
            Text(
                stringResource(R.string.monitor_partial),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PeriodRow(name: String, from: Int, to: Int, level: PeriodLevel) {
    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(name)
            Text(
                String.format(Locale.ROOT, "%02d-%02d", from, to) + " · " + stringResource(
                    R.string.monitor_coverage,
                    duration(level.measuredSeconds.coerceAtMost(level.totalSeconds)), level.totalSeconds / 3600,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(level.db?.let { "${it.db()} dBA" } ?: EMPTY, style = MaterialTheme.typography.titleMedium.tabular())
    }
}

/** LAeq of every hour of the day, midnight on the left. */
@Composable
private fun HourBars(hours: List<Double?>, modifier: Modifier) {
    val bar = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    Canvas(modifier) {
        val left = 28.dp.toPx()
        val bottom = size.height - 18.dp.toPx()
        fun y(db: Double) = (bottom * (1 - (db.coerceIn(20.0, 100.0) - 20) / 80)).toFloat()
        for (tick in 40..80 step 20) {
            val text = measurer.measure(tick.toString(), style)
            drawText(text, topLeft = Offset(0f, y(tick.toDouble()) - text.size.height / 2))
            drawLine(grid, Offset(left, y(tick.toDouble())), Offset(size.width, y(tick.toDouble())), 1.dp.toPx())
        }
        val slot = (size.width - left) / 24
        hours.forEachIndexed { hour, db ->
            if (db != null) {
                drawRect(bar, Offset(left + hour * slot + slot * 0.1f, y(db)), Size(slot * 0.8f, bottom - y(db)))
            }
            if (hour % 6 == 0) {
                drawText(measurer.measure(String.format(Locale.ROOT, "%02d", hour), style), topLeft = Offset(left + hour * slot, bottom + 2.dp.toPx()))
            }
        }
    }
}
