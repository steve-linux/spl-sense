package io.github.stevelinux.splsense.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stevelinux.splsense.MeterState
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.SoundGenerator
import io.github.stevelinux.splsense.Speaker
import io.github.stevelinux.splsense.core.FrequencyCorrection
import io.github.stevelinux.splsense.core.GeneratorSettings
import io.github.stevelinux.splsense.core.Signal
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

private const val LOW_HZ = 20.0
private const val HIGH_HZ = 20000.0

@Composable
fun GeneratorTool(generator: SoundGenerator, state: MeterState) {
    val playing by generator.playing.collectAsStateWithLifecycle()
    var settings by remember { mutableStateOf(generator.settings) }
    var speaker by remember { mutableStateOf(generator.speaker) }
    fun change(new: GeneratorSettings) {
        settings = new.copy(levelDb = new.levelDb.coerceAtMost(new.signal.maxDb))
        generator.settings = settings
    }

    Panel(stringResource(R.string.gen_title)) {
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Chips(Signal.entries, settings.signal, {
                stringResource(
                    when (it) {
                        Signal.PINK -> R.string.gen_pink
                        Signal.WHITE -> R.string.gen_white
                        Signal.TONE -> R.string.gen_tone
                        Signal.SWEEP -> R.string.gen_sweep
                    },
                )
            }) { change(settings.copy(signal = it)) }
            Text(
                stringResource(
                    when (settings.signal) {
                        Signal.PINK -> R.string.gen_pink_help
                        Signal.WHITE -> R.string.gen_white_help
                        Signal.TONE -> R.string.gen_tone_help
                        Signal.SWEEP -> R.string.gen_sweep_help
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (settings.signal == Signal.TONE) {
                val label = stringResource(R.string.gen_frequency)
                Stat(label, String.format(Locale.getDefault(), "%.0f Hz", settings.toneHz))
                Slider(
                    value = (ln(settings.toneHz / LOW_HZ) / ln(HIGH_HZ / LOW_HZ)).toFloat(),
                    onValueChange = {
                        change(settings.copy(toneHz = rounded(LOW_HZ * (HIGH_HZ / LOW_HZ).pow(it.toDouble()))))
                    },
                    modifier = Modifier.semantics { contentDescription = label },
                )
                Chips(FrequencyCorrection.OCTAVES, settings.toneHz, {
                    FrequencyCorrection.OCTAVE_LABELS[FrequencyCorrection.OCTAVES.indexOf(it)]
                }) { change(settings.copy(toneHz = it)) }
            }

            val level = stringResource(R.string.gen_level)
            Stat(level, String.format(Locale.getDefault(), "%.0f dBFS", settings.levelDb))
            Slider(
                value = settings.levelDb.toFloat(),
                onValueChange = { change(settings.copy(levelDb = it.roundToInt().toDouble())) },
                valueRange = GeneratorSettings.MIN_DB.toFloat()..settings.signal.maxDb.toFloat(),
                modifier = Modifier.semantics { contentDescription = level },
            )
            Choice(Speaker.entries, speaker, {
                stringResource(
                    when (it) {
                        Speaker.LEFT -> R.string.gen_left
                        Speaker.BOTH -> R.string.gen_both
                        Speaker.RIGHT -> R.string.gen_right
                    },
                )
            }, { speaker = it; generator.speaker = it }, Modifier.fillMaxWidth())

            Button(
                { if (playing) generator.stop() else generator.start() },
                Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                Text(
                    stringResource(if (playing) R.string.gen_stop else R.string.gen_play),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            state.snapshot?.takeIf { state.running }?.let {
                Stat(stringResource(R.string.gen_measured), "${it.a.slow.current.db()} dBA")
            }
            Text(stringResource(R.string.gen_warning), color = MaterialTheme.colorScheme.error)
            Text(
                stringResource(R.string.gen_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Steps of about one percent, so the slider lands on readable values. */
private fun rounded(hz: Double): Double {
    val step = when {
        hz < 100 -> 1
        hz < 1000 -> 5
        hz < 10000 -> 50
        else -> 500
    }
    return (hz / step).roundToInt() * step.toDouble()
}
