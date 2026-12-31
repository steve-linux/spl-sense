package io.github.stevelinux.splsense.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.github.stevelinux.splsense.core.LevelScale
import io.github.stevelinux.splsense.core.LevelStep

private val Dark = darkColorScheme(
    primary = Color(0xFF7FE3D4),
    onPrimary = Color(0xFF00382F),
    primaryContainer = Color(0xFF0F4A4A),
    onPrimaryContainer = Color(0xFFC4F5EC),
    secondaryContainer = Color(0xFF1D3F42),
    onSecondaryContainer = Color(0xFFCBE8E6),
    background = Color(0xFF0C1517),
    onBackground = Color(0xFFE0EAEA),
    surface = Color(0xFF0C1517),
    onSurface = Color(0xFFE0EAEA),
    surfaceVariant = Color(0xFF1A282B),
    onSurfaceVariant = Color(0xFFA9BCBE),
    surfaceContainer = Color(0xFF132023),
    outline = Color(0xFF6F8587),
    outlineVariant = Color(0xFF2A3C3F),
)

private val Light = lightColorScheme(
    primary = Color(0xFF00695E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFBDEFE6),
    onPrimaryContainer = Color(0xFF00201C),
    secondaryContainer = Color(0xFFD0E8E6),
    onSecondaryContainer = Color(0xFF0A2A2C),
    background = Color(0xFFF6FAFA),
    onBackground = Color(0xFF141D1E),
    surface = Color(0xFFF6FAFA),
    onSurface = Color(0xFF141D1E),
    surfaceVariant = Color(0xFFE6EFEF),
    onSurfaceVariant = Color(0xFF435456),
    surfaceContainer = Color(0xFFEAF2F2),
    outline = Color(0xFF6B7D7F),
    outlineVariant = Color(0xFFCBD8D8),
)

@Composable
fun SplSenseTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

/** Green up to 70 dB, amber up to 85, red above, unless [scale] follows a limit set by the user. */
@Composable
fun levelColor(db: Double, scale: LevelScale = LevelScale.HEARING): Color = stepColor(scale.step(db))

@Composable
fun stepColor(step: LevelStep): Color {
    val dark = isSystemInDarkTheme()
    return when (step) {
        LevelStep.LOW -> if (dark) Color(0xFF7FE3D4) else Color(0xFF00796B)
        LevelStep.MEDIUM -> if (dark) Color(0xFFFFC857) else Color(0xFF9A6200)
        LevelStep.HIGH -> if (dark) Color(0xFFFF8A7A) else Color(0xFFB3261E)
    }
}
