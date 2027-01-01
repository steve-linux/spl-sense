package io.github.stevelinux.splsense.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.stevelinux.splsense.EventSettings
import io.github.stevelinux.splsense.MeterState
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.core.EventRule
import io.github.stevelinux.splsense.core.EventStatus
import io.github.stevelinux.splsense.core.LevelStep
import io.github.stevelinux.splsense.core.Weighting
import kotlin.math.roundToInt

private val WINDOWS = listOf(1, 5, 15, 30, 60)
private const val NEAR_DB = 3.0
private const val SPOT_SECONDS = 10
private const val MAX_AUDIENCE_DB = 30.0

/** The rolling average against the limit, always in sight while it is on. */
@Composable
fun EventCard(state: MeterState, settings: EventSettings) {
    val rule = settings.rule
    val status = state.event
    val here = rule.audienceDb == 0.0
    Panel(pluralStringResource(if (here) R.plurals.event_card else R.plurals.event_card_audience, rule.windowMinutes, rule.windowMinutes)) {
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                SteadyText(
                    "${status?.leq?.db() ?: EMPTY} dB${rule.weighting}", listOf("${100.0.db()} dB${rule.weighting}"),
                    style = MaterialTheme.typography.headlineMedium.tabular().copy(fontWeight = FontWeight.SemiBold),
                    color = status?.let { stepColor(it.step()) } ?: MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column {
                    Text(stringResource(R.string.event_limit_is, rule.limitDb))
                    SteadyText(
                        stringResource(R.string.event_margin, status?.marginDb?.signedDb() ?: EMPTY),
                        listOf(stringResource(R.string.event_margin, (-10.0).signedDb())),
                        style = MaterialTheme.typography.bodyLarge.tabular(),
                    )
                }
            }
            val longest = timeLeft(599)
            SteadyText(
                if (status == null) stringResource(R.string.event_idle) else forecast(status),
                listOf(
                    stringResource(R.string.event_over_in, longest), stringResource(R.string.event_back_in, longest),
                    stringResource(R.string.event_stays_over), stringResource(R.string.event_stays_under),
                ),
            )
            val window = rule.windowMinutes * 60
            val filling = stringResource(
                R.string.event_filling, duration(status?.filledSeconds ?: 0), duration(window),
            )
            SteadyText(
                if (status == null || status.filledSeconds < window) filling else stringResource(R.string.event_full, duration(window)),
                listOf(filling),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun EventStatus.step() = when {
    over -> LevelStep.HIGH
    marginDb <= NEAR_DB -> LevelStep.MEDIUM
    else -> LevelStep.LOW
}

@Composable
private fun forecast(status: EventStatus): String {
    val seconds = status.crossingSeconds
    return when {
        status.filledSeconds < 10 -> stringResource(R.string.event_wait)
        status.over && seconds != null -> stringResource(R.string.event_back_in, timeLeft(seconds))
        status.over -> stringResource(R.string.event_stays_over)
        seconds != null -> stringResource(R.string.event_over_in, timeLeft(seconds))
        else -> stringResource(R.string.event_stays_under)
    }
}

/** Limit, window and difference between the phone and the audience. */
@Composable
fun EventPanel(settings: EventSettings, state: MeterState, onChange: (EventSettings) -> Unit) {
    val rule = settings.rule
    fun change(rule: EventRule) = onChange(settings.copy(rule = rule))
    Panel(stringResource(R.string.event_title)) {
        Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SwitchRow(stringResource(R.string.event_enable), settings.enabled) { onChange(settings.copy(enabled = it)) }
            if (!settings.enabled) {
                Text(stringResource(R.string.event_intro), style = MaterialTheme.typography.bodyMedium)
                return@Column
            }
            Text(stringResource(R.string.event_window), style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WINDOWS.forEach {
                    FilterChip(it == rule.windowMinutes, { change(rule.copy(windowMinutes = it)) }, { Text("$it min") })
                }
            }
            Choice(
                listOf(Weighting.A, Weighting.C), rule.weighting, { "dB$it" },
                { change(rule.copy(weighting = it)) }, Modifier.fillMaxWidth(),
            )
            val limit = stringResource(R.string.event_limit, rule.limitDb, rule.weighting.name)
            Text(limit)
            Slider(
                value = rule.limitDb.toFloat(),
                onValueChange = { if (it.roundToInt() != rule.limitDb) change(rule.copy(limitDb = it.roundToInt())) },
                valueRange = 60f..120f,
                modifier = Modifier.semantics { contentDescription = limit },
            )
            Text(
                stringResource(R.string.event_colors),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AudienceCorrection(rule, state, ::change)
            Text(
                stringResource(R.string.event_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** LAeq and LCeq of one of the two places. */
private data class Spot(val laeq: Double, val lceq: Double)

@Composable
private fun AudienceCorrection(rule: EventRule, state: MeterState, onChange: (EventRule) -> Unit) {
    // Another microphone or calibration makes the first reading useless.
    var desk by remember(state.microphone) { mutableStateOf<Spot?>(null) }
    var from by remember(state.microphone) { mutableStateOf<Double?>(null) }
    val now = state.snapshot?.seconds
    val start = from

    LaunchedEffect(now, start, state.running) {
        if (start == null) return@LaunchedEffect
        if (!state.running || now == null || now < start) {
            from = null
            return@LaunchedEffect
        }
        if (now < start + SPOT_SECONDS) return@LaunchedEffect
        from = null
        val (laeq, lceq) = spotLevel(state.trace, start, SPOT_SECONDS) ?: return@LaunchedEffect
        val first = desk
        if (first == null) {
            desk = Spot(laeq, lceq)
        } else {
            fun difference(value: Double) = ((value * 10).roundToInt() / 10.0).coerceIn(-MAX_AUDIENCE_DB, MAX_AUDIENCE_DB)
            onChange(rule.copy(audienceA = difference(laeq - first.laeq), audienceC = difference(lceq - first.lceq)))
            desk = null
        }
    }

    Text(stringResource(R.string.audience_title), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
    Text(stringResource(R.string.audience_intro), style = MaterialTheme.typography.bodyMedium)
    for (weighting in listOf(Weighting.A, Weighting.C)) {
        val value = if (weighting == Weighting.C) rule.audienceC else rule.audienceA
        fun move(step: Double) {
            val next = ((value + step) * 10).roundToInt() / 10.0
            if (next < -MAX_AUDIENCE_DB || next > MAX_AUDIENCE_DB) return
            onChange(if (weighting == Weighting.C) rule.copy(audienceC = next) else rule.copy(audienceA = next))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${value.signedDb()} dB$weighting", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium.tabular())
            val lower = stringResource(R.string.cal_minus)
            val raise = stringResource(R.string.cal_plus)
            TextButton({ move(-0.5) }, Modifier.semantics { contentDescription = "$lower, dB$weighting" }) { Text("−${0.5.db()}") }
            TextButton({ move(0.5) }, Modifier.semantics { contentDescription = "$raise, dB$weighting" }) { Text("+${0.5.db()}") }
        }
    }
    TextButton(
        { onChange(rule.copy(audienceA = 0.0, audienceC = 0.0)) },
        enabled = rule.audienceA != 0.0 || rule.audienceC != 0.0,
    ) { Text(stringResource(R.string.audience_reset)) }
    when {
        !state.running || now == null -> Text(stringResource(R.string.audience_idle))
        start != null -> {
            Text(stringResource(R.string.audience_measuring, SPOT_SECONDS))
            LinearProgressIndicator({ ((now - start) / SPOT_SECONDS).toFloat().coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
            TextButton({ from = null }) { Text(stringResource(R.string.cancel)) }
        }
        else -> {
            desk?.let { Text(stringResource(R.string.audience_next, it.laeq.db(), it.lceq.db())) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ from = now }) {
                    Text(stringResource(if (desk == null) R.string.audience_desk else R.string.audience_there))
                }
                if (desk != null) TextButton({ desk = null }) { Text(stringResource(R.string.cancel)) }
            }
        }
    }
}
