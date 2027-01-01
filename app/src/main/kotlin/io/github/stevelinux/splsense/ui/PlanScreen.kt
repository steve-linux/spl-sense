package io.github.stevelinux.splsense.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.stevelinux.splsense.MeterState
import io.github.stevelinux.splsense.Plan
import io.github.stevelinux.splsense.PlanPainter
import io.github.stevelinux.splsense.PlanPoint
import io.github.stevelinux.splsense.PlanStore
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.SessionStore
import io.github.stevelinux.splsense.SketchPainter
import io.github.stevelinux.splsense.core.LevelStep
import io.github.stevelinux.splsense.core.RoomItem
import io.github.stevelinux.splsense.core.RoomSketch
import io.github.stevelinux.splsense.core.Snapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.DateFormat
import java.util.Date
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

private enum class PlanStep(val label: Int) {
    ROOM(R.string.sketch_room), OBJECTS(R.string.sketch_objects), MEASURE(R.string.tab_measure)
}

private const val MAX_UNDO = 50
private val SPOT_SECONDS = listOf(5, 10, 30)

/** Loads one plan and stores every change at once. */
@Composable
fun PlanScreen(id: String, plans: PlanStore, sessions: SessionStore, state: MeterState, onToggle: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var plan by remember { mutableStateOf<Plan?>(null) }
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    BackHandler(onBack = onClose)
    LaunchedEffect(id) {
        val loaded = withContext(Dispatchers.IO) { plans.list().find { it.id == id }?.let { it to if (it.room == null) plans.picture(it) else null } }
        if (loaded == null || loaded.first.room == null && loaded.second == null) onClose()
        else {
            picture = loaded.second
            plan = loaded.first
        }
    }
    val shown = plan ?: return
    val names = RoomItem.entries.associateWith { stringResource(it.label) }
    val image = shown.room?.let { room -> remember(room) { SketchPainter.picture(room.sketch, room.frame, names::getValue) } }
        ?: picture ?: return
    fun change(changed: Plan) {
        plan = changed
        try {
            plans.save(changed)
        } catch (_: IOException) {
            Toast.makeText(context, R.string.camera_save_error, Toast.LENGTH_LONG).show()
        }
    }
    PlanContent(
        shown, image, state, onToggle, onClose,
        onChange = { change(shown.copy(points = it)) },
        onSketch = { change(shown.redrawn(it)) },
        onShare = { evenness ->
            scope.launch {
                val intent = withContext(Dispatchers.IO) {
                    try {
                        sessions.shareExport("spl-sense-plan.png", "image/png") { file ->
                            val page = PlanPainter(shown.points, evenness).export(context, shown, image)
                            file.outputStream().use { page.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        }
                    } catch (_: IOException) {
                        null
                    }
                }
                if (intent != null) context.startActivity(intent)
                else Toast.makeText(context, R.string.export_error, Toast.LENGTH_LONG).show()
            }
        },
    )
}

@Composable
fun PlanContent(
    plan: Plan,
    picture: Bitmap,
    state: MeterState,
    onToggle: () -> Unit,
    onClose: () -> Unit,
    onChange: (List<PlanPoint>) -> Unit,
    onShare: (evenness: Boolean) -> Unit,
    onSketch: (RoomSketch) -> Unit = {},
) {
    val context = LocalContext.current
    var evenness by rememberSaveable { mutableStateOf(false) }
    // A new room is drawn first; later the plan opens ready to measure.
    var step by rememberSaveable { mutableStateOf(if (plan.room == null || plan.points.isNotEmpty()) PlanStep.MEASURE else PlanStep.ROOM) }
    val undo = remember { mutableStateListOf<RoomSketch>() }
    var seconds by rememberSaveable { mutableStateOf(10) }
    var spot by remember { mutableStateOf<Offset?>(null) }
    var startedAt by remember { mutableStateOf<Double?>(null) }
    var opened by remember { mutableStateOf<PlanPoint?>(null) }

    // A spot is measured from the blocks the engine already keeps for the last minute.
    val from = startedAt
    val now = state.snapshot?.seconds
    if (from != null) LaunchedEffect(now, state.running) {
        val at = spot
        when {
            // Stopped, or another microphone restarted the session.
            !state.running || at == null || now != null && now < from -> startedAt = null
            now != null && now >= from + seconds -> {
                startedAt = null
                spot = null
                spotLevel(state.trace, from, seconds)?.let { (laeq, lceq, max) ->
                    onChange(plan.points + PlanPoint(at.x, at.y, laeq, lceq, max, seconds, System.currentTimeMillis()))
                }
            }
        }
    }

    Surface {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    plan.name, Modifier.weight(1f).padding(start = 8.dp),
                    style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (step == PlanStep.MEASURE) {
                    // A drawn room can be worth sending before anything is measured.
                    TextButton({ onShare(evenness) }, enabled = plan.points.isNotEmpty() || plan.room != null) {
                        Text(stringResource(R.string.camera_share))
                    }
                } else TextButton({ onSketch(undo.removeAt(undo.lastIndex)) }, enabled = undo.isNotEmpty()) {
                    Text(stringResource(R.string.sketch_undo))
                }
                TextButton(onClose) { Text(stringResource(R.string.camera_close)) }
            }
            if (plan.room != null) {
                Choice(
                    PlanStep.entries, step, { stringResource(it.label) },
                    { step = it; startedAt = null; spot = null }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
                if (step != PlanStep.MEASURE) {
                    SketchEditor(plan.room.sketch, step == PlanStep.OBJECTS, Modifier.weight(1f)) {
                        undo += plan.room.sketch
                        if (undo.size > MAX_UNDO) undo.removeAt(0)
                        onSketch(it)
                    }
                    return@Column
                }
            }
            PlanView(
                plan.points, picture, evenness, spot,
                onSpot = { if (startedAt == null) spot = it },
                onPoint = { if (startedAt == null) opened = it },
                Modifier.weight(1f).fillMaxWidth(),
            )
            Column(
                Modifier.fillMaxWidth().heightIn(max = 330.dp).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when {
                    from != null -> {
                        Text(stringResource(R.string.plan_measuring), style = MaterialTheme.typography.titleMedium)
                        LinearProgressIndicator(
                            { (((now ?: from) - from) / seconds).toFloat().coerceIn(0f, 1f) }, Modifier.fillMaxWidth(),
                        )
                        TextButton({ startedAt = null }) { Text(stringResource(R.string.cancel)) }
                    }
                    !state.running -> {
                        Text(stringResource(R.string.plan_start))
                        StartStopButton(false, onToggle)
                    }
                    spot == null -> Text(stringResource(R.string.plan_tap))
                    else -> {
                        Choice(SPOT_SECONDS, seconds, { "$it s" }, { seconds = it }, Modifier.fillMaxWidth())
                        Button({ startedAt = now }, Modifier.fillMaxWidth(), enabled = now != null) {
                            Text(stringResource(R.string.plan_measure_here))
                        }
                    }
                }
                if (state.running && from == null) {
                    Text(
                        stringResource(R.string.plan_live, state.snapshot?.a?.slow?.current?.db() ?: EMPTY),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (plan.points.isNotEmpty()) {
                    Text(PlanPainter.summary(context, plan.points), style = MaterialTheme.typography.bodyMedium)
                    val level = stringResource(R.string.gen_level)
                    val even = stringResource(R.string.plan_evenness)
                    Choice(listOf(false, true), evenness, { if (it) even else level }, { evenness = it }, Modifier.fillMaxWidth())
                    Text(
                        PlanPainter.legend(context, evenness).joinToString(" · ") { (step, label) -> "${NAMES.getValue(step).let(context::getString)}: $label" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    opened?.let { point ->
        var note by remember(point) { mutableStateOf(point.note) }
        AlertDialog(
            onDismissRequest = { opened = null },
            title = { Text("${point.laeq.db()} dBA") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("LCeq ${point.lceq.db()} dB · LAFmax ${point.lafMax.db()} dB")
                    Text(
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(point.atMillis)) +
                            " · ${point.seconds} s",
                    )
                    OutlinedTextField(note, { note = it }, label = { Text(stringResource(R.string.report_note)) }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton({
                    onChange(plan.points.map { if (it === point) it.copy(note = note.trim()) else it })
                    opened = null
                }) { Text(stringResource(R.string.marker_save)) }
            },
            dismissButton = {
                TextButton({ onChange(plan.points.filter { it !== point }); opened = null }) { Text(stringResource(R.string.delete)) }
            },
        )
    }
}

private val NAMES = mapOf(
    LevelStep.LOW to R.string.color_green,
    LevelStep.MEDIUM to R.string.color_amber,
    LevelStep.HIGH to R.string.color_red,
)

/** LAeq, LCeq and highest LAF of the blocks between two moments, null if none is left. */
internal fun spotLevel(trace: List<Snapshot>, from: Double, seconds: Int): Triple<Double, Double, Double>? {
    val blocks = trace.filter { it.seconds > from + 0.01 && it.seconds <= from + seconds + 0.01 }
    if (blocks.isEmpty()) return null
    fun mean(level: (Snapshot) -> Double) = 10 * log10(blocks.sumOf { 10.0.pow(level(it) / 10) } / blocks.size)
    return Triple(mean { it.a.block }, mean { it.c.block }, blocks.maxOf { it.a.fast.current })
}

/** The picture with its points; pinch to zoom, drag to move, tap to choose. */
@Composable
private fun PlanView(
    points: List<PlanPoint>,
    picture: Bitmap,
    evenness: Boolean,
    spot: Offset?,
    onSpot: (Offset) -> Unit,
    onPoint: (PlanPoint) -> Unit,
    modifier: Modifier,
) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    val image = remember(picture) { picture.asImageBitmap() }
    val painter = remember(points, evenness) { PlanPainter(points, evenness) }
    val currentPoints by rememberUpdatedState(points)
    val spotColor = MaterialTheme.colorScheme.error

    /** Top left corner and size of the picture on a canvas. */
    fun frame(canvas: Size): Pair<Offset, Size> {
        val fit = minOf(canvas.width / picture.width, canvas.height / picture.height) * zoom
        val size = Size(picture.width * fit, picture.height * fit)
        return Offset((canvas.width - size.width) / 2, (canvas.height - size.height) / 2) + shift to size
    }

    Canvas(
        modifier
            .testTag("plan")
            .clipToBounds()
            .background(Color.White)
            .pointerInput(picture) {
                detectTransformGestures { center, pan, scale, _ ->
                    val canvas = Size(size.width.toFloat(), size.height.toFloat())
                    val new = (zoom * scale).coerceIn(1f, 8f)
                    // Keep the spot under the fingers where it is.
                    val middle = Offset(canvas.width / 2, canvas.height / 2)
                    shift = (shift - (center - middle)) * (new / zoom) + (center - middle) + pan
                    zoom = new
                    val shown = frame(canvas).second
                    val reachX = maxOf(0f, (shown.width - canvas.width) / 2)
                    val reachY = maxOf(0f, (shown.height - canvas.height) / 2)
                    shift = Offset(shift.x.coerceIn(-reachX, reachX), shift.y.coerceIn(-reachY, reachY))
                }
            }
            .pointerInput(picture) {
                detectTapGestures { tap ->
                    val (corner, shown) = frame(Size(size.width.toFloat(), size.height.toFloat()))
                    val hit = currentPoints.lastOrNull {
                        (corner + Offset(it.x * shown.width, it.y * shown.height) - tap).getDistance() < 22.dp.toPx()
                    }
                    val at = Offset((tap.x - corner.x) / shown.width, (tap.y - corner.y) / shown.height)
                    if (hit != null) onPoint(hit)
                    else if (at.x in 0f..1f && at.y in 0f..1f) onSpot(at)
                }
            },
    ) {
        val (corner, shown) = frame(size)
        drawImage(
            image,
            dstOffset = IntOffset(corner.x.roundToInt(), corner.y.roundToInt()),
            dstSize = IntSize(shown.width.roundToInt(), shown.height.roundToInt()),
        )
        painter.draw(drawContext.canvas.nativeCanvas, 15.dp.toPx()) { x, y ->
            corner.x + x * shown.width to corner.y + y * shown.height
        }
        if (spot != null) {
            val at = corner + Offset(spot.x * shown.width, spot.y * shown.height)
            drawCircle(spotColor, 15.dp.toPx(), at, style = Stroke(3.dp.toPx()))
            drawCircle(spotColor, 3.dp.toPx(), at)
        }
    }
}
