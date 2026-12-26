package io.github.stevelinux.splsense.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.stevelinux.splsense.MeterEngine
import io.github.stevelinux.splsense.MeterState
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.core.SpectrumAnalyzer
import java.util.Locale

private const val BOTTOM_DB = 0.0
private const val TOP_DB = 120.0

@Composable
fun SpectrumScreen(state: MeterState, onToggle: () -> Unit) {
    var fft by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val frame = state.spectrum
        if (frame == null) {
            Text(stringResource(R.string.spectrum_idle))
        } else {
            Stat(
                stringResource(R.string.dominant),
                String.format(Locale.getDefault(), "%.0f Hz", frame.dominantHz),
            )
            val thirds = stringResource(R.string.view_thirds)
            Choice(listOf(false, true), fft, { if (it) "FFT" else thirds }, { fft = it }, Modifier.fillMaxWidth())
            if (fft) {
                FftPanel(frame)
            } else {
                Panel(stringResource(R.string.bands_title)) {
                    Bands(frame.bands, Modifier.fillMaxWidth().height(240.dp).padding(top = 12.dp))
                }
            }
            Panel(stringResource(R.string.spectrogram_title)) {
                Spectrogram(
                    state.columns,
                    MeterEngine.SPECTROGRAM_COLUMNS,
                    Modifier.fillMaxWidth().height(220.dp).padding(top = 12.dp),
                )
                SpectrogramScale(Modifier.padding(top = 12.dp))
            }
        }
        StartStopButton(state.running, onToggle)
    }
}

@Composable
private fun Bands(bands: List<Double>, modifier: Modifier) {
    val bar = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    Canvas(modifier) {
        val left = 28.dp.toPx()
        val bottom = size.height - 20.dp.toPx()
        fun y(db: Double) =
            (bottom * (1 - (db.coerceIn(BOTTOM_DB, TOP_DB) - BOTTOM_DB) / (TOP_DB - BOTTOM_DB))).toFloat()
        for (tick in 20..100 step 20) {
            val text = measurer.measure(tick.toString(), style)
            drawText(text, topLeft = Offset(0f, y(tick.toDouble()) - text.size.height / 2))
            drawLine(grid, Offset(left, y(tick.toDouble())), Offset(size.width, y(tick.toDouble())), 1.dp.toPx())
        }
        val slot = (size.width - left) / bands.size
        val gap = 2.dp.toPx()
        bands.forEachIndexed { i, db ->
            val top = y(db)
            drawRoundRect(
                bar,
                topLeft = Offset(left + i * slot + gap / 2, top),
                size = Size(slot - gap, bottom - top),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )
            // One label per octave: 63, 125, 250 ... 16k.
            if (i % 3 == 0) {
                val text = measurer.measure(SpectrumAnalyzer.LABELS[i], style)
                val x = (left + (i + 0.5f) * slot - text.size.width / 2)
                    .coerceAtMost(size.width - text.size.width)
                drawText(text, topLeft = Offset(x, bottom + 4.dp.toPx()))
            }
        }
    }
}
