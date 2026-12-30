package io.github.stevelinux.splsense.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.stevelinux.splsense.AlertSettings
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.core.AlertStatus
import kotlin.math.roundToInt

private val HOLD_SECONDS = listOf(1, 5, 30)

@Composable
fun AlertPanel(settings: AlertSettings, status: AlertStatus?, onChange: (AlertSettings) -> Unit) {
    Panel(stringResource(R.string.alert_title)) {
        Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SwitchRow(stringResource(R.string.alert_enable, settings.rule.thresholdDb), settings.enabled) {
                onChange(settings.copy(enabled = it))
            }
            if (!settings.enabled) return@Column

            val description = stringResource(R.string.alert_threshold)
            Slider(
                value = settings.rule.thresholdDb.toFloat(),
                onValueChange = {
                    val threshold = it.roundToInt()
                    if (threshold != settings.rule.thresholdDb) {
                        onChange(settings.copy(rule = settings.rule.copy(thresholdDb = threshold)))
                    }
                },
                valueRange = 40f..120f,
                modifier = Modifier.semantics { contentDescription = description },
            )
            Text(stringResource(R.string.alert_hold), style = MaterialTheme.typography.bodyMedium)
            Choice(
                HOLD_SECONDS, settings.rule.holdSeconds, { "$it s" },
                { onChange(settings.copy(rule = settings.rule.copy(holdSeconds = it))) },
                Modifier.fillMaxWidth(),
            )
            SwitchRow(stringResource(R.string.alert_vibrate), settings.vibrate) {
                onChange(settings.copy(vibrate = it))
            }
            Row(Modifier.fillMaxWidth()) {
                Stat(stringResource(R.string.alert_events), status?.events?.toString() ?: EMPTY, Modifier.weight(1f))
                Stat(stringResource(R.string.alert_time), status?.let { duration(it.secondsAbove) } ?: EMPTY, Modifier.weight(1f))
            }
            Text(
                stringResource(R.string.alert_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked, onCheckedChange = null)
    }
}
