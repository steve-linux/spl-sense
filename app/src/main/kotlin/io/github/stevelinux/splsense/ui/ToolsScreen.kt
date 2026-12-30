package io.github.stevelinux.splsense.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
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
import io.github.stevelinux.splsense.SplSenseApp

private enum class Tool(val label: Int) {
    REVERB(R.string.tool_reverb),
    GENERATOR(R.string.tool_generator),
    PLAN(R.string.tool_plan),
    MONITOR(R.string.tool_monitor),
}

@Composable
fun ToolsScreen(app: SplSenseApp, state: MeterState, onToggle: () -> Unit, onPlan: (String) -> Unit) {
    var tool by rememberSaveable { mutableStateOf(Tool.REVERB) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Chips(Tool.entries, tool, { stringResource(it.label) }) { tool = it }
        when (tool) {
            Tool.REVERB -> ReverbTool(app.meter, state, onToggle)
            Tool.GENERATOR -> GeneratorTool(app.generator, state)
            Tool.PLAN -> PlanTool(app.plans, onPlan)
            Tool.MONITOR -> MonitorTool(app.settings, state, onToggle)
        }
    }
}

/** Single choice that scrolls sideways when it does not fit. */
@Composable
internal fun <T> Chips(options: List<T>, selected: T?, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { FilterChip(it == selected, { onSelect(it) }, { Text(label(it)) }) }
    }
}
