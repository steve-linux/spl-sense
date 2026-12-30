package io.github.stevelinux.splsense.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.stevelinux.splsense.MeterState
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.core.Marker

/** Notes tied to a moment of the running session. */
@Composable
fun MarkerPanel(state: MeterState, onMark: (Marker) -> Unit) {
    var second by rememberSaveable { mutableStateOf<Int?>(null) }
    val now = state.snapshot?.seconds?.toInt()
    Panel(stringResource(R.string.marker_title)) {
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.markers.isEmpty()) Text(stringResource(R.string.marker_intro))
            else MarkerList(state.markers)
            // The moment counts, not the time it takes to type.
            OutlinedButton({ second = now }, Modifier.fillMaxWidth(), enabled = state.running && now != null) {
                Text(stringResource(R.string.marker_add))
            }
        }
    }

    second?.let { at ->
        var text by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { second = null },
            title = { Text(stringResource(R.string.marker_at, duration(at))) },
            text = {
                OutlinedTextField(
                    text, { text = it },
                    label = { Text(stringResource(R.string.marker_hint)) },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton({ onMark(Marker(at, text.trim())); second = null }) { Text(stringResource(R.string.marker_save)) }
            },
            dismissButton = { TextButton({ second = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Numbered like the lines on the curve. */
@Composable
fun MarkerList(markers: List<Marker>) {
    markers.forEachIndexed { i, marker ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${i + 1}", Modifier.widthIn(min = 20.dp), color = MaterialTheme.colorScheme.primary)
            Text(duration(marker.second), style = MaterialTheme.typography.bodyLarge.tabular())
            Text(marker.text, Modifier.weight(1f))
        }
    }
}
