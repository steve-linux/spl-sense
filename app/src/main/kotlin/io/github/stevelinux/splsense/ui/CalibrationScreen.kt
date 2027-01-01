package io.github.stevelinux.splsense.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stevelinux.splsense.MeterEngine
import io.github.stevelinux.splsense.MeterState
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.core.Calibration
import io.github.stevelinux.splsense.core.Weighting
import kotlin.math.abs

private const val LARGE_CORRECTION_DB = 25

@Composable
fun CalibrationScreen(
    state: MeterState,
    weighting: Weighting,
    meter: MeterEngine,
    initialInput: String?,
    onToggle: () -> Unit,
    onAuto: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.cal_intro))

        InputPicker(meter, initialInput)

        val microphone = state.microphone.takeIf { state.running }
        if (microphone == null) {
            Text(stringResource(R.string.cal_mic_idle))
            StartStopButton(state.running, onToggle)
        } else {
            val correction = microphone.correctionDb
            Panel(stringResource(R.string.cal_mic_in_use)) {
                val name = microphone.externalName ?: stringResource(R.string.builtin_mic)
                val source = stringResource(
                    if (microphone.unprocessed) R.string.source_unprocessed else R.string.source_voice,
                )
                Text("$name, $source", Modifier.padding(top = 8.dp))
                Text(
                    if (correction == null) stringResource(R.string.not_calibrated)
                    else stringResource(R.string.calibrated, correction.signedDb()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Panel(stringResource(R.string.auto_title)) {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.auto_intro))
                    Button(onAuto) { Text(stringResource(R.string.auto_open)) }
                }
            }
            Comparison(state, weighting, correction ?: 0.0, meter)
            FrequencyPanel(microphone, state.spectrum, meter::setFrequencyProfile)
            Panel(stringResource(R.string.cal_manual)) {
                val lower = stringResource(R.string.cal_minus)
                val raise = stringResource(R.string.cal_plus)
                Row(
                    Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = { meter.setCorrection((correction ?: 0.0) - 0.5) },
                        Modifier.semantics { contentDescription = lower },
                    ) { Text("−${0.5.db()}") }
                    Text(
                        (correction ?: 0.0).signedDb() + " dB",
                        style = MaterialTheme.typography.titleMedium.tabular(),
                    )
                    OutlinedButton(
                        onClick = { meter.setCorrection((correction ?: 0.0) + 0.5) },
                        Modifier.semantics { contentDescription = raise },
                    ) { Text("+${0.5.db()}") }
                }
                if (correction != null) {
                    TextButton(onClick = { meter.setCorrection(null) }) {
                        Text(stringResource(R.string.cal_reset))
                    }
                }
                Note(stringResource(R.string.cal_restart_note))
            }
        }
        Note(stringResource(R.string.disclaimer))
    }
}

@Composable
private fun InputPicker(meter: MeterEngine, initialInput: String?) {
    val inputs by meter.inputs.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf(initialInput) }
    // An unplugged choice falls back to the system default until it returns.
    val effective = selected?.takeIf { key -> inputs.any { it.key == key } }
    val options = listOf<Pair<String?, String>>(null to stringResource(R.string.input_auto)) +
        inputs.map { it.key to (it.name ?: stringResource(R.string.builtin_mic)) }

    Panel(stringResource(R.string.cal_mic)) {
        Column(Modifier.padding(top = 8.dp).selectableGroup()) {
            options.forEach { (key, label) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(selected = key == effective, role = Role.RadioButton) {
                            selected = key
                            meter.selectInput(key)
                        },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = key == effective, onClick = null)
                    Text(label)
                }
            }
        }
        Note(stringResource(R.string.cal_each_mic))
    }
}

@Composable
private fun Comparison(state: MeterState, weighting: Weighting, correction: Double, meter: MeterEngine) {
    var input by rememberSaveable { mutableStateOf("94") }
    val reference = input.replace(',', '.').toDoubleOrNull()?.takeIf { it in 30.0..130.0 }
    val progress = state.captureProgress
    Panel(stringResource(R.string.cal_by_hand)) {
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.cal_step1))
            Text(stringResource(R.string.cal_step2))
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text(stringResource(R.string.cal_reference, "dB$weighting")) },
                isError = reference == null,
                supportingText = if (reference == null) {
                    { Text(stringResource(R.string.cal_invalid)) }
                } else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(R.string.cal_step3))
            Button(
                onClick = { meter.capture(weighting) },
                enabled = reference != null && progress == null,
            ) { Text(stringResource(R.string.cal_measure)) }
            if (progress != null) LinearProgressIndicator({ progress }, Modifier.fillMaxWidth())

            val reading = state.captureResult
            if (reading != null && reference != null) {
                val corrected = Calibration.correctedOffset(correction, reading.levelDb, reference)
                Text(
                    stringResource(R.string.cal_result, reading.levelDb.db(), corrected.signedDb()),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (!reading.stable) Warning(stringResource(R.string.cal_unstable, reading.spreadDb.db()))
                if (abs(corrected) > LARGE_CORRECTION_DB) Warning(stringResource(R.string.cal_large))
                Button(onClick = { meter.setCorrection(corrected) }) {
                    Text(stringResource(R.string.cal_apply))
                }
            }
        }
    }
}

@Composable
private fun Warning(text: String) = Text(text, color = MaterialTheme.colorScheme.error)

@Composable
private fun Note(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)
