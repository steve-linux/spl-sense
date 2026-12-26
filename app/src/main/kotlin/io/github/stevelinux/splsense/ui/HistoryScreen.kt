package io.github.stevelinux.splsense.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.SavedSession
import io.github.stevelinux.splsense.SessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.DateFormat
import java.util.Date

@Composable
fun HistoryScreen(store: SessionStore, running: Boolean) {
    var sessions by remember { mutableStateOf<List<SavedSession>?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var reporting by remember { mutableStateOf<SavedSession?>(null) }
    var deleting by remember { mutableStateOf<SavedSession?>(null) }
    LaunchedEffect(running, revision) {
        sessions = withContext(Dispatchers.IO) { store.list() }
    }

    val list = sessions ?: return
    if (list.isEmpty()) {
        Text(stringResource(R.string.history_empty), Modifier.padding(16.dp))
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(list, key = { it.file.name }) {
            SessionCard(it, store, onReport = { reporting = it }, onDelete = { deleting = it })
        }
    }

    reporting?.let { ReportDialog(it, store) { reporting = null } }
    deleting?.let { session ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_text)) },
            confirmButton = {
                TextButton(onClick = {
                    store.delete(session)
                    deleting = null
                    revision++
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** Asks for an optional note, then shares the PDF. */
@Composable
private fun ReportDialog(session: SavedSession, store: SessionStore, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var note by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.report_button)) },
        text = {
            Column {
                OutlinedTextField(
                    note, { note = it },
                    label = { Text(stringResource(R.string.report_note_hint)) },
                    maxLines = 4,
                )
                if (failed) Text(stringResource(R.string.report_error), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    val intent = withContext(Dispatchers.IO) {
                        try {
                            store.shareReport(session, note)
                        } catch (_: IOException) {
                            null
                        }
                    }
                    busy = false
                    failed = intent == null
                    if (intent != null) {
                        context.startActivity(intent)
                        onClose()
                    }
                }
            }) { Text(stringResource(R.string.report_create)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun SessionCard(session: SavedSession, store: SessionStore, onReport: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    val summary = session.summary
    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        .format(Date(summary.info.startedAtMillis))
    Panel(date) {
        Text(
            duration(summary.seconds) + " · " + stringResource(
                if (summary.info.calibrated) R.string.calibrated_tag else R.string.uncalibrated_tag,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Stat("LAeq", summary.laeq.db(), Modifier.weight(1f))
            Stat("LAFmax", summary.lafMax.db(), Modifier.weight(1f))
            Stat("LCpeak", summary.lcPeak.db(), Modifier.weight(1f))
        }
        Curve(
            summary.curve,
            capacity = summary.curve.size.coerceAtLeast(2),
            Modifier.fillMaxWidth().height(100.dp).padding(top = 12.dp),
        )
        Row {
            TextButton(onClick = onReport) { Text(stringResource(R.string.report_button)) }
            TextButton(onClick = { context.startActivity(store.shareCsv(session)) }) {
                Text(stringResource(R.string.share))
            }
            TextButton(onClick = onDelete) { Text(stringResource(R.string.delete)) }
        }
    }
}
