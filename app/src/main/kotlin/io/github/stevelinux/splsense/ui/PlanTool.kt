package io.github.stevelinux.splsense.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.stevelinux.splsense.Plan
import io.github.stevelinux.splsense.PlanStore
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.core.RoomSketch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Saved floor plans; the measuring happens in [PlanScreen]. */
@Composable
fun PlanTool(store: PlanStore, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var plans by remember { mutableStateOf<List<Plan>>(emptyList()) }
    var revision by remember { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<Plan?>(null) }
    LaunchedEffect(revision) { plans = withContext(Dispatchers.IO) { store.list() } }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val chosen = name.orEmpty().trim()
        name = null
        if (uri != null) scope.launch {
            val fallback = context.getString(R.string.plan_title)
            val plan = withContext(Dispatchers.IO) { store.create(chosen.ifEmpty { fallback }, uri) }
            if (plan != null) onOpen(plan.id)
            else Toast.makeText(context, R.string.plan_unreadable, Toast.LENGTH_LONG).show()
        }
    }

    Panel(stringResource(R.string.plan_title)) {
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.plan_intro))
            Button({ name = "" }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.plan_new)) }
        }
    }
    if (plans.isNotEmpty()) {
        Panel(stringResource(R.string.plan_saved)) {
            plans.forEach { plan ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onOpen(plan.id) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(plan.name)
                        Text(
                            pluralStringResource(R.plurals.plan_points, plan.points.size, plan.points.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton({ deleting = plan }) { Text(stringResource(R.string.delete)) }
                }
            }
        }
    }

    name?.let { typed ->
        AlertDialog(
            onDismissRequest = { name = null },
            title = { Text(stringResource(R.string.plan_new)) },
            text = {
                OutlinedTextField(
                    typed, { name = it }, label = { Text(stringResource(R.string.plan_name)) }, singleLine = true,
                )
            },
            confirmButton = {
                TextButton({
                    name = null
                    val plan = store.create(typed.trim().ifEmpty { context.getString(R.string.plan_title) }, RoomSketch())
                    if (plan != null) onOpen(plan.id)
                    else Toast.makeText(context, R.string.camera_save_error, Toast.LENGTH_LONG).show()
                }) { Text(stringResource(R.string.plan_draw)) }
            },
            dismissButton = {
                TextButton({ picker.launch(arrayOf("image/*")) }) { Text(stringResource(R.string.plan_choose)) }
            },
        )
    }
    deleting?.let { plan ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.plan_delete, plan.name)) },
            text = { Text(stringResource(R.string.delete_text)) },
            confirmButton = {
                TextButton({ store.delete(plan); deleting = null; revision++ }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton({ deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
