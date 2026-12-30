package io.github.stevelinux.splsense.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.stevelinux.splsense.LocationFinder
import io.github.stevelinux.splsense.MeterState
import io.github.stevelinux.splsense.R
import kotlin.math.roundToInt

/** Turns saving the position on; off unless the user asks for it. */
@Composable
fun LocationPanel(enabled: Boolean, state: MeterState, onChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    var refused by remember { mutableStateOf(false) }
    val request = rememberPlaceRequest { granted ->
        refused = !granted
        if (granted) onChange(true)
    }
    // The permission can be withdrawn in the system settings.
    val active = enabled && LocationFinder.isAllowed(context)

    Panel(stringResource(R.string.place_title)) {
        Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SwitchRow(stringResource(R.string.place_enable), active) {
                if (it) request() else onChange(false)
            }
            if (refused) Text(stringResource(R.string.place_refused), color = MaterialTheme.colorScheme.error)
            if (active && state.running) {
                Text(
                    state.place?.let { stringResource(R.string.place_found, it.accuracyMeters.roundToInt()) }
                        ?: stringResource(R.string.place_searching),
                )
            }
            Text(
                stringResource(R.string.place_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Asks for the permission if it is missing, and tells [onResult] whether it is there. */
@Composable
internal fun rememberPlaceRequest(onResult: (Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        onResult(result.values.any { it })
    }
    return { if (LocationFinder.isAllowed(context)) onResult(true) else launcher.launch(LocationFinder.PERMISSIONS) }
}
