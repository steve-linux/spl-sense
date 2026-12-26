package io.github.stevelinux.splsense.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Grey picture, one value 0..255 per pixel, row by row. */
class GrayImage(val width: Int, val height: Int, val pixels: IntArray) {
    init {
        require(pixels.size == width * height)
    }

    operator fun get(x: Int, y: Int) = pixels[y * width + x]
}

/** A digit shape scaled to [WIDTH] x [HEIGHT], keeping its proportions. */
class Glyph private constructor(private val values: FloatArray) {
    /** Correlation: 1 for equal shapes, around 0 for unrelated ones. */
    fun similarity(other: Glyph): Float {
        var sum = 0f
        for (i in values.indices) sum += values[i] * other.values[i]
        return sum
    }

    companion object {
        const val WIDTH = 26
        const val HEIGHT = 32

        /** Samples the ink inside a box; [ink] tells whether a pixel belongs to the shape. */
        fun of(left: Int, top: Int, right: Int, bottom: Int, ink: (Int, Int) -> Boolean): Glyph {
            val boxWidth = right - left + 1
            val boxHeight = bottom - top + 1
            // Wider shapes than the canvas are squeezed; no digit is that wide.
            val scale = max(boxHeight / HEIGHT.toFloat(), boxWidth / WIDTH.toFloat())
            val shiftX = (WIDTH - boxWidth / scale) / 2
            val shiftY = (HEIGHT - boxHeight / scale) / 2
            val raw = FloatArray(WIDTH * HEIGHT)
            for (y in 0 until HEIGHT) for (x in 0 until WIDTH) {
                var hits = 0
                for (sub in 0 until 9) {
                    val px = left + ((x + (sub % 3 + 0.5f) / 3 - shiftX) * scale)
                    val py = top + ((y + (sub / 3 + 0.5f) / 3 - shiftY) * scale)
                    if (px >= left && py >= top && px < right + 1 && py < bottom + 1 && ink(px.toInt(), py.toInt())) hits++
                }
                raw[y * WIDTH + x] = hits / 9f
            }
            return Glyph(normalize(blur(raw)))
        }

        /** Softens edges, so that small differences in stroke position still match. */
        private fun blur(source: FloatArray): FloatArray {
            val out = FloatArray(source.size)
            for (y in 0 until HEIGHT) for (x in 0 until WIDTH) {
                var sum = 0f
                for (dy in -1..1) for (dx in -1..1) {
                    val sx = x + dx
                    val sy = y + dy
                    if (sx in 0 until WIDTH && sy in 0 until HEIGHT) {
                        sum += source[sy * WIDTH + sx] * (2 - abs(dx)) * (2 - abs(dy))
                    }
                }
                out[y * WIDTH + x] = sum / 16
            }
            return out
        }

        private fun normalize(source: FloatArray): FloatArray {
            val mean = source.average().toFloat()
            var energy = 0f
            for (v in source) energy += (v - mean) * (v - mean)
            val length = sqrt(energy).coerceAtLeast(1e-6f)
            return FloatArray(source.size) { (source[it] - mean) / length }
        }
    }
}

class DigitTemplate(val digit: Int, val glyph: Glyph)

/** Geometry of seven-segment digits, as on most sound level meters. */
object SevenSegment {
    // Segments a-g: top, upper right, lower right, bottom, lower left, upper left, middle.
    private val LIT = listOf("abcdef", "bc", "abged", "abgcd", "fgbc", "afgcd", "afgedc", "abc", "abcdefg", "abcdfg")
    // 6, 7 and 9 also exist with a different tail.
    private val VARIANTS = listOf(6 to "fgedc", 7 to "fabc", 9 to "abcfg")

    /** Whether the unit-square point ([x], [y]) is lit; [aspect] is width over height. */
    fun lit(segments: String, x: Float, y: Float, aspect: Float, stroke: Float): Boolean {
        val sx = stroke / aspect
        val gap = 0.015f
        val left = x < sx
        val right = x >= 1 - sx
        val inside = x in sx * 0.5f..1 - sx * 0.5f
        val upper = y in stroke * 0.5f + gap..0.5f - gap
        val lower = y in 0.5f + gap..1 - stroke * 0.5f - gap
        return segments.any {
            when (it) {
                'a' -> y < stroke && inside
                'b' -> right && upper
                'c' -> right && lower
                'd' -> y >= 1 - stroke && inside
                'e' -> left && lower
                'f' -> left && upper
                else -> abs(y - 0.5f) < stroke / 2 && inside
            }
        }
    }

    fun segments(digit: Int) = LIT[digit]

    fun templates(): List<DigitTemplate> = buildList {
        val shapes = LIT.mapIndexed { digit, segments -> digit to segments } + VARIANTS
        for ((digit, segments) in shapes) for (aspect in listOf(0.45f, 0.55f, 0.65f)) for (stroke in listOf(0.09f, 0.14f, 0.2f)) {
            val height = 96
            val width = (height * aspect).toInt()
            fun ink(x: Int, y: Int) = lit(segments, (x + 0.5f) / width, (y + 0.5f) / height, aspect, stroke)
            val columns = (0 until width).filter { x -> (0 until height).any { ink(x, it) } }
            val rows = (0 until height).filter { y -> (0 until width).any { ink(it, y) } }
            add(DigitTemplate(digit, Glyph.of(columns.first(), rows.first(), columns.last(), rows.last(), ::ink)))
        }
    }
}

data class DisplayReading(val value: Double, val confidence: Float)

/**
 * Reads the level shown by another sound level meter from a picture of its
 * display. The picture should hold the large digits and little else.
 */
class DisplayReader(private val templates: List<DigitTemplate>) {
    /** Null unless the digits are clear and form a plausible level. */
    fun read(image: GrayImage): DisplayReading? {
        val small = shrink(image)
        val global = otsu(small)
        val local = localMeans(small)
        val contrast = contrast(small)
        if (contrast < MIN_CONTRAST) return null
        var best: DisplayReading? = null
        for (lightDigits in listOf(false, true)) for (adaptive in listOf(false, true)) for (slant in SLANTS) {
            val mask = BooleanArray(small.pixels.size)
            for (y in 0 until small.height) {
                // Straightens digits that lean to the right.
                val shift = (slant * (small.height / 2 - y)).roundToInt()
                for (x in 0 until small.width) {
                    val sx = x + shift
                    if (sx !in 0 until small.width) continue
                    val value = small[sx, y]
                    val threshold = if (adaptive) local[y * small.width + sx] else global
                    val margin = if (adaptive) contrast / 6 else 0
                    mask[y * small.width + x] =
                        if (lightDigits) value > threshold + margin else value < threshold - margin
                }
            }
            val reading = parse(mask, small.width, small.height) ?: continue
            if (reading.confidence > (best?.confidence ?: 0f)) best = reading
        }
        return best
    }

    private class Box(var left: Int, var top: Int, var right: Int, var bottom: Int, var area: Int) {
        val width get() = right - left + 1
        val height get() = bottom - top + 1
        val centerX get() = (left + right) / 2f

        fun include(o: Box) {
            left = min(left, o.left)
            top = min(top, o.top)
            right = max(right, o.right)
            bottom = max(bottom, o.bottom)
            area += o.area
        }
    }

    private fun parse(mask: BooleanArray, width: Int, height: Int): DisplayReading? {
        // The frame of the display reaches the border of the picture, the digits do not.
        val (parts, cut) = components(mask, width, height).filter { it.area >= 6 }.partition {
            it.left > 0 && it.top > 0 && it.right < width - 1 && it.bottom < height - 1
        }
        val line = tallestLine(parts, height) ?: return null
        val top = line.minOf { it.top }
        val bottom = line.maxOf { it.bottom }
        val size = bottom - top + 1
        if (size < height * MIN_DIGIT_HEIGHT) return null

        val (points, strokes) = line.partition {
            it.width < 0.28f * size && it.height < 0.32f * size && it.height > 0.04f * size &&
                it.width < 2 * it.height && it.height < 2.2f * it.width && it.top > bottom - 0.34f * size
        }
        val groups = ArrayList<Box>()
        for (part in strokes.sortedBy { it.left }) {
            val last = groups.lastOrNull()
            val overlap = if (last == null) -1 else min(last.right, part.right) - part.left + 1
            if (last != null && overlap > 0.3f * min(last.width, part.width)) last.include(part)
            else groups += Box(part.left, part.top, part.right, part.bottom, part.area)
        }

        val digits = ArrayList<Pair<Box, Int>>()
        var confidence = 1f
        var unread: Box? = null
        for (group in groups) {
            if (group.height < 0.75f * size) continue
            val previous = digits.lastOrNull()?.first
            if (previous != null && group.left - previous.right > size) break
            val match = classify(Glyph.of(group.left, group.top, group.right, group.bottom) { x, y -> mask[y * width + x] })
            if (match == null) {
                if (digits.isEmpty()) {
                    unread = group
                    continue
                }
                // The unit may follow at a distance. Closer, it is a digit that can't be
                // read, and dropping it would give a wrong value.
                if (group.left - previous!!.right < CLOSE * size) return null
                break
            }
            digits += group to match.first
            confidence = min(confidence, match.second)
        }
        if (digits.size !in 2..4) return null

        val number = digits.fold(0) { acc, d -> acc * 10 + d.second }
        val point = points.firstOrNull { p -> p.centerX > digits.first().first.centerX && p.centerX < digits.last().first.centerX }
        // A digit missing in front changes the value just as much.
        val first = digits.first().first
        val last = digits.last().first
        if (unread != null && first.left - unread.right < CLOSE * size) return null
        val clipped = cut.any {
            it.height in (size / 2)..(size * 5 / 4) && it.width < size && it.top < bottom && it.bottom > top &&
                (it.right < first.left && first.left - it.right < CLOSE * size ||
                    it.left > last.right && it.left - last.right < CLOSE * size)
        }
        if (clipped) return null
        if (points.any { it.centerX > last.centerX && it.centerX < last.right + CLOSE * size }) return null
        val decimals = if (point == null) 0 else digits.count { it.first.centerX > point.centerX }
        val value = level(number, digits.size, decimals) ?: return null
        return DisplayReading(value, confidence)
    }

    /** A faint decimal point is restored from the size of the number. */
    private fun level(number: Int, digits: Int, decimals: Int): Double? = when {
        decimals == 1 -> number / 10.0
        decimals == 2 && digits == 4 -> number / 100.0
        decimals != 0 -> null
        number > LEVELS.endInclusive -> number / 10.0
        else -> number.toDouble()
    }?.takeIf { it in LEVELS }

    private fun classify(glyph: Glyph): Pair<Int, Float>? {
        val scores = FloatArray(10)
        for (t in templates) scores[t.digit] = max(scores[t.digit], glyph.similarity(t.glyph))
        val best = scores.indices.maxByOrNull { scores[it] }!!
        val second = scores.indices.filter { it != best }.maxOf { scores[it] }
        return if (scores[best] >= MIN_SIMILARITY && scores[best] - second >= MIN_LEAD) best to scores[best] else null
    }

    /** Parts sharing the row band that is highest: small captions above or below drop out. */
    private fun tallestLine(parts: List<Box>, height: Int): List<Box>? {
        val tolerance = (height * 0.03f).roundToInt()
        val lines = ArrayList<MutableList<Box>>()
        var end = Int.MIN_VALUE
        for (part in parts.sortedBy { it.top }) {
            if (lines.isEmpty() || part.top > end + tolerance) {
                lines += mutableListOf(part)
                end = part.bottom
            } else {
                lines.last() += part
                end = max(end, part.bottom)
            }
        }
        return lines.maxByOrNull { line -> line.maxOf { it.bottom } - line.minOf { it.top } }
    }

    private fun components(mask: BooleanArray, width: Int, height: Int): List<Box> {
        val seen = BooleanArray(mask.size)
        val stack = IntArray(mask.size)
        val found = ArrayList<Box>()
        for (start in mask.indices) {
            if (!mask[start] || seen[start]) continue
            var depth = 0
            stack[depth++] = start
            seen[start] = true
            val box = Box(width, height, -1, -1, 0)
            while (depth > 0) {
                val at = stack[--depth]
                val x = at % width
                val y = at / width
                box.left = min(box.left, x)
                box.right = max(box.right, x)
                box.top = min(box.top, y)
                box.bottom = max(box.bottom, y)
                box.area++
                for (ny in max(0, y - 1)..min(height - 1, y + 1)) for (nx in max(0, x - 1)..min(width - 1, x + 1)) {
                    val next = ny * width + nx
                    if (mask[next] && !seen[next]) {
                        seen[next] = true
                        stack[depth++] = next
                    }
                }
            }
            found += box
        }
        return found
    }

    /** Averages down to about [WORK_HEIGHT] rows, which also removes sensor noise. */
    private fun shrink(image: GrayImage): GrayImage {
        val factor = (image.height / WORK_HEIGHT.toFloat()).roundToInt().coerceAtLeast(1)
        val width = image.width / factor
        val height = image.height / factor
        return GrayImage(width, height, IntArray(width * height) { i ->
            var sum = 0
            for (dy in 0 until factor) for (dx in 0 until factor) {
                sum += image[i % width * factor + dx, i / width * factor + dy]
            }
            sum / (factor * factor)
        })
    }

    private fun histogram(image: GrayImage) = IntArray(256).also { h -> image.pixels.forEach { h[it.coerceIn(0, 255)]++ } }

    private fun contrast(image: GrayImage): Int {
        val histogram = histogram(image)
        fun percentile(share: Double): Int {
            var seen = 0
            for (v in 0..255) {
                seen += histogram[v]
                if (seen >= image.pixels.size * share) return v
            }
            return 255
        }
        return percentile(0.96) - percentile(0.04)
    }

    private fun otsu(image: GrayImage): Int {
        val histogram = histogram(image)
        val total = image.pixels.size.toDouble()
        val sum = histogram.indices.sumOf { it.toDouble() * histogram[it] }
        var below = 0.0
        var sumBelow = 0.0
        var best = 128
        var bestVariance = -1.0
        for (t in 0 until 255) {
            below += histogram[t]
            sumBelow += t.toDouble() * histogram[t]
            if (below == 0.0 || below == total) continue
            val gap = sumBelow / below - (sum - sumBelow) / (total - below)
            val variance = below * (total - below) * gap * gap
            if (variance > bestVariance) {
                bestVariance = variance
                best = t + 1
            }
        }
        return best
    }

    /** Mean of a large neighbourhood, to cope with shadows and uneven backlights. */
    private fun localMeans(image: GrayImage): IntArray {
        val w = image.width
        val h = image.height
        val sums = LongArray((w + 1) * (h + 1))
        for (y in 0 until h) for (x in 0 until w) {
            sums[(y + 1) * (w + 1) + x + 1] =
                image[x, y] + sums[y * (w + 1) + x + 1] + sums[(y + 1) * (w + 1) + x] - sums[y * (w + 1) + x]
        }
        val r = h * 2 / 5
        return IntArray(w * h) { i ->
            val x0 = max(0, i % w - r)
            val y0 = max(0, i / w - r)
            val x1 = min(w, i % w + r + 1)
            val y1 = min(h, i / w + r + 1)
            val sum = sums[y1 * (w + 1) + x1] - sums[y0 * (w + 1) + x1] - sums[y1 * (w + 1) + x0] + sums[y0 * (w + 1) + x0]
            (sum / ((x1 - x0) * (y1 - y0))).toInt()
        }
    }

    private companion object {
        const val WORK_HEIGHT = 110
        const val MIN_CONTRAST = 25
        const val MIN_DIGIT_HEIGHT = 0.3f
        const val MIN_SIMILARITY = 0.78f
        const val MIN_LEAD = 0.04f

        /** Distance, in digit heights, within which shapes belong to the same number. */
        const val CLOSE = 0.6f
        val SLANTS = listOf(0f, 0.09f, 0.18f)
        val LEVELS = 20.0..140.0
    }
}
