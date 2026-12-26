package io.github.stevelinux.splsense.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.stevelinux.splsense.core.SpectrumAnalyzer
import kotlin.math.ln
import kotlin.math.roundToInt

private const val LOW_DB = 0f
private const val HIGH_DB = 90f

/** Dark to bright with steadily rising lightness, readable without telling hues apart. */
private val RAMP = listOf(
    Color(0xFF0A1214), Color(0xFF123F4C), Color(0xFF177C78), Color(0xFF5CB96B), Color(0xFFE8D24A), Color(0xFFFFF7D6),
)

private val PALETTE = IntArray(256) {
    val position = it / 255f * (RAMP.size - 1)
    val index = position.toInt().coerceAtMost(RAMP.size - 2)
    lerp(RAMP[index], RAMP[index + 1], position - index).toArgb()
}

/** Newest column on the right; [capacity] columns fill the width. */
@Composable
fun Spectrogram(columns: List<FloatArray>, capacity: Int, modifier: Modifier = Modifier) {
    val image = remember(columns) {
        val rows = SpectrumAnalyzer.ROWS
        val pixels = IntArray(capacity * rows) { PALETTE[0] }
        columns.forEachIndexed { i, column ->
            val x = capacity - columns.size + i
            for (row in 0 until rows) {
                val shade = (column[row] - LOW_DB) / (HIGH_DB - LOW_DB) * 255
                pixels[(rows - 1 - row) * capacity + x] = PALETTE[shade.toInt().coerceIn(0, 255)]
            }
        }
        Bitmap.createBitmap(pixels, capacity, rows, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    Canvas(modifier) {
        val left = 32.dp.toPx()
        drawImage(
            image,
            dstOffset = IntOffset(left.roundToInt(), 0),
            dstSize = IntSize((size.width - left).roundToInt(), size.height.roundToInt()),
        )
        for ((hz, label) in listOf(50.0 to "50", 200.0 to "200", 1000.0 to "1k", 4000.0 to "4k", 16000.0 to "16k")) {
            val fraction = ln(hz / SpectrumAnalyzer.ROW_MIN_HZ) / ln(SpectrumAnalyzer.ROW_MAX_HZ / SpectrumAnalyzer.ROW_MIN_HZ)
            val y = (size.height * (1 - fraction)).toFloat()
            val text = measurer.measure(label, style)
            drawText(text, topLeft = Offset(0f, y - text.size.height / 2))
            drawLine(Color.White.copy(alpha = 0.18f), Offset(left, y), Offset(size.width, y), 1.dp.toPx())
        }
    }
}

@Composable
fun SpectrogramScale(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("${LOW_DB.toInt()} dB", style = MaterialTheme.typography.labelSmall)
        Box(
            Modifier.weight(1f).padding(horizontal = 8.dp).height(8.dp)
                .background(Brush.horizontalGradient(RAMP)),
        )
        Text("${HIGH_DB.toInt()} dB", style = MaterialTheme.typography.labelSmall)
    }
}
