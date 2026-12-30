package io.github.stevelinux.splsense.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.stevelinux.splsense.FrequencyProfile
import io.github.stevelinux.splsense.Microphone
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.core.FrequencyCorrection
import io.github.stevelinux.splsense.core.MicrophoneFile
import io.github.stevelinux.splsense.core.SpectrumAnalyzer
import io.github.stevelinux.splsense.core.SpectrumFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.roundToInt

private const val MAX_FILE_CHARS = 1_000_000

/** Response file and band corrections of the microphone in use. */
@Composable
fun FrequencyPanel(microphone: Microphone, spectrum: SpectrumFrame?, onChange: (FrequencyProfile) -> Unit) {
    val profile = microphone.frequency
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var invalid by remember { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val loaded = withContext(Dispatchers.IO) { read(context, uri) }
            invalid = loaded == null
            if (loaded != null) onChange(profile.copy(fileName = loaded.first, fileText = loaded.second))
        }
    }

    Panel(stringResource(R.string.freq_title)) {
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.freq_intro))
            if (profile.fileName == null) {
                OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }) {
                    Text(stringResource(R.string.freq_load))
                }
            } else {
                Text(stringResource(R.string.freq_loaded, profile.fileName), style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = { onChange(profile.copy(fileName = null, fileText = null)) }) {
                    Text(stringResource(R.string.freq_remove))
                }
            }
            if (invalid) Text(stringResource(R.string.freq_invalid), color = MaterialTheme.colorScheme.error)

            if (!editing) {
                TextButton(onClick = { editing = true }) {
                    Text(stringResource(if (profile.hasBands) R.string.bands_edit_active else R.string.bands_edit))
                }
            } else {
                Bands(profile, spectrum) {
                    onChange(profile.copy(bands = it))
                    editing = false
                }
            }
        }
    }
}

@Composable
private fun Bands(profile: FrequencyProfile, spectrum: SpectrumFrame?, onApply: (List<Double>) -> Unit) {
    var values by remember { mutableStateOf(profile.bands) }
    val thirds = values.size != FrequencyProfile.FLAT.size
    val levels = if (thirds) spectrum?.averageBands else spectrum?.averageOctaves()
    // What the running session already applies, on the bands being edited.
    val applied = FrequencyCorrection.convert(profile.bands, thirds)
    Text(stringResource(R.string.bands_help))
    val octaveLabel = stringResource(R.string.bands_octaves)
    val thirdLabel = stringResource(R.string.view_thirds)
    Choice(listOf(false, true), thirds, { if (it) thirdLabel else octaveLabel }, {
        values = FrequencyCorrection.convert(values, it)
    }, Modifier.fillMaxWidth())
    Row {
        Heading("Hz", 52)
        Heading(stringResource(R.string.bands_measured), 72)
        Text("", Modifier.weight(1f))
        Heading("dB", 52, TextAlign.End)
    }
    (if (thirds) SpectrumAnalyzer.LABELS else FrequencyCorrection.OCTAVE_LABELS).forEachIndexed { i, label ->
        val description = stringResource(R.string.bands_slider, label)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.width(52.dp))
            // Shows what the reading becomes, so the user can match the reference.
            Text(
                levels?.let { (it[i] + values[i] - applied[i]).db() } ?: "–",
                Modifier.width(72.dp),
                style = MaterialTheme.typography.bodyLarge.tabular(),
            )
            Slider(
                value = values[i].toFloat(),
                onValueChange = { new ->
                    values = values.toMutableList().also { it[i] = (new * 2).roundToInt() / 2.0 }
                },
                valueRange = -15f..15f,
                modifier = Modifier.weight(1f).semantics { contentDescription = description },
            )
            Text(
                values[i].signedDb(),
                Modifier.width(52.dp),
                textAlign = TextAlign.End,
                style = MaterialTheme.typography.bodyLarge.tabular(),
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = { onApply(values) }) { Text(stringResource(R.string.bands_apply)) }
        TextButton(onClick = { values = values.map { 0.0 } }) { Text(stringResource(R.string.bands_clear)) }
    }
}

@Composable
private fun Heading(text: String, width: Int, align: TextAlign = TextAlign.Start) = Text(
    text,
    Modifier.width(width.dp),
    textAlign = align,
    style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** File name and text, or null if it is not a microphone response. */
private fun read(context: Context, uri: Uri): Pair<String, String>? = try {
    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
        val buffer = CharArray(MAX_FILE_CHARS)
        var length = 0
        while (length < buffer.size) {
            val n = reader.read(buffer, length, buffer.size - length)
            if (n < 0) break
            length += n
        }
        String(buffer, 0, length)
    }
    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null }
    if (text == null || MicrophoneFile.parse(text) == null) null
    else (name ?: "file") to text
} catch (_: IOException) {
    null
} catch (_: SecurityException) {
    null
}
