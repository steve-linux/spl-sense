package io.github.stevelinux.splsense.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val RATE = 48000

class SignalGeneratorTest {
    private fun play(settings: GeneratorSettings, seconds: Int): FloatArray {
        val generator = SignalGenerator(RATE, seed = 1).also { it.settings = settings }
        generator.fill(FloatArray(RATE))
        return FloatArray(seconds * RATE).also(generator::fill)
    }

    private fun levelDb(samples: FloatArray) = 10 * log10(2 * samples.sumOf { it.toDouble() * it } / samples.size)

    @Test
    fun `every signal has the chosen level`() {
        for (signal in listOf(Signal.PINK, Signal.WHITE, Signal.TONE)) {
            assertEquals(signal.name, -20.0, levelDb(play(GeneratorSettings(signal), 20)), 0.3)
        }
        assertEquals(-20.0, levelDb(play(GeneratorSettings(Signal.SWEEP), 10)), 0.3)
        // Noise is held back so that its peaks fit.
        val loud = play(GeneratorSettings(Signal.PINK, levelDb = 0.0), 20)
        assertEquals(-12.0, levelDb(loud), 0.3)
        assertTrue(loud.count { abs(it) >= 1f } < 5)
    }

    @Test
    fun `pink noise is flat in third octaves and white noise rises`() {
        fun bands(signal: Signal): List<Double> {
            val analyzer = SpectrumAnalyzer(RATE, 100.0)
            var frame: SpectrumFrame? = null
            play(GeneratorSettings(signal), 60).toList().chunked(4800).forEach { analyzer.process(it.toFloatArray())?.let { f -> frame = f } }
            return frame!!.averageBands
        }
        val pink = bands(Signal.PINK)
        val mean = pink.average()
        pink.drop(4).forEach { assertEquals(mean, it, 0.7) }
        val white = bands(Signal.WHITE)
        assertEquals(10 * log10(2.0) * 5, white[25] - white[10], 0.7)
    }

    @Test
    fun `tone has the chosen frequency and changes without clicks`() {
        val generator = SignalGenerator(RATE).also { it.settings = GeneratorSettings(Signal.TONE, 440.0, -6.0) }
        val first = FloatArray(RATE).also(generator::fill)
        generator.settings = GeneratorSettings(Signal.TONE, 2000.0, -20.0)
        val second = FloatArray(RATE).also(generator::fill)
        generator.release()
        val last = FloatArray(RATE).also(generator::fill)
        assertTrue(generator.silent)
        val all = first + second + last
        val steepest = 2 * PI * 2000 / RATE * 0.51
        assertTrue((1 until all.size).all { abs(all[it] - all[it - 1]) < steepest })
        val crossings = (RATE / 2 + 1 until RATE).count { first[it] >= 0 && first[it - 1] < 0 }
        assertEquals(220.0, crossings.toDouble(), 1.0)
    }
}

class ReverberationTest {
    /** Noise that falls by 60 dB in [seconds], 1 s after the start, over a constant background. */
    private fun clap(seconds: Double, backgroundDb: Double, seed: Long = 1): FloatArray {
        val random = Random(seed)
        val background = 10.0.pow(backgroundDb / 20) * 0.1
        return FloatArray(7 * RATE) { i ->
            val t = i / RATE.toDouble() - 3
            val decay = if (t < 0) 0.0 else 0.1 * 10.0.pow(-3 * t / seconds)
            (random.nextGaussian() * decay + random.nextGaussian() * background).toFloat()
        }
    }

    private fun measure(room: FloatArray): ReverbResult? {
        val capture = ReverbCapture(RATE)
        for (at in room.indices step 4800) capture.process(room.copyOfRange(at, at + 4800))
        if (capture.phase != ReverbCapture.Phase.DONE) return null
        return ReverbAnalysis.analyze(capture.samples, RATE, capture.clipped)
    }

    @Test
    fun `finds the reverberation time of short and long rooms`() {
        for (seconds in listOf(0.3, 0.8, 2.0)) {
            // One clap of random noise scatters, as in a real room, so several are averaged.
            val average = ReverbAnalysis.average((1L..8L).map { measure(clap(seconds, -60.0, it))!! })
            average.forEachIndexed { i, found ->
                val tolerance = if (i < 2) 0.10 else 0.06
                assertEquals("$seconds s, ${ReverbAnalysis.LABELS[i]} Hz", seconds, found!!, seconds * tolerance)
            }
            assertEquals(seconds, ReverbAnalysis.middle(average)!!, seconds * 0.05)
        }
    }

    @Test
    fun `uses a shorter range or gives up when the noise is high`() {
        val noisy = measure(clap(0.8, -39.0))!!
        assertTrue(noisy.bands.drop(2).all { it.range == DecayRange.T20 })
        assertEquals(0.8, noisy.bands[3].seconds!!, 0.08)
        val tooNoisy = measure(clap(0.8, -31.5))!!
        assertNull(tooNoisy.bands[3].seconds)
        assertTrue(noisy.usable)
        assertFalse(tooNoisy.usable)
        assertNull(ReverbAnalysis.middle(ReverbAnalysis.average(listOf(tooNoisy))))
    }

    @Test
    fun `tells when the decay is not straight`() {
        // Two coupled rooms: a fast decay with a weak, slow one.
        val random = Random(3)
        val room = FloatArray(9 * RATE) { i ->
            val t = i / RATE.toDouble() - 3
            val power = if (t < 0) 0.0 else 10.0.pow(-6 * t / 0.4) + 0.003 * 10.0.pow(-6 * t / 2.5)
            (random.nextGaussian() * (0.1 * sqrt(power) + 1e-5)).toFloat()
        }
        assertFalse(measure(room)!!.bands[4].straight)
        assertTrue(measure(clap(0.8, -60.0))!!.bands[4].straight)
    }

    @Test
    fun `ignores ordinary sounds`() {
        val random = Random(2)
        val room = FloatArray(6 * RATE) { i ->
            val speech = if (i / RATE == 4) 0.01 * sin(2 * PI * 300 * i / RATE) else 0.0
            (0.001 * random.nextGaussian() + speech).toFloat()
        }
        assertNull(measure(room))
    }
}

class DayLevelsTest {
    private val rome = ZoneId.of("Europe/Rome")
    private fun start(hour: Int) = LocalDateTime.of(2026, 6, 10, hour, 0).atZone(rome).toInstant().toEpochMilli()

    @Test
    fun `a steady level gives the known Lden penalty`() {
        val hourly = HourlyLevels(start(9), rome)
        repeat(86400) { hourly.add(it, 50.0) }
        val eu = hourly.levels(DayScheme.EU)
        assertEquals(50.0, eu.night.db!!, 1e-6)
        assertTrue(eu.complete)
        assertEquals(56.4, eu.lden!!, 0.05)
        // 10 lg((14 + 2 * 10^0.5 + 8 * 10) / 24) above the steady level.
        assertEquals(56.22, hourly.levels(DayScheme.ITALY).lden!!, 0.01)
    }

    @Test
    fun `hours belong to the right period`() {
        val hourly = HourlyLevels(start(18), rome)
        // 18 to 23: 60, 60, 70, 70, 40 dB.
        listOf(60.0, 60.0, 70.0, 70.0, 40.0).forEachIndexed { h, db -> repeat(3600) { hourly.add(h * 3600 + it, db) } }
        val italy = hourly.levels(DayScheme.ITALY)
        assertEquals(60.0, italy.day.db!!, 1e-6)
        assertEquals(70.0, italy.evening.db!!, 1e-6)
        assertEquals(40.0, italy.night.db!!, 1e-6)
        assertEquals(7200, italy.day.measuredSeconds)
        assertFalse(italy.complete)
        val eu = hourly.levels(DayScheme.EU)
        assertNull(eu.night.db)
        assertNull(eu.lden)
        assertEquals(40.0, hourly.hours()[22]!!, 1e-6)
        assertNull(hourly.hours()[3])
    }

    @Test
    fun `markers and hours survive the session file`() {
        val info = SessionInfo(start(21), "UNPROCESSED", "built-in", 130.0, true)
        val text = buildString {
            append(SessionCsv.header(info))
            for (second in 0 until 7200) {
                append(SessionCsv.row(SecondRecord(second, if (second < 3600) 60.0 else 45.0, 65.0, 80.0)))
                if (second == 100) append(SessionCsv.marker(Marker(98, "Passa un camion; forte = sì\nsubito")))
                if (second == 200) append(SessionCsv.marker(Marker(200, "")))
            }
        }
        val summary = SessionCsv.summarize(text.lineSequence(), zone = rome)!!
        assertEquals(listOf(Marker(98, "Passa un camion; forte = sì subito"), Marker(200, "")), summary.markers)
        assertEquals(7200, summary.seconds)
        val levels = summary.hourly.levels(DayScheme.ITALY)
        assertEquals(60.0, levels.evening.db!!, 1e-6)
        assertEquals(45.0, levels.night.db!!, 1e-6)
        assertNotNull(summary.curve)
    }
}

class ThirdOctaveCorrectionTest {
    @Test
    fun `third octaves are finer than octaves`() {
        val thirds = MutableList(SpectrumAnalyzer.CENTERS.size) { 0.0 }.also { it[15] = 6.0 }
        val correction = FrequencyCorrection(bands = thirds)
        assertEquals(6.0, correction.gainDb(1000.0), 1e-6)
        assertEquals(0.0, correction.gainDb(1250.0), 0.3)
        assertEquals(0.0, correction.gainDb(500.0), 1e-6)
    }

    @Test
    fun `switching the band width keeps the correction`() {
        val octaves = listOf(1.0, 2.0, 3.0, 4.0, 3.0, 2.0, 1.0, 0.0)
        val thirds = FrequencyCorrection.convert(octaves, toThirds = true)
        assertEquals(28, thirds.size)
        octaves.forEachIndexed { i, db -> assertEquals(db, thirds[3 + 3 * i], 1e-2) }
        FrequencyCorrection.convert(thirds, toThirds = false).forEachIndexed { i, db -> assertEquals(octaves[i], db, 0.3) }
    }
}

class PlacesTest {
    @Test
    fun `map file is well formed and puts longitude first`() {
        val text = Kml.document("SPL <Sense>", listOf(Kml.Point("64 dBA", "Rossi & Bianchi", Place(45.464211, 9.191383, 8.0), LevelStep.of(64.0))))
        val document = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(text.byteInputStream())
        assertEquals("9.191383,45.464211", document.getElementsByTagName("coordinates").item(0).textContent)
        assertEquals("Rossi & Bianchi", document.getElementsByTagName("description").item(0).textContent)
        assertEquals("#LOW", document.getElementsByTagName("styleUrl").item(0).textContent)
    }

    @Test
    fun `coverage compares with the median`() {
        assertEquals(91.0, Coverage.median(listOf(94.0, 90.0, 92.0, 84.0)), 1e-9)
        assertEquals(LevelStep.LOW, Coverage.step(94.0, 91.0))
        assertEquals(LevelStep.HIGH, Coverage.step(84.0, 91.0))
        assertEquals(LevelStep.MEDIUM, LevelStep.of(70.0))
    }

    @Test
    fun `photos are read back and a broken line is skipped`() {
        val photos = listOf(PhotoMark(1, false, "1-ab.jpg"), PhotoMark(2, true, "2-cd.jpg"))
        val lines = sequenceOf("0,60.0,61.0,70.0", "# photo=x", SessionCsv.photo(photos[0]).trim(), "1,60.0,61.0,70.0") +
            SessionCsv.photo(photos[1]).trim()
        assertEquals(photos, SessionCsv.summarize(lines)!!.photos)
    }
}
