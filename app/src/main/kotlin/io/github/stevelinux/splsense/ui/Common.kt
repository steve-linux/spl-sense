package io.github.stevelinux.splsense.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.stevelinux.splsense.R
import java.util.Locale

/** One decimal with the separator of the user's language. */
fun Double.db(): String = String.format(Locale.getDefault(), "%.1f", this)
fun Double.signedDb(): String = String.format(Locale.getDefault(), "%+.1f", this)

fun duration(seconds: Int): String =
    if (seconds >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    else String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)

/** A time still to come, no finer than it is worth. */
fun timeLeft(seconds: Int): String = when {
    seconds < 60 -> "$seconds\u00a0s"
    seconds < 600 -> "${seconds / 60}\u00a0min ${seconds % 60}\u00a0s"
    else -> "${(seconds + 30) / 60}\u00a0min"
}

/**
 * Text that takes the room of the largest of [others] too, so what lies below it
 * stays under the finger when the text changes.
 */
@Composable
fun SteadyText(
    text: String, others: List<String>, modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current, color: Color = Color.Unspecified, textAlign: TextAlign? = null,
) {
    Box(modifier, contentAlignment = if (textAlign == TextAlign.Center) Alignment.TopCenter else Alignment.TopStart) {
        others.forEach {
            Text(it, Modifier.alpha(0f).clearAndSetSemantics {}, style = style, textAlign = textAlign)
        }
        Text(text, style = style, color = color, textAlign = textAlign)
    }
}

/**
 * Labels for the marks at [positions], in order. Where they would overlap they
 * become one, such as "3–5". Returns each text with its left edge.
 */
fun markLabels(
    positions: List<Float>, right: Float, gap: Float, name: (Int) -> String, width: (String) -> Float,
): List<Pair<String, Float>> {
    class Group(val first: Int, val last: Int) {
        val text = if (first == last) name(first) else name(first) + "–" + name(last)
        val size = width(text)
        val left = ((positions[first] + positions[last] - size) / 2).coerceAtMost(right - size).coerceAtLeast(0f)
    }
    val groups = ArrayList<Group>()
    for (i in positions.indices) {
        var group = Group(i, i)
        while (groups.isNotEmpty() && groups.last().run { left + size + gap } > group.left) {
            group = Group(groups.removeAt(groups.lastIndex).first, group.last)
        }
        groups += group
    }
    return groups.map { it.text to it.left }
}

/** Digits of equal width, so live numbers do not jitter. */
fun TextStyle.tabular() = copy(fontFeatureSettings = "tnum")

@Composable
fun Panel(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            content()
        }
    }
}

@Composable
fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            value,
            style = MaterialTheme.typography.titleLarge.tabular(),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
fun StartStopButton(running: Boolean, onToggle: () -> Unit) {
    Button(
        onClick = onToggle,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        colors = if (running) {
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        } else ButtonDefaults.buttonColors(),
    ) {
        Text(
            stringResource(if (running) R.string.stop else R.string.start),
            style = MaterialTheme.typography.titleMedium,
        )
    }
}
