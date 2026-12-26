package io.github.stevelinux.splsense.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val RATE = 48000

/** Sine whose RMS sits at [dbfs] relative to digital full scale. */
private fun sine(hz: Double, dbfs: Double, seconds: Double, start: Int = 0): FloatArray {
    val amplitude = sqrt(2.0) * 10.0.pow(dbfs / 20)
    return FloatArray((seconds * RATE).toInt()) {
        (amplitude * sin(2 * PI * hz * (it + start) / RATE)).toFloat()
    }
}

private fun LevelMeter.feed(samples: FloatArray): List<SecondRecord> =
    samples.toList().chunked(4800).flatMap { process(it.toFloatArray()) }

class WeightingTest {
    // Frequency, A, C, class 1 upper and lower tolerance (IEC 61672-1:2013).
    private val table = listOf(
        listOf(31.5, -39.4, -3.0, 1.5, 1.5),
        listOf(63.0, -26.2, -0.8, 1.0, 1.0),
        listOf(125.0, -16.1, -0.2, 1.0, 1.0),
        listOf(250.0, -8.6, 0.0, 1.0, 1.0),
        listOf(500.0, -3.2, 0.0, 1.0, 1.0),
        listOf(1000.0, 0.0, 0.0, 0.7, 0.7),
        listOf(2000.0, 1.2, -0.2, 1.0, 1.0),
        listOf(4000.0, 1.0, -0.8, 1.0, 1.0),
        listOf(8000.0, -1.1, -3.0, 1.5, 2.5),
        listOf(16000.0, -6.6, -8.5, 2.5, 16.0),
    )

    @Test
    fun `A and C curves stay inside class 1 tolerances`() {
        for (rate in listOf(44100, 48000)) {
            val a = WeightingFilter(Weighting.A, rate)
            val c = WeightingFilter(Weighting.C, rate)
            for ((f, targetA, targetC, up, down) in table) {
                val errorA = a.responseDb(f) - targetA
                val errorC = c.responseDb(f) - targetC
                assertTrue("A at $f Hz, $rate: $errorA", errorA in -down..up)
                assertTrue("C at $f Hz, $rate: $errorC", errorC in -down..up)
            }
        }
    }
}

class LevelMeterTest {
    @Test
    fun `CDD reference tones read their nominal level`() {
        val raw = LevelMeter(RATE, Calibration.DEFAULT_OFFSET_UNPROCESSED)
        raw.feed(sine(1000.0, -35.99, 3.0))
        val s = raw.snapshot()!!
        for (w in Weighting.entries) {
            assertEquals(94.0, s[w].leq, 0.05)
            assertEquals(94.0, s[w].fast.current, 0.1)
            assertEquals(94.0, s[w].l50, 0.1)
        }
        assertEquals(97.0, s.lcPeak, 0.1)

        val voice = LevelMeter(RATE, Calibration.DEFAULT_OFFSET_VOICE_RECOGNITION)
        voice.feed(sine(1000.0, -22.35, 3.0))
        assertEquals(90.0, voice.snapshot()!!.a.leq, 0.05)
    }

    @Test
    fun `low tones are attenuated by A but not by Z`() {
        val meter = LevelMeter(RATE, 120.0)
        meter.feed(sine(125.0, -30.0, 3.0))
        val s = meter.snapshot()!!
        assertEquals(90.0 - 16.1, s.a.leq, 0.3)
        assertEquals(90.0, s.z.leq, 0.05)
    }

    @Test
    fun `decay follows the Fast and Slow time constants`() {
        val meter = LevelMeter(RATE, 120.0)
        meter.feed(sine(1000.0, -20.0, 5.5))
        meter.feed(FloatArray(RATE / 2))
        val s = meter.snapshot()!!
        // An exponential detector falls 4.34 dB per time constant.
        assertEquals(100 - 4.343 * 0.5 / 0.125, s.z.fast.current, 0.2)
        assertEquals(100 - 4.343 * 0.5 / 1.0, s.z.slow.current, 0.2)
    }

    @Test
    fun `Leq averages energy, percentiles split the time`() {
        val meter = LevelMeter(RATE, 120.0)
        meter.feed(sine(1000.0, -60.0, 10.5))
        val records = meter.feed(sine(1000.0, -30.0, 10.0))
        val s = meter.snapshot()!!
        assertEquals(20.0, s.seconds, 0.001)
        assertEquals(90 - 3.0, s.z.leq, 0.1)
        assertEquals(90.0, s.z.l10, 0.2)
        assertEquals(60.0, s.z.l90, 0.2)
        assertEquals(60.0, s.z.fast.min, 0.2)
        assertEquals(90.0, s.z.fast.max, 0.2)
        assertEquals(10, records.size)
        assertEquals(90.0, records.last().laeq, 0.1)
    }

    @Test
    fun `clipping and muted microphone are reported`() {
        val meter = LevelMeter(RATE, 120.0)
        assertNull(meter.snapshot())
        meter.feed(FloatArray(RATE) { 1f })
        assertTrue(meter.snapshot()!!.clipping)
        assertFalse(meter.snapshot()!!.muted)
        meter.feed(FloatArray(2 * RATE))
        assertFalse(meter.snapshot()!!.clipping)
        assertTrue(meter.snapshot()!!.muted)
    }
}

class DoseTest {
    @Test
    fun `eight hours at the criterion is a full dose`() {
        for (standard in DoseStandard.entries) {
            val full = DoseMeter(standard).apply { add(standard.criterionDb, EIGHT_HOURS) }
            assertEquals(100.0, full.percent, 1e-6)
            val louder = DoseMeter(standard)
                .apply { add(standard.criterionDb + standard.exchangeDb, EIGHT_HOURS / 2) }
            assertEquals(100.0, louder.percent, 1e-6)
            val quiet = DoseMeter(standard).apply { add(70.0, EIGHT_HOURS) }
            assertEquals(0.0, quiet.percent, 0.0)
        }
        assertEquals(82.0, dailyExposure(85.0, EIGHT_HOURS / 2), 0.02)
    }
}

class CalibrationTest {
    @Test
    fun `corrected offset makes the meter agree with the reference`() {
        val capture = CalibrationCapture(4)
        repeat(4) { capture.add(88.5) }
        assertTrue(capture.done)
        val reading = capture.result()
        assertTrue(reading.stable)
        val offset = Calibration.correctedOffset(120.0, reading.levelDb, 94.0)
        assertEquals(125.5, offset, 1e-9)
    }

    @Test
    fun `unsteady source is flagged`() {
        val capture = CalibrationCapture(4)
        listOf(80.0, 86.0, 79.0, 90.0).forEach(capture::add)
        assertFalse(capture.result().stable)
    }
}

class SpectrumTest {
    @Test
    fun `tone lands in its band at the right level`() {
        for ((hz, band) in listOf(63.0 to "63", 1000.0 to "1k", 7900.0 to "8k")) {
            val frame = SpectrumAnalyzer(RATE, 120.0).process(sine(hz, -30.0, 1.0))!!
            val index = SpectrumAnalyzer.LABELS.indexOf(band)
            assertEquals(index, frame.bands.indices.maxByOrNull { frame.bands[it] })
            assertEquals(90.0, frame.bands[index], 0.3)
            assertTrue(abs(frame.dominantHz - hz) < 0.5)
            val octave = FrequencyCorrection.OCTAVE_LABELS.indexOf(band)
            assertEquals(90.0, frame.averageOctaves()[octave], 0.3)
            val row = frame.column.indices.maxByOrNull { frame.column[it] }!!
            val rowHz = 20 * 1000.0.pow((row + 0.5) / SpectrumAnalyzer.ROWS)
            assertEquals(1.0, rowHz / hz, 0.05)
        }
    }
}

class SessionCsvTest {
    private val info = SessionInfo(1234L, "UNPROCESSED", "USB = mic\n2", 130.0, true, "umik.txt")

    @Test
    fun `summary is rebuilt from the file`() {
        val text = SessionCsv.header(info) +
            SessionCsv.row(SecondRecord(0, 60.0, 65.0, 80.0)) +
            SessionCsv.row(SecondRecord(1, 90.0, 92.0, 105.0)) +
            "2,61" // interrupted write
        val s = SessionCsv.summarize(text.lineSequence())!!
        assertEquals(info.copy(device = "USB = mic 2"), s.info)
        assertEquals(2, s.seconds)
        assertEquals(87.0, s.laeq, 0.05)
        assertEquals(92.0, s.lafMax, 0.0)
        assertEquals(105.0, s.lcPeak, 0.0)
        assertEquals(90.0, s.l10, 0.0)
        assertEquals(60.0, s.l90, 0.0)
        assertNull(s.bands)
        val bands = SpectrumAnalyzer.LABELS.indices.map { 30.0 + it }
        val finished = SessionCsv.header(info) + SessionCsv.row(SecondRecord(0, 60.0, 65.0, 80.0)) +
            SessionCsv.footer(bands, AlertStatus(AlertRule(85, 5), active = true, events = 2, secondsAbove = 40))
        val read = SessionCsv.summarize(finished.lineSequence())!!
        assertEquals(bands, read.bands)
        assertEquals(AlertStatus(AlertRule(85, 5), events = 2, secondsAbove = 40), read.alert)
        assertNull(s.alert)
        assertNull(SessionCsv.summarize(SessionCsv.header(info).lineSequence()))
    }

    @Test
    fun `long sessions keep a bounded curve`() {
        val rows = (0 until 5000).asSequence().map { SessionCsv.row(SecondRecord(it, 70.0, 71.0, 80.0)).trim() }
        val s = SessionCsv.summarize(rows)!!
        assertEquals(5000, s.seconds)
        assertTrue(s.curve.size in 300..600)
        assertEquals(70.0, s.curve.last(), 0.01)
    }
}

class FrequencyCorrectionTest {
    @Test
    fun `microphone files in common dialects are read`() {
        val umik = "\"Sens Factor =-1.378dB, SERNO: 7001234\"\n10.054\t-4.2712\n1000.0\t0.0\n20016.816\t2.5"
        val spaces = "* comment\n  20 -3.0 12.5\n 1000 0.0 0\n20000 4"
        val csv = "Freq(Hz),SPL(dB)\n20,-3.0\n1000,0.0\n20000,4.0"
        val comma = "20,5 -3,0\n1000,0 0,0\n20000,0 4,0"
        assertEquals(-4.2712, MicrophoneFile.parse(umik)!!.at(5.0), 1e-9)
        assertEquals(3, MicrophoneFile.parse(spaces)!!.size)
        assertEquals(-3.0, MicrophoneFile.parse(csv)!!.at(20.0), 1e-9)
        val decimal = MicrophoneFile.parse(comma)!!
        assertEquals(20.5, decimal.lowest, 1e-9)
        assertEquals(-3.0, decimal.at(20.5), 1e-9)
        assertNull(MicrophoneFile.parse("hello\nworld"))
        assertNull(MicrophoneFile.parse(""))
    }

    @Test
    fun `microphone response is inverted relative to 1 kHz`() {
        val file = MicrophoneFile.parse("100 -5\n1000 2\n10000 8")!!
        val correction = FrequencyCorrection(file)
        assertEquals(0.0, correction.gainDb(1000.0), 1e-9)
        assertEquals(7.0, correction.gainDb(100.0), 1e-9)
        assertEquals(-6.0, correction.gainDb(10000.0), 1e-9)
        assertTrue(FrequencyCorrection(octaves = List(8) { 0.0 }).isFlat)
        assertFalse(correction.isFlat)
    }

    @Test
    fun `filtered tones come out at the corrected level`() {
        val octaves = listOf(6.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, -4.0)
        val correction = FrequencyCorrection(octaves = octaves)
        for ((hz, expected) in listOf(63.0 to 6.0, 1000.0 to 0.0, 8000.0 to -4.0)) {
            val filter = CorrectionFilter(correction, RATE)
            val meter = LevelMeter(RATE, 120.0)
            sine(hz, -30.0, 3.0).toList().chunked(4800).forEach {
                meter.process(filter.process(it.toFloatArray()))
            }
            // The filter resolves about 25 Hz, which rounds off the corner of the curve at 63 Hz.
            assertEquals("$hz Hz", 90 + expected, meter.snapshot()!!.z.leq, 0.5)
        }
    }

    @Test
    fun `flat filter only delays, whatever the block size`() {
        val filter = CorrectionFilter(FrequencyCorrection(), RATE)
        val input = sine(440.0, -20.0, 0.5)
        val output = input.toList().chunked(1234).flatMap { filter.process(it.toFloatArray()).toList() }
        for (i in 0 until input.size - CorrectionFilter.DELAY) {
            assertEquals(input[i], output[i + CorrectionFilter.DELAY], 1e-5f)
        }
        assertTrue(filter.process(FloatArray(12000)).isNotEmpty())
        assertTrue(filter.process(FloatArray(1000)).all { abs(it) < 1e-6f })
    }
}

class AlertMonitorTest {
    private fun AlertMonitor.feed(vararg levels: Int) = levels.map { add(it.toDouble()) }

    @Test
    fun `an event needs the whole hold time`() {
        val monitor = AlertMonitor(AlertRule(85, 3))
        assertEquals(listOf(false, false, false, false, false, true, false), monitor.feed(86, 90, 84, 85, 85, 85, 99))
        assertEquals(AlertStatus(AlertRule(85, 3), active = true, events = 1, secondsAbove = 6), monitor.status)
    }

    @Test
    fun `a level hovering around the threshold is one event`() {
        val monitor = AlertMonitor(AlertRule(85, 1))
        assertEquals(1, monitor.feed(86, 84, 86, 84, 84, 86).count { it })
        assertTrue(monitor.status.active)
        monitor.feed(84, 84, 84)
        assertFalse(monitor.status.active)
        assertEquals(1, monitor.feed(90).count { it })
        assertEquals(2, monitor.status.events)
    }
}

class FftTraceTest {
    private fun lines(vararg tones: Pair<Double, Double>, noise: Double = 0.0): FloatArray {
        val random = java.util.Random(2)
        val signal = FloatArray(RATE) { i ->
            (tones.sumOf { (hz, dbfs) -> sqrt(2.0) * 10.0.pow(dbfs / 20) * sin(2 * PI * hz * i / RATE) } +
                noise * random.nextGaussian()).toFloat()
        }
        return SpectrumAnalyzer(RATE, 120.0).process(signal)!!.lines
    }

    @Test
    fun `tones show their frequency and level`() {
        // On a line, between two lines, and a weak neighbour.
        val lines = lines(1001.953125 to -30.0, 3000.9 to -40.0, 3100.0 to -55.0, noise = 1e-4)
        val peaks = FftTrace.peaks(lines, 20.0, 20000.0, 5)
        assertEquals(3, peaks.size)
        for ((peak, expected) in peaks.zip(listOf(1001.95 to 90.0, 3000.9 to 80.0, 3100.0 to 65.0))) {
            assertEquals(expected.first, peak.hz, 0.5)
            assertEquals(expected.second, peak.db, 0.3)
        }
        val curve = FftTrace.columns(lines, 20.0, 20000.0, 500)
        assertEquals(90.0, curve.max().toDouble(), 0.1)
        assertEquals(1, FftTrace.peaks(lines, 2000.0, 3050.0, 5).size)
    }

    @Test
    fun `narrow ranges are drawn smoothly`() {
        val lines = lines(100.0 to -30.0)
        val zoomed = FftTrace.columns(lines, 90.0, 110.0, 400)
        val steps = zoomed.toList().zipWithNext { a, b -> abs(a - b) }
        assertEquals(90.0, zoomed.max().toDouble(), 1.5)
        assertTrue("largest step ${steps.max()}", steps.max() < 3)
    }

    @Test
    fun `average settles while the maximum stays`() {
        val trace = FftTrace(1.0)
        trace.add(floatArrayOf(100f, 1f))
        repeat(60) { trace.add(floatArrayOf(1f, 1f)) }
        assertEquals(1f, trace.average[0], 0.01f)
        assertEquals(100f, trace.highest[0], 0f)
        val live = FftTrace(0.0)
        live.add(floatArrayOf(100f))
        live.add(floatArrayOf(4f))
        assertEquals(4f, live.average[0], 0f)
    }
}
