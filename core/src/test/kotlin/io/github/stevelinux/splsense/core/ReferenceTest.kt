package io.github.stevelinux.splsense.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.Random
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** Draws a seven-segment display the way a phone camera would see it. */
private class FakeDisplay(
    val aspect: Float, val stroke: Float, val slant: Float, val light: Boolean,
    val noise: Double, val shade: Double, val showPoint: Boolean = true,
) {
    fun draw(text: String, random: Random): GrayImage {
        val width = 640
        val height = 240
        val digitHeight = 150f
        val digitWidth = digitHeight * aspect
        val pitch = digitWidth + digitHeight * 0.2f
        val count = text.count { it != '.' }
        val left = (width - count * pitch) / 2
        val top = 45f
        val ink = BooleanArray(width * height)
        var index = 0
        for (c in text) {
            if (c == '.') {
                if (showPoint) {
                    val x0 = left + index * pitch - digitHeight * 0.15f
                    for (y in 0 until height) for (x in 0 until width) {
                        val sx = x - slant * (top + digitHeight - y)
                        if (sx in x0..x0 + digitHeight * 0.1f && y.toFloat() in top + digitHeight * 0.9f..top + digitHeight) ink[y * width + x] = true
                    }
                }
                continue
            }
            val x0 = left + index * pitch
            for (y in top.toInt() until (top + digitHeight).toInt()) for (x in 0 until width) {
                val u = (x - slant * (top + digitHeight - y) - x0) / digitWidth
                if (u in 0f..0.9999f && SevenSegment.lit(SevenSegment.segments(c - '0'), u, (y - top) / digitHeight, aspect, stroke)) {
                    ink[y * width + x] = true
                }
            }
            index++
        }
        return GrayImage(width, height, IntArray(width * height) { i ->
            val x = i % width
            val y = i / width
            // Blur over 5 pixels, a shadow from one side, sensor noise and the bezel.
            var hits = 0
            for (d in -2..2) if (x + d in 0 until width && ink[y * width + x + d]) hits++
            val back = if (light) 45.0 else 175.0
            val front = if (light) 200.0 else 60.0
            val bezel = x < 12 || y < 10
            val value = if (bezel) 20.0 else back + (front - back) * hits / 5.0
            (value * (1 - shade * x / width) + random.nextGaussian() * noise).roundToInt().coerceIn(0, 255)
        })
    }
}

class DisplayReaderTest {
    private val reader = DisplayReader(SevenSegment.templates())

    @Test
    fun `seven-segment displays are read in many conditions`() {
        val random = Random(7)
        var right = 0
        var missed = 0
        val wrong = ArrayList<String>()
        repeat(240) {
            val tenths = 300 + random.nextInt(1000)
            val display = FakeDisplay(
                aspect = 0.45f + 0.2f * random.nextFloat(),
                stroke = 0.09f + 0.1f * random.nextFloat(),
                slant = 0.18f * random.nextFloat(),
                light = random.nextBoolean(),
                noise = 12.0 * random.nextDouble(),
                shade = 0.5 * random.nextDouble(),
                showPoint = random.nextInt(5) > 0,
            )
            val text = String.format(Locale.ROOT, "%.1f", tenths / 10.0)
            val read = reader.read(display.draw(text, random))
            when {
                read == null -> missed++
                abs(read.value - tenths / 10.0) < 0.01 -> right++
                else -> wrong += "$text as ${read.value}"
            }
        }
        // A missed picture costs nothing, the next one follows; a wrong value would.
        println("right $right, missed $missed, wrong $wrong")
        assertTrue("wrong: $wrong", wrong.size <= 2)
        assertTrue("right: $right, missed: $missed", right >= 216)
    }

    @Test
    fun `pictures without a level are refused`() {
        val random = Random(3)
        assertNull(reader.read(GrayImage(640, 240, IntArray(640 * 240) { 120 })))
        assertNull(reader.read(GrayImage(640, 240, IntArray(640 * 240) { random.nextInt(256) })))
        val display = FakeDisplay(0.55f, 0.14f, 0f, light = false, noise = 3.0, shade = 0.0)
        assertNull("below any meter", reader.read(display.draw("12.3", random)))
    }
}

class ReferenceComparisonTest {
    private val random = Random(5)

    /** The reference shows a new value twice a second, [lag] late; [misread] of them are wrong. */
    private fun compare(
        offset: Double, lag: Double = 0.0, misread: Double = 0.0, slope: Double = 1.0,
        unrelated: ((Double) -> Double)? = null, level: (Double) -> Double,
    ): ComparisonResult {
        val comparison = ReferenceComparison()
        assertNull(comparison.result())
        for (i in 0..200) {
            val time = 1000 + i / 10.0
            comparison.addPhone(time, slope * level(time) - offset + random.nextGaussian() * 0.2)
            val shown = ((unrelated ?: level)(((time * 2).toInt() / 2.0) - lag) * 10).roundToInt() / 10.0
            comparison.addReference(time, if (random.nextDouble() < misread) shown + 60 else shown)
        }
        return comparison.result()!!
    }

    @Test
    fun `steady sound gives the offset`() {
        val r = compare(offset = 6.3) { 74.0 }
        assertEquals(6.3, r.differenceDb, 0.1)
        assertEquals(74.0, r.referenceDb, 0.1)
        assertNull(r.issue)
    }

    @Test
    fun `varying sound, late display and misread digits still give the offset`() {
        val r = compare(offset = -3.7, lag = 0.8, misread = 0.1) { 75 + 6 * sin(it / 2) }
        assertEquals(-3.7, r.differenceDb, 0.3)
        assertEquals(1.0, r.lagSeconds, 0.35)
        assertNull(r.issue)
    }

    @Test
    fun `unreliable comparisons are flagged`() {
        assertEquals(ComparisonResult.Issue.TOO_QUIET, compare(0.0) { 38.0 }.issue)
        assertEquals(ComparisonResult.Issue.INCONSISTENT, compare(0.0, unrelated = { 72 + 7 * sin(it * 1.7) }) { 70 + 6 * sin(it / 2) }.issue)
        assertEquals(ComparisonResult.Issue.NOT_LINEAR, compare(0.0, slope = 0.6) { 75 + (it - 1010) * 2 }.issue)
    }

    @Test
    fun `a value seen only once does not count`() {
        val comparison = ReferenceComparison()
        for (i in 0..300) {
            comparison.addPhone(i / 10.0, 70.0)
            comparison.addReference(i / 10.0, 60.0 + i % 7)
        }
        assertEquals(0f, comparison.progress)
    }
}
