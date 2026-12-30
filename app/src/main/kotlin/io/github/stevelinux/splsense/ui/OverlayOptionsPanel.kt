package io.github.stevelinux.splsense.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import io.github.stevelinux.splsense.AlertSettings
import io.github.stevelinux.splsense.LocationFinder
import io.github.stevelinux.splsense.MeterState
import io.github.stevelinux.splsense.OverlayChart
import io.github.stevelinux.splsense.OverlayItem
import io.github.stevelinux.splsense.OverlayOptions
import io.github.stevelinux.splsense.OverlayText
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.core.SpectrumAnalyzer
import io.github.stevelinux.splsense.core.Speed
import io.github.stevelinux.splsense.core.Weighting
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val NOTE_LENGTH = 100

private val OverlayItem.label
    get() = when (this) {
        OverlayItem.STATS -> R.string.overlay_stats
        OverlayItem.PEAK -> R.string.peak
        OverlayItem.DURATION -> R.string.time
        OverlayItem.DATE -> R.string.overlay_date
        OverlayItem.ALERT -> R.string.overlay_alert
        OverlayItem.TREND -> R.string.last_minute
        OverlayItem.BANDS -> R.string.overlay_bands
    }

/** Chooses what goes on photos and videos, and when the app shoots by itself. */
@Composable
fun OverlayOptionsPanel(
    state: MeterState,
    options: OverlayOptions,
    onOptions: (OverlayOptions) -> Unit,
    savePlace: Boolean,
    onSavePlace: (Boolean) -> Unit,
    automatic: Boolean,
    onAutomatic: (Boolean) -> Unit,
    alert: AlertSettings,
    onAlert: (AlertSettings) -> Unit,
) {
    val context = LocalContext.current
    var refused by remember { mutableStateOf(false) }
    val requestPlace = rememberPlaceRequest { granted ->
        refused = !granted
        if (granted) {
            if (!savePlace) onSavePlace(true)
            onOptions(options.copy(place = true))
        }
    }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.overlay_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.overlay_intro))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OverlayItem.entries.forEach {
                val on = it in options.items
                FilterChip(
                    on, { onOptions(options.copy(items = if (on) options.items - it else options.items + it)) },
                    { Text(stringResource(it.label)) },
                )
            }
        }
        OutlinedTextField(
            options.note, { onOptions(options.copy(note = it.take(NOTE_LENGTH))) },
            Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.overlay_note)) },
            placeholder = { Text(stringResource(R.string.overlay_note_example)) },
            singleLine = true,
        )
        val place = options.place && savePlace && LocationFinder.isAllowed(context)
        SwitchRow(stringResource(R.string.overlay_place), place) {
            if (it) requestPlace() else onOptions(options.copy(place = false))
        }
        if (refused) Text(stringResource(R.string.place_refused), color = MaterialTheme.colorScheme.error)
        if (place && state.running) {
            Text(
                state.place?.let { stringResource(R.string.place_found, it.accuracyMeters.roundToInt()) }
                    ?: stringResource(R.string.place_searching),
            )
        }
        Small(R.string.overlay_place_note)
        SwitchRow(stringResource(R.string.auto_photo), automatic && alert.enabled) {
            if (it && !alert.enabled) onAlert(alert.copy(enabled = true))
            onAutomatic(it)
        }
        Small(R.string.auto_photo_note)
        AlertPanel(alert, state.alert, onAlert)
    }
}

@Composable
private fun Small(text: Int) = Text(
    stringResource(text),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** What the picture shows for [state], in the user's language. */
fun overlayText(
    context: Context, state: MeterState, weighting: Weighting, speed: Speed, options: OverlayOptions, now: Date = Date(),
): OverlayText {
    val snapshot = state.snapshot
    val levels = snapshot?.get(weighting)
    val items = options.items
    val alert = state.alert?.takeIf { OverlayItem.ALERT in items }
    // The threshold is in dBA, whatever weighting is on show. Compared as it reads.
    val warning = alert != null && snapshot != null &&
        (snapshot.a[speed].current * 10).roundToInt() >= alert.rule.thresholdDb * 10
    val peakAndTime = listOfNotNull(
        snapshot?.takeIf { OverlayItem.PEAK in items }?.let { "${context.getString(R.string.peak)} ${it.lcPeak.db()}" },
        snapshot?.takeIf { OverlayItem.DURATION in items }
            ?.let { "${context.getString(R.string.time)} ${duration(it.seconds.toInt())}" },
    )
    return OverlayText(
        level = levels?.get(speed)?.current?.db() ?: "–",
        unit = "dB$weighting",
        details = listOfNotNull(
            options.note.trim().ifEmpty { null },
            levels?.takeIf { OverlayItem.STATS in items }?.let { "Leq ${it.leq.db()}  Max ${it[speed].max.db()}" },
            peakAndTime.joinToString("  ").ifEmpty { null },
            alert?.let {
                context.getString(if (warning) R.string.overlay_above else R.string.overlay_threshold, it.rule.thresholdDb, it.events)
            },
            state.place?.takeIf { options.place }?.let {
                String.format(Locale.ROOT, "%.5f, %.5f (±%.0f m)", it.latitude, it.longitude, it.accuracyMeters)
            },
            if (OverlayItem.DATE in items) {
                "SPL Sense  " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(now)
            } else null,
            context.getString(R.string.uncalibrated_tag).takeIf { state.microphone?.correctionDb == null },
        ),
        warning = warning,
        charts = listOfNotNull(
            state.trace.takeIf { OverlayItem.TREND in items && it.isNotEmpty() }?.let { trace ->
                OverlayChart(
                    "${context.getString(R.string.last_minute)}, dB$weighting",
                    trace.map { it[weighting][speed].current },
                    capacity = 600,
                    limit = alert?.rule?.thresholdDb?.toDouble()?.takeIf { weighting == Weighting.A },
                )
            },
            state.spectrum?.takeIf { OverlayItem.BANDS in items }?.let {
                OverlayChart(
                    context.getString(R.string.bands_title), it.bands, it.bands.size, barLabels = SpectrumAnalyzer.LABELS,
                )
            },
        ),
    )
}
