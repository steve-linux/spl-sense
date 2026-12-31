package io.github.stevelinux.splsense.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import io.github.stevelinux.splsense.SessionPhoto
import io.github.stevelinux.splsense.SessionStore
import io.github.stevelinux.splsense.core.DayScheme
import io.github.stevelinux.splsense.core.Place
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(store: SessionStore, running: Boolean, scheme: DayScheme) {
    var sessions by remember { mutableStateOf<List<SavedSession>?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var reporting by remember { mutableStateOf<SavedSession?>(null) }
    var deleting by remember { mutableStateOf<SavedSession?>(null) }
    // Picked for a comparison: first one session, then the other.
    var first by remember { mutableStateOf<SavedSession?>(null) }
    var second by remember { mutableStateOf<SavedSession?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(running, revision) {
        sessions = withContext(Dispatchers.IO) { store.list() }
    }

    val list = sessions ?: return
    if (list.isEmpty()) {
        Text(stringResource(R.string.history_empty), Modifier.padding(16.dp))
        return
    }
    val a = first
    val b = second
    if (a != null && b != null) {
        val (before, after) = listOf(a, b).sortedBy { it.summary.info.startedAtMillis }
        return CompareScreen(before.summary, after.summary) { first = null; second = null }
    }
    BackHandler(a != null) { first = null }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (a == null && list.any { it.summary.place != null }) item { PlacesExport(list, store) }
        if (a != null) item {
            Panel(stringResource(R.string.compare_pick)) {
                TextButton({ first = null }) { Text(stringResource(R.string.cancel)) }
            }
        }
        items(list.filter { it.file != a?.file }, key = { it.file.name }) {
            SessionCard(
                it, store, scheme,
                onCompare = when {
                    a != null -> ({ second = it })
                    list.size > 1 -> ({ first = it })
                    else -> null
                },
                picking = a != null, onReport = { reporting = it }, onDelete = { deleting = it },
                onRemovePhoto = { photo ->
                    scope.launch {
                        withContext(Dispatchers.IO) { store.removePhoto(it, photo) }
                        revision++
                    }
                },
            )
        }
    }

    reporting?.let { ReportDialog(it, store, scheme) { reporting = null } }
    deleting?.let { session ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_title)) },
            text = {
                val photos = if (session.photos.isEmpty()) "" else " " + stringResource(R.string.delete_photos)
                Text(stringResource(R.string.delete_text) + photos)
            },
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
private fun ReportDialog(session: SavedSession, store: SessionStore, scheme: DayScheme, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var note by rememberSaveable { mutableStateOf("") }
    var photos by rememberSaveable { mutableStateOf(true) }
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
                if (session.photos.isNotEmpty()) {
                    SwitchRow(stringResource(R.string.report_photos), photos) { photos = it }
                }
                if (failed) Text(stringResource(R.string.report_error), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    val intent = withContext(Dispatchers.IO) {
                        try {
                            store.shareReport(session, note, scheme, photos)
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
private fun SessionCard(
    session: SavedSession, store: SessionStore, scheme: DayScheme,
    onCompare: (() -> Unit)?, picking: Boolean, onReport: () -> Unit, onDelete: () -> Unit,
    onRemovePhoto: (SessionPhoto) -> Unit,
) {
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
            marks = summary.markers.map { it.second / summary.seconds.toFloat() },
            photos = session.photos.map { it.second / summary.seconds.toFloat() },
        )
        if (session.photos.isNotEmpty()) {
            Column(Modifier.padding(top = 12.dp)) { PhotoStrip(session, store, onRemovePhoto) }
        }
        if (summary.markers.isNotEmpty()) {
            Column(Modifier.padding(top = 8.dp)) { MarkerList(summary.markers) }
        }
        if (summary.isLong) {
            Column(Modifier.padding(top = 12.dp)) { DayLevelsTable(summary.hourly.levels(scheme), scheme) }
        }
        if (picking) {
            Button({ onCompare?.invoke() }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.compare_with_this)) }
            return@Panel
        }
        FlowRow {
            if (onCompare != null) TextButton(onCompare) { Text(stringResource(R.string.compare_button)) }
            summary.place?.let { place ->
                TextButton({ openMap(context, place, "${summary.laeq.db()} dBA") }) { Text(stringResource(R.string.place_open)) }
            }
            TextButton(onClick = onReport) { Text(stringResource(R.string.report_button)) }
            TextButton(onClick = { context.startActivity(store.shareCsv(session)) }) {
                Text(stringResource(R.string.share))
            }
            TextButton(onClick = onDelete) { Text(stringResource(R.string.delete)) }
        }
    }
}

@Composable
private fun PlacesExport(sessions: List<SavedSession>, store: SessionStore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    OutlinedButton({
        scope.launch {
            val intent = withContext(Dispatchers.IO) {
                try {
                    store.sharePlaces(sessions)
                } catch (_: IOException) {
                    null
                }
            }
            if (intent != null) context.startActivity(intent)
            else Toast.makeText(context, R.string.export_error, Toast.LENGTH_LONG).show()
        }
    }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.place_export)) }
}

/** Shows the point in whichever map app is installed. */
private fun openMap(context: Context, place: Place, label: String) {
    val at = String.format(Locale.ROOT, "%.6f,%.6f", place.latitude, place.longitude)
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$at?q=$at(${Uri.encode(label)})")))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.place_no_map, Toast.LENGTH_LONG).show()
    }
}
