package io.github.stevelinux.splsense.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

/** A position in metres, seen from above; y grows downwards. */
data class Spot(val x: Double, val y: Double) {
    fun to(other: Spot) = hypot(x - other.x, y - other.y)
}

enum class RoomGroup { SYSTEM, ROOM, STRUCTURE, OTHER }

/**
 * What can be put in a room, with its usual size in metres. [beam] is how far
 * the direction is drawn, 0 if it has none. [onWall] ones live on a wall.
 */
enum class RoomItem(
    val group: RoomGroup, val width: Double, val depth: Double,
    val beam: Double = 0.0, val onWall: Boolean = false, val resizable: Boolean = false,
) {
    SPEAKER(RoomGroup.SYSTEM, 0.7, 0.6, beam = 3.5),
    LINE_ARRAY(RoomGroup.SYSTEM, 1.2, 0.6, beam = 6.0),
    SUBWOOFER(RoomGroup.SYSTEM, 1.0, 0.8),
    MONITOR(RoomGroup.SYSTEM, 0.7, 0.5, beam = 1.5),
    MIXER(RoomGroup.SYSTEM, 1.8, 0.9),
    STAGE(RoomGroup.ROOM, 4.0, 2.0, resizable = true),
    AUDIENCE(RoomGroup.ROOM, 4.0, 3.0, resizable = true),
    TABLE(RoomGroup.ROOM, 1.0, 1.0, resizable = true),
    COUNTER(RoomGroup.ROOM, 3.0, 0.8, resizable = true),
    DOOR(RoomGroup.STRUCTURE, 1.0, 0.2, onWall = true),
    WINDOW(RoomGroup.STRUCTURE, 3.0, 0.2, onWall = true, resizable = true),
    CURTAIN(RoomGroup.STRUCTURE, 3.0, 0.2, onWall = true, resizable = true),
    COLUMN(RoomGroup.STRUCTURE, 0.6, 0.6),
    BALCONY(RoomGroup.STRUCTURE, 5.0, 1.5, resizable = true),
    LABEL(RoomGroup.OTHER, 1.5, 0.6),
}

/** An object around [at]; at 0 degrees it faces down, and it turns clockwise. */
data class RoomObject(
    val item: RoomItem, val at: Spot,
    val width: Double = item.width, val depth: Double = item.depth,
    val degrees: Double = 0.0, val text: String = "",
)

enum class RoomShape(vararg corners: Pair<Int, Int>) {
    RECTANGLE(0 to 0, 10 to 0, 10 to 7, 0 to 7),
    L(0 to 0, 10 to 0, 10 to 4, 6 to 4, 6 to 8, 0 to 8),
    T(0 to 0, 12 to 0, 12 to 4, 8 to 4, 8 to 9, 4 to 9, 4 to 4, 0 to 4);

    val corners = corners.map { Spot(it.first.toDouble(), it.second.toDouble()) }
}

/** The part of the floor that a picture shows. */
data class RoomFrame(val x: Double, val y: Double, val width: Double, val height: Double) {
    /** From fractions of the picture to metres. */
    fun spot(fractionX: Double, fractionY: Double) = Spot(x + fractionX * width, y + fractionY * height)
    fun fractions(spot: Spot) = (spot.x - x) / width to (spot.y - y) / height

    companion object {
        private const val MARGIN = 1.3

        fun around(spots: List<Spot>): RoomFrame {
            val left = spots.minOf { it.x } - MARGIN
            val top = spots.minOf { it.y } - MARGIN
            return RoomFrame(left, top, spots.maxOf { it.x } + MARGIN - left, spots.maxOf { it.y } + MARGIN - top)
        }
    }
}

/** A room drawn by hand. Walls join each corner to the next, and the last to the first. */
data class RoomSketch(
    val corners: List<Spot> = RoomShape.RECTANGLE.corners,
    val objects: List<RoomObject> = emptyList(),
    /** Walls may lean; otherwise moving a corner keeps them square. */
    val freeCorners: Boolean = false,
) {
    private fun after(i: Int) = (i + 1) % corners.size
    private fun before(i: Int) = (i + corners.size - 1) % corners.size

    /** Ends of the wall that starts at corner [i]. */
    fun wall(i: Int) = corners[i] to corners[after(i)]
    fun length(i: Int) = wall(i).let { (a, b) -> a.to(b) }

    fun contains(spot: Spot): Boolean {
        var inside = false
        for (i in corners.indices) {
            val (a, b) = wall(i)
            if ((a.y > spot.y) != (b.y > spot.y) &&
                spot.x < (b.x - a.x) * (spot.y - a.y) / (b.y - a.y) + a.x
            ) inside = !inside
        }
        return inside
    }

    /** +1 if the corners run clockwise as drawn, -1 otherwise. */
    val turning get() = corners.indices.sumOf { wall(it).let { (a, b) -> a.x * b.y - b.x * a.y } }.sign

    /** Null if walls would cross, or be too short or too long. */
    fun moveCorner(i: Int, to: Spot): RoomSketch? {
        val old = corners[i]
        val moved = corners.toMutableList()
        if (!freeCorners) for (k in listOf(before(i), after(i))) {
            val near = corners[k]
            if (abs(near.x - old.x) < SAME) moved[k] = near.copy(x = to.x)
            else if (abs(near.y - old.y) < SAME) moved[k] = near.copy(y = to.y)
        }
        moved[i] = to
        return copy(corners = moved).takeIf { it.isValid() }
    }

    /** Lengthens wall [i] at its end. */
    fun resizeWall(i: Int, length: Double): RoomSketch? {
        val (a, b) = wall(i)
        val k = length / a.to(b)
        return moveCorner(after(i), Spot(a.x + (b.x - a.x) * k, a.y + (b.y - a.y) * k))
    }

    /** Puts a corner in the middle of wall [i]; null if the wall is too short. */
    fun splitWall(i: Int): RoomSketch? {
        val (a, b) = wall(i)
        if (a.to(b) < 2 * MIN_WALL || corners.size >= MAX_CORNERS) return null
        val middle = Spot((a.x + b.x) / 2, (a.y + b.y) / 2)
        return copy(corners = corners.toMutableList().apply { add(i + 1, middle) }, freeCorners = true)
    }

    fun isValid(): Boolean {
        for (i in corners.indices) {
            if (length(i) < MIN_WALL - SAME || length(i) > MAX_WALL + SAME) return false
            for (k in i + 2 until corners.size) {
                if (after(k) != i && cross(wall(i), wall(k))) return false
            }
        }
        return true
    }

    private fun cross(one: Pair<Spot, Spot>, two: Pair<Spot, Spot>): Boolean {
        fun side(a: Spot, b: Spot, c: Spot) = ((b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)).sign
        val (a, b) = one
        val (c, d) = two
        if (side(a, b, c) == 0.0 && side(a, b, d) == 0.0) {
            // In line with each other, as in a T: they only clash if they overlap.
            return max(min(a.x, b.x), min(c.x, d.x)) <= min(max(a.x, b.x), max(c.x, d.x)) &&
                max(min(a.y, b.y), min(c.y, d.y)) <= min(max(a.y, b.y), max(c.y, d.y))
        }
        return side(a, b, c) * side(a, b, d) <= 0 && side(c, d, a) * side(c, d, b) <= 0
    }

    /** [thing] on the wall nearest to [near], turned to face the room. */
    private fun hang(thing: RoomObject, near: Spot): RoomObject = corners.indices.map { i ->
        val (a, b) = wall(i)
        val length = a.to(b)
        val reach = min(thing.width / length / 2, 0.5)
        val t = (((near.x - a.x) * (b.x - a.x) + (near.y - a.y) * (b.y - a.y)) / (length * length)).coerceIn(reach, 1 - reach)
        val facing = atan2(b.y - a.y, b.x - a.x) * 180 / PI + if (turning < 0) 180 else 0
        thing.copy(at = Spot(a.x + t * (b.x - a.x), a.y + t * (b.y - a.y)), degrees = facing)
    }.minBy { it.at.to(near) }

    /** Moves object [i]; what does not hang on a wall stays within them. */
    fun moveObject(i: Int, to: Spot): RoomSketch {
        val thing = objects[i]
        return when {
            thing.item.onWall -> change(i, hang(thing, to))
            contains(to) -> change(i, thing.copy(at = to))
            else -> this
        }
    }

    fun change(i: Int, thing: RoomObject) = copy(objects = objects.toMutableList().also { it[i] = thing })

    fun turnObject(i: Int) = change(i, objects[i].let { it.copy(degrees = (it.degrees + 45) % 360) })

    /** Changes the width by [by] metres, and the depth in proportion. */
    fun resizeObject(i: Int, by: Double): RoomSketch {
        val thing = objects[i]
        val width = (thing.width + by).coerceIn(1.0, 30.0)
        val resized = thing.copy(
            width = width, depth = if (thing.item.onWall) thing.depth else max(0.5, thing.depth * width / thing.width),
        )
        return change(i, if (thing.item.onWall) hang(resized, thing.at) else resized)
    }

    fun copyObject(i: Int): RoomSketch {
        val thing = objects[i]
        val aside = listOf(Spot(thing.at.x + 1.5, thing.at.y), Spot(thing.at.x - 1.5, thing.at.y), Spot(thing.at.x, thing.at.y + 1))
            .firstOrNull(::contains) ?: thing.at
        return copy(objects = objects + thing).moveObject(objects.size, aside)
    }

    fun removeObject(i: Int) = copy(objects = objects.filterIndexed { k, _ -> k != i })

    /** Puts a new object where it is likely to belong. */
    fun add(item: RoomItem, text: String = ""): RoomSketch {
        val left = corners.minOf { it.x }
        val top = corners.minOf { it.y }
        val bottom = corners.maxOf { it.y }
        val middle = (left + corners.maxOf { it.x }) / 2
        val same = objects.count { it.item == item }
        val side = if (same % 2 == 0) -1 else 1
        val row = same / 2
        val at = when (item) {
            RoomItem.STAGE -> Spot(middle, top + 1.2)
            RoomItem.SPEAKER, RoomItem.LINE_ARRAY -> Spot(middle + side * 3, top + 1 + row * 2)
            RoomItem.SUBWOOFER -> Spot(middle + side * 1.5, top + 2.8 + row)
            RoomItem.MONITOR -> Spot(middle + side, top + 1.9 + row)
            RoomItem.MIXER -> Spot(middle, bottom - 1.2)
            RoomItem.LABEL -> Spot(left + 1.2, bottom - 0.8 - same)
            else -> Spot(middle + (same % 3 - 1) * 1.5, (top + bottom) / 2)
        }
        val thing = RoomObject(item, at, text = text)
        val placed = if (item.onWall) {
            hang(thing, Spot(left, top + 1.5 + objects.count { it.item.onWall } * 2.5))
        } else inside(thing)
        return copy(objects = objects + placed)
    }

    private fun inside(thing: RoomObject): RoomObject {
        if (contains(thing.at)) return thing
        val left = corners.minOf { it.x }
        val top = corners.minOf { it.y }
        val free = (0..ceil((corners.maxOf { it.x } - left) * 2).toInt()).flatMap { i ->
            (0..ceil((corners.maxOf { it.y } - top) * 2).toInt()).map { k -> Spot(left + 0.25 + i / 2.0, top + 0.25 + k / 2.0) }
        }.filter(::contains)
        return free.minByOrNull { it.to(thing.at) }?.let { thing.copy(at = it) } ?: thing
    }

    /** Brings back the objects that a change of the walls left behind. */
    fun settled() = copy(objects = objects.map { if (it.item.onWall) hang(it, it.at) else inside(it) })

    companion object {
        const val STEP = 0.5
        const val MIN_WALL = 1.0
        const val MAX_WALL = 60.0
        private const val MAX_CORNERS = 24
        private const val SAME = 0.01

        fun snap(value: Double) = (value / STEP).roundToInt() * STEP
    }
}
