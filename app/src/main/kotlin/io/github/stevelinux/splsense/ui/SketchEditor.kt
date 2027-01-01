package io.github.stevelinux.splsense.ui

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.SketchPainter
import io.github.stevelinux.splsense.SketchView
import io.github.stevelinux.splsense.labels
import io.github.stevelinux.splsense.core.RoomGroup
import io.github.stevelinux.splsense.core.RoomItem
import io.github.stevelinux.splsense.core.RoomShape
import io.github.stevelinux.splsense.core.RoomSketch
import io.github.stevelinux.splsense.core.Spot
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

val RoomItem.label get() = when (this) {
    RoomItem.SPEAKER -> R.string.item_speaker
    RoomItem.LINE_ARRAY -> R.string.item_line_array
    RoomItem.SUBWOOFER -> R.string.item_subwoofer
    RoomItem.MONITOR -> R.string.item_monitor
    RoomItem.MIXER -> R.string.item_mixer
    RoomItem.STAGE -> R.string.item_stage
    RoomItem.AUDIENCE -> R.string.item_audience
    RoomItem.TABLE -> R.string.item_table
    RoomItem.COUNTER -> R.string.item_counter
    RoomItem.DOOR -> R.string.item_door
    RoomItem.WINDOW -> R.string.item_window
    RoomItem.CURTAIN -> R.string.item_curtain
    RoomItem.COLUMN -> R.string.item_column
    RoomItem.BALCONY -> R.string.item_balcony
    RoomItem.LABEL -> R.string.item_label
}

private val GROUPS = listOf(
    RoomGroup.SYSTEM to R.string.group_system, RoomGroup.ROOM to R.string.group_room,
    RoomGroup.STRUCTURE to R.string.group_structure, RoomGroup.OTHER to R.string.group_other,
)
private val SHAPES = listOf(
    RoomShape.RECTANGLE to R.string.sketch_rectangle, RoomShape.L to R.string.sketch_l, RoomShape.T to R.string.sketch_t,
)
private val FREQUENT = listOf(RoomItem.SPEAKER, RoomItem.SUBWOOFER, RoomItem.MIXER, RoomItem.STAGE, RoomItem.AUDIENCE)

/** Draws the walls of a room or, with [furnishing], puts objects in it. */
@Composable
fun SketchEditor(sketch: RoomSketch, furnishing: Boolean, modifier: Modifier = Modifier, onChange: (RoomSketch) -> Unit) {
    var selected by remember(furnishing) { mutableStateOf<Int?>(null) }
    // The walls and objects can go away under the selection, for example with an undo.
    val chosen = selected?.takeIf { it in if (furnishing) sketch.objects.indices else sketch.corners.indices }
    Workbench(
        modifier.padding(top = 8.dp),
        // Always as tall, so the drawing does not jump when the tools change.
        Modifier.height(236.dp),
        { SketchCanvas(sketch, furnishing, chosen, { selected = it }, onChange, it) },
    ) {
        when {
            furnishing && chosen != null -> ObjectTools(sketch, chosen, onChange) { selected = it }
            furnishing -> ObjectShelf(sketch) { onChange(it); selected = it.objects.lastIndex }
            chosen != null -> WallTools(sketch, chosen, onChange) { selected = null }
            else -> RoomTools(sketch, onChange)
        }
    }
}

/** A drawing with its tools below or, when the phone lies on its side, beside it. */
@Composable
internal fun Workbench(
    modifier: Modifier, toolsHeight: Modifier, drawing: @Composable (Modifier) -> Unit, tools: @Composable ColumnScope.() -> Unit,
) {
    // Not from the room left here: the keyboard takes some, and a change of layout would close what is being typed.
    val screen = LocalConfiguration.current
    Box(modifier) {
        if (screen.orientation == Configuration.ORIENTATION_LANDSCAPE && screen.screenHeightDp < 480) Row {
            drawing(Modifier.weight(1f).fillMaxHeight())
            Column(
                Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp), content = tools,
            )
        } else Column {
            drawing(Modifier.weight(1f).fillMaxWidth())
            Column(
                Modifier.fillMaxWidth().then(toolsHeight).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp), content = tools,
            )
        }
    }
}

@Composable
private fun RoomTools(sketch: RoomSketch, onChange: (RoomSketch) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SHAPES.forEach { (shape, label) ->
            OutlinedButton({ onChange(sketch.copy(corners = shape.corners, freeCorners = false).settled()) }) { Text(stringResource(label)) }
        }
    }
    FilterChip(
        sketch.freeCorners, { onChange(sketch.copy(freeCorners = !sketch.freeCorners)) },
        { Text(stringResource(R.string.sketch_free)) },
    )
    Text(stringResource(R.string.sketch_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun WallTools(sketch: RoomSketch, wall: Int, onChange: (RoomSketch) -> Unit, onDone: () -> Unit) {
    var typed by remember(wall) { mutableStateOf<String?>(null) }
    val length = sketch.length(wall)
    fun resized(to: Double) = sketch.resizeWall(wall, to)?.settled()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton({ typed = SketchPainter.length(length) }, Modifier.weight(1f)) {
            Text(stringResource(R.string.sketch_wall, SketchPainter.length(length)), Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium)
        }
        for ((sign, by) in listOf("−" to -RoomSketch.STEP, "+" to RoomSketch.STEP)) {
            val next = resized(length + by)
            OutlinedButton({ next?.let(onChange) }, enabled = next != null) { Text(sign + SketchPainter.length(RoomSketch.STEP)) }
        }
    }
    val split = sketch.splitWall(wall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ split?.let(onChange); onDone() }, enabled = split != null) { Text(stringResource(R.string.sketch_split)) }
        TextButton(onDone) { Text(stringResource(R.string.sketch_done)) }
    }
    typed?.let { text ->
        val metres = text.replace(',', '.').toDoubleOrNull()?.takeIf { it in RoomSketch.MIN_WALL..RoomSketch.MAX_WALL }
        val next = metres?.let(::resized)
        AlertDialog(
            onDismissRequest = { typed = null },
            text = {
                OutlinedTextField(
                    text, { typed = it }, label = { Text(stringResource(R.string.sketch_length)) }, singleLine = true,
                    isError = next == null,
                    supportingText = if (metres != null && next == null) ({ Text(stringResource(R.string.sketch_impossible)) }) else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            },
            confirmButton = {
                TextButton({ next?.let(onChange); typed = null }, enabled = next != null) { Text(stringResource(R.string.marker_save)) }
            },
            dismissButton = { TextButton({ typed = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun ObjectTools(sketch: RoomSketch, index: Int, onChange: (RoomSketch) -> Unit, onSelect: (Int?) -> Unit) {
    val thing = sketch.objects[index]
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(thing.item.label), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        TextButton({ onSelect(null) }) { Text(stringResource(R.string.sketch_done)) }
    }
    if (thing.item == RoomItem.LABEL) {
        OutlinedTextField(
            thing.text, { onChange(sketch.change(index, thing.copy(text = it.take(24)))) }, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.sketch_text)) }, singleLine = true,
        )
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!thing.item.onWall && thing.item != RoomItem.LABEL) {
            OutlinedButton({ onChange(sketch.turnObject(index)) }) { Text(stringResource(R.string.sketch_turn)) }
        }
        if (thing.item.resizable) {
            for ((sign, by, name) in listOf(
                Triple("−", -RoomSketch.STEP, R.string.sketch_smaller), Triple("+", RoomSketch.STEP, R.string.sketch_larger),
            )) {
                val description = stringResource(name)
                OutlinedButton(
                    { onChange(sketch.resizeObject(index, by)) }, Modifier.semantics { contentDescription = description },
                    enabled = sketch.resizeObject(index, by) != sketch,
                ) { Text(sign) }
            }
        }
        OutlinedButton({ onChange(sketch.copyObject(index)); onSelect(sketch.objects.size) }) { Text(stringResource(R.string.sketch_copy)) }
        OutlinedButton({ onChange(sketch.removeObject(index)); onSelect(null) }) { Text(stringResource(R.string.sketch_remove)) }
    }
}

/** The objects used most, and a way to all of them. */
@Composable
private fun ObjectShelf(sketch: RoomSketch, onAdd: (RoomSketch) -> Unit) {
    var all by remember { mutableStateOf(false) }
    val label = stringResource(R.string.item_label)
    fun add(item: RoomItem) {
        all = false
        onAdd(sketch.add(item, if (item == RoomItem.LABEL) label else ""))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FREQUENT.take(3).forEach { ItemTile(it, Modifier.weight(1f)) { add(it) } }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FREQUENT.drop(3).forEach { ItemTile(it, Modifier.weight(1f)) { add(it) } }
        Tile(stringResource(R.string.sketch_all), Modifier.weight(1f), { all = true }) {
            Text("•••", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
    Text(
        stringResource(if (sketch.objects.isEmpty()) R.string.sketch_objects_empty else R.string.sketch_objects_hint),
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
    )
    if (all) Dialog({ all = false }, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) { ObjectLibrary({ all = false }, ::add) }
    }
}

@Composable
fun ObjectLibrary(onClose: () -> Unit, onAdd: (RoomItem) -> Unit) {
    Column(Modifier.safeDrawingPadding()) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.sketch_objects), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClose) { Text(stringResource(R.string.camera_close)) }
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GROUPS.forEach { (group, title) ->
                Text(stringResource(title), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                RoomItem.entries.filter { it.group == group }.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { ItemTile(it, Modifier.weight(1f)) { onAdd(it) } }
                        repeat(3 - row.size) { Column(Modifier.weight(1f)) {} }
                    }
                }
            }
        }
    }
}

@Composable
private fun Tile(label: String, modifier: Modifier, onClick: () -> Unit, picture: @Composable () -> Unit) {
    Surface(onClick, modifier, shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier.heightIn(min = 76.dp).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            picture()
            Text(label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ItemTile(item: RoomItem, modifier: Modifier, onClick: () -> Unit) {
    val name = stringResource(item.label)
    val unit = LocalDensity.current.density
    val painter = remember(unit) { SketchPainter(unit) { "" } }
    val color = MaterialTheme.colorScheme.primary
    val inside = MaterialTheme.colorScheme.secondaryContainer
    Tile(name, modifier, onClick) {
        if (item == RoomItem.LABEL) Text("Abc", color = color, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        else Canvas(Modifier.size(44.dp, 32.dp)) {
            val zoom = min(36 / item.width, 24 / item.depth).toFloat() * unit
            drawContext.canvas.nativeCanvas.apply {
                save()
                // A door swings below its wall, and is wider than deep.
                if (item == RoomItem.DOOR) translate(size.width / 2, 3.dp.toPx()) else translate(size.width / 2, size.height / 2)
                if (item == RoomItem.DOOR) painter.glyph(this, item, 26 * unit, 2 * unit, color.toArgb(), inside.toArgb())
                else painter.glyph(this, item, (item.width * zoom).toFloat(), (item.depth * zoom).toFloat(), color.toArgb(), inside.toArgb())
                restore()
            }
        }
    }
}

private sealed interface Grip {
    data class Corner(val index: Int) : Grip
    data class Wall(val index: Int) : Grip
    /** [dx] and [dy] from the finger to the middle of the object. */
    data class Thing(val index: Int, val dx: Double, val dy: Double) : Grip
}

/** The room as it is being drawn; a change is reported when the finger leaves. */
@Composable
private fun SketchCanvas(
    sketch: RoomSketch, furnishing: Boolean, selected: Int?,
    onSelect: (Int?) -> Unit, onChange: (RoomSketch) -> Unit, modifier: Modifier,
) {
    val names = RoomItem.entries.associateWith { stringResource(it.label) }
    val unit = LocalDensity.current.density
    val painter = remember(unit, names) { SketchPainter(unit, names::getValue) }
    val measurer = rememberTextMeasurer()
    val description = stringResource(R.string.sketch_picture, sketch.objects.size)
    var moving by remember { mutableStateOf<RoomSketch?>(null) }
    // While a corner moves the scale must not, or it would run away from the finger.
    var held by remember { mutableStateOf<SketchView?>(null) }
    val current by rememberUpdatedState(sketch)
    val select by rememberUpdatedState(onSelect)
    val change by rememberUpdatedState(onChange)

    fun fit(room: RoomSketch, size: Size): SketchView {
        val left = room.corners.minOf { it.x }
        val right = room.corners.maxOf { it.x }
        val top = room.corners.minOf { it.y }
        val bottom = room.corners.maxOf { it.y }
        val scale = min((size.width - 108 * unit) / (right - left), (size.height - 92 * unit) / (bottom - top)).toFloat().coerceAtLeast(1f)
        return SketchView(scale, (size.width / 2 - scale * (left + right) / 2).toFloat(), (size.height / 2 - scale * (top + bottom) / 2).toFloat())
    }

    fun grip(room: RoomSketch, view: SketchView, at: Offset): Grip? {
        fun near(point: Pair<Float, Float>) = hypot(point.first - at.x, point.second - at.y)
        if (furnishing) {
            val spot = view.spot(at.x, at.y)
            val index = room.objects.indices.filter { i ->
                val thing = room.objects[i]
                val (x, y) = view.px(thing.at)
                val (width, depth) = painter.size(thing, view)
                val turn = Math.toRadians(thing.degrees)
                val along = (at.x - x) * cos(turn) + (at.y - y) * sin(turn)
                val across = (at.y - y) * cos(turn) - (at.x - x) * sin(turn)
                abs(along) < max(width, 44 * unit) / 2 && abs(across) < max(depth, 44 * unit) / 2
                // The smallest one wins: it may stand on a stage or among the audience.
            }.minByOrNull { room.objects[it].run { width * depth } } ?: return null
            return room.objects[index].at.let { Grip.Thing(index, it.x - spot.x, it.y - spot.y) }
        }
        room.corners.indices.minBy { near(view.px(room.corners[it])) }
            .takeIf { near(view.px(room.corners[it])) < 26 * unit }?.let { return Grip.Corner(it) }
        val labels = view.boxes(room, unit)
        labels.indices.minBy { near(labels[it]) }.takeIf { near(labels[it]) < 26 * unit }?.let { return Grip.Wall(it) }
        return room.corners.indices.firstOrNull { i ->
            val (a, b) = room.wall(i).let { (a, b) -> view.px(a) to view.px(b) }
            val length = hypot(b.first - a.first, b.second - a.second)
            val t = (((at.x - a.first) * (b.first - a.first) + (at.y - a.second) * (b.second - a.second)) / length / length).coerceIn(0f, 1f)
            near(a.first + t * (b.first - a.first) to a.second + t * (b.second - a.second)) < 14 * unit
        }?.let { Grip.Wall(it) }
    }

    Canvas(
        modifier.testTag("sketch").semantics { contentDescription = description }.clipToBounds().background(Color.White)
            .pointerInput(furnishing) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val start = current
                    val view = fit(start, Size(size.width.toFloat(), size.height.toFloat()))
                    val grip = grip(start, view, down.position)
                    when (grip) {
                        is Grip.Thing -> select(grip.index)
                        is Grip.Wall -> select(grip.index)
                        else -> select(null)
                    }
                    var room = start
                    held = view
                    try {
                        var dragging = false
                        while (true) {
                            val event = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!event.pressed) break
                            if (!dragging && (event.position - down.position).getDistance() < viewConfiguration.touchSlop) continue
                            dragging = true
                            event.consume()
                            val spot = view.spot(event.position.x, event.position.y)
                            room = when (grip) {
                                is Grip.Corner -> room.moveCorner(grip.index, Spot(RoomSketch.snap(spot.x), RoomSketch.snap(spot.y))) ?: room
                                is Grip.Thing -> room.moveObject(grip.index, Spot(spot.x + grip.dx, spot.y + grip.dy))
                                else -> room
                            }
                            moving = room
                        }
                    } finally {
                        moving = null
                        held = null
                    }
                    if (room != start) change(if (grip is Grip.Corner) room.settled() else room)
                }
            },
    ) {
        val room = moving ?: sketch
        val view = held ?: fit(room, size)
        painter.draw(drawContext.canvas.nativeCanvas, room, view, selected.takeIf { furnishing }, lengths = furnishing)
        if (furnishing) return@Canvas
        val accent = Color(SketchPainter.CHOSEN)
        fun offset(spot: Spot) = view.px(spot).let { Offset(it.first, it.second) }
        if (selected != null) room.wall(selected).let { (a, b) -> drawLine(accent, offset(a), offset(b), 6.dp.toPx()) }
        val labels = view.boxes(room, unit)
        room.corners.indices.forEach { i ->
            val chosen = i == selected
            val label = measurer.measure(
                SketchPainter.length(room.length(i)),
                TextStyle(fontSize = (14 / fontScale).coerceAtLeast(8f).sp, fontWeight = FontWeight.Medium),
            )
            val (x, y) = labels[i]
            val box = Size(50.dp.toPx(), 30.dp.toPx())
            val corner = Offset((x - box.width / 2).coerceIn(0f, size.width - box.width), (y - box.height / 2).coerceIn(0f, size.height - box.height))
            val round = CornerRadius(box.height / 2)
            drawRoundRect(if (chosen) accent else Color.White, corner, box, round)
            drawRoundRect(accent, corner, box, round, style = Stroke(1.dp.toPx()))
            drawText(
                label, if (chosen) Color.White else accent,
                corner + Offset((box.width - label.size.width) / 2, (box.height - label.size.height) / 2),
            )
        }
        room.corners.forEach {
            drawCircle(Color.White, 10.dp.toPx(), offset(it))
            drawCircle(accent, 10.dp.toPx(), offset(it), style = Stroke(4.dp.toPx()))
        }
    }
}

/** Lengths are written in boxes of 50 by 30 dp. */
private fun SketchView.boxes(room: RoomSketch, unit: Float) = labels(room, 30 * unit, 54 * unit, 34 * unit)
