package io.github.stevelinux.splsense

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.stevelinux.splsense.core.AlertRule
import io.github.stevelinux.splsense.core.Marker
import io.github.stevelinux.splsense.core.EventRule
import io.github.stevelinux.splsense.core.Place
import io.github.stevelinux.splsense.core.Speed
import io.github.stevelinux.splsense.core.ReverbAnalysis
import io.github.stevelinux.splsense.core.ReverbCapture
import io.github.stevelinux.splsense.core.Signal
import io.github.stevelinux.splsense.core.Weighting
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAudioRecord
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Runs the real engine on a simulated microphone. */
@RunWith(AndroidJUnit4::class)
class MeterEngineTest {
    private val app = ApplicationProvider.getApplicationContext<SplSenseApp>()

    @Before
    fun plugMicrophone() {
        shadowOf(app as Application).grantPermissions(Manifest.permission.RECORD_AUDIO)
        ShadowAudioRecord.setSourceProvider { ToneMicrophone() }
    }

    @After
    fun stopEngine() {
        app.meter.stop()
        await { !app.meter.state.value.running }
    }

    @Test
    fun `calibration corrects the reading, survives a restart and can be removed`() {
        val meter = app.meter
        meter.start()
        await { (meter.state.value.snapshot?.seconds ?: 0.0) > 1 }
        // The tone is 90 dB SPL by the platform definition, before any correction.
        assertEquals(90.0, meter.state.value.snapshot!!.a.leq, 0.1)
        assertNull(meter.state.value.microphone!!.correctionDb)

        meter.capture(Weighting.A)
        await { meter.state.value.captureResult != null }
        val reading = meter.state.value.captureResult!!
        assertTrue(reading.stable)
        assertEquals(90.0, reading.levelDb, 0.1)

        meter.setCorrection(94.0 - reading.levelDb)
        await { meter.state.value.run { microphone?.correctionDb != null && (snapshot?.seconds ?: 0.0) > 1 } }
        assertEquals(94.0, meter.state.value.snapshot!!.a.leq, 0.1)

        meter.stop()
        await { !meter.state.value.running }
        val saved = app.sessions.list().single()
        assertEquals(94.0, saved.summary.laeq, 0.1)
        assertTrue(saved.summary.info.calibrated)

        meter.start()
        await { (meter.state.value.snapshot?.seconds ?: 0.0) > 1 }
        assertEquals(94.0, meter.state.value.snapshot!!.a.leq, 0.1)
        meter.setCorrection(null)
        await { meter.state.value.run { microphone?.correctionDb == null && (snapshot?.seconds ?: 0.0) > 1 } }
        assertEquals(90.0, meter.state.value.snapshot!!.a.leq, 0.1)
    }

    @Test
    fun `threshold alert is counted, announced and saved`() {
        val meter = app.meter
        val announced = java.util.concurrent.CopyOnWriteArrayList<Double>()
        val scope = CoroutineScope(Dispatchers.Default)
        scope.launch(start = CoroutineStart.UNDISPATCHED) { meter.alerts.collect { announced += it } }
        meter.setAlert(AlertSettings(enabled = true, rule = AlertRule(85, 2)))
        meter.start()
        await { (meter.state.value.alert?.secondsAbove ?: 0) >= 4 }
        assertEquals(1, meter.state.value.alert!!.events)
        assertTrue(meter.state.value.alert!!.active)
        await { announced.size == 1 }
        assertEquals(90.0, announced.single(), 0.1)

        // The tone stays below a higher threshold, and counting starts over.
        meter.setAlert(AlertSettings(enabled = true, rule = AlertRule(95, 2)))
        await { meter.state.value.alert?.rule?.thresholdDb == 95 }
        assertEquals(0, meter.state.value.alert!!.events)
        meter.stop()
        await { !meter.state.value.running }
        assertEquals(AlertRule(95, 2), app.sessions.list().single().summary.alert!!.rule)
        scope.cancel()
    }

    @Test
    fun `octave correction and response file change the reading`() {
        val meter = app.meter
        meter.start()
        await { (meter.state.value.snapshot?.seconds ?: 0.0) > 1 }
        val octaves = FrequencyProfile.FLAT.toMutableList().also { it[4] = 5.0 }
        // 1 kHz is the anchor of a response file, so only the octave moves the tone.
        meter.setFrequencyProfile(FrequencyProfile("mic.txt", "20 -10\n1000 3\n20000 8", octaves))
        await { meter.state.value.run { microphone?.frequency?.fileName != null && (snapshot?.seconds ?: 0.0) > 1 } }
        assertEquals(95.0, meter.state.value.snapshot!!.a.leq, 0.2)
        assertTrue(meter.state.value.columns.isNotEmpty())

        val key = meter.state.value.microphone!!.key
        meter.stop()
        await { !meter.state.value.running }
        val saved = app.sessions.list().single().summary
        assertEquals("mic.txt + octaves", saved.info.frequencyCorrection)
        assertEquals(95.0, saved.bands!![15], 0.3)
        assertEquals(octaves, app.settings.frequencyProfile(key).bands)
    }

    @Test
    fun `notes are saved and a third octave correction is applied`() {
        val meter = app.meter
        meter.start()
        await { (meter.state.value.snapshot?.seconds ?: 0.0) > 1 }
        val thirds = List(28) { if (it == 15) 4.0 else 0.0 }
        meter.setFrequencyProfile(FrequencyProfile(bands = thirds))
        await { meter.state.value.run { microphone?.frequency?.hasBands == true && (snapshot?.seconds ?: 0.0) > 3 } }
        assertEquals(94.0, meter.state.value.snapshot!!.a.leq, 0.2)
        meter.mark(Marker(2, "Inizia la musica"))
        meter.mark(Marker(100_000, "Non ancora"))
        await { meter.state.value.markers.isNotEmpty() }
        assertTrue(meter.state.value.hourly!!.hours.any { it != null })
        meter.stop()
        await { !meter.state.value.running }
        val saved = app.sessions.list().single().summary
        assertEquals(listOf(Marker(2, "Inizia la musica")), saved.markers)
        assertEquals("thirds", saved.info.frequencyCorrection)
        assertEquals(thirds, app.settings.frequencyProfile("voice/builtin").bands)
    }

    @Test
    fun `the position is saved, replaced by a better one and forgotten on request`() {
        val meter = app.meter
        fun seconds() = meter.state.value.snapshot?.seconds ?: 0.0
        meter.start()
        await { seconds() > 1 }
        meter.setPlace(Place(45.0, 9.0, 50.0))
        await { seconds() > 4 }
        meter.setPlace(Place(45.5, 9.5, 5.0))
        val at = seconds()
        await { seconds() > at + 3 }
        meter.stop()
        await { !meter.state.value.running }
        assertEquals(Place(45.5, 9.5, 5.0), app.sessions.list().single().summary.place)

        meter.start()
        await { seconds() > 1 }
        assertNull(meter.state.value.place)
        meter.setPlace(Place(45.0, 9.0, 50.0))
        await { seconds() > 4 }
        meter.setPlace(null)
        val now = seconds()
        await { seconds() > now + 3 }
        meter.stop()
        await { !meter.state.value.running }
        val second = app.sessions.list().first()
        assertNull(second.summary.place)
        assertFalse("place" in second.file.readText())
        assertTrue(second.summary.seconds >= 6)
    }

    @Test
    fun `a clap gives a reverberation time`() {
        val claps = ClapMicrophone(0.6)
        ShadowAudioRecord.setSourceProvider { claps }
        val meter = app.meter
        meter.start()
        await { meter.state.value.snapshot != null }
        meter.startReverb()
        await { meter.state.value.reverb == ReverbCapture.Phase.READY }
        await { meter.reverbs.value.isNotEmpty() }
        assertEquals(0.6, ReverbAnalysis.middle(ReverbAnalysis.average(meter.reverbs.value))!!, 0.1)
        await { meter.state.value.reverb == null }
        meter.removeLastReverb()
        assertTrue(meter.reverbs.value.isEmpty())
    }

    @Test
    fun `the event control follows its settings at once`() {
        val meter = app.meter
        meter.start()
        await { (meter.state.value.snapshot?.seconds ?: 0.0) > 3 }
        assertNull(meter.state.value.event)
        meter.setEvent(EventSettings(true, EventRule(1, Weighting.C, 92, audienceC = 1.5)))
        await { meter.state.value.event != null }
        // A 1 kHz tone reads the same in A and C.
        assertEquals(91.5, meter.state.value.event!!.leq, 0.1)
        assertEquals(0.5, meter.state.value.event!!.marginDb, 0.11)
        meter.setEvent(EventSettings())
        await { meter.state.value.event == null }
    }

    @Test
    fun `the held maximum stays until it is cleared`() {
        val microphone = ToneMicrophone()
        ShadowAudioRecord.setSourceProvider { microphone }
        val meter = app.meter
        fun held() = meter.state.value.held?.get(Weighting.A, Speed.FAST) ?: 0.0
        meter.start()
        await { held() > 89 }
        microphone.gain = 0.1
        await { meter.state.value.snapshot!!.a.fast.current < 75 }
        assertEquals(90.0, held(), 0.3)
        meter.resetHold()
        await { held() < 75 }
    }

    @Test
    fun `a sound too weak to measure is not counted and listening goes on`() {
        val claps = ClapMicrophone(0.6, background = 2.6e-3)
        ShadowAudioRecord.setSourceProvider { claps }
        val meter = app.meter
        meter.start()
        await { meter.state.value.snapshot != null }
        meter.startReverb()
        await { meter.state.value.reverbRejected }
        assertTrue(meter.reverbs.value.isEmpty())
        assertNotNull(meter.state.value.reverb)
        meter.cancelReverb()
        await { meter.state.value.run { reverb == null && !reverbRejected } }
    }

    @Test
    fun `the search for the position tells when location is off`() {
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION)
        val manager = app.getSystemService(android.location.LocationManager::class.java)
        val seen = ArrayList<PlaceSearch>()
        val places = ArrayList<Place>()
        shadowOf(manager).setLocationEnabled(false)
        val finder = LocationFinder(app, places::add, seen::add)
        finder.start()
        assertEquals(listOf(PlaceSearch.OFF), seen)
        shadowOf(manager).setLocationEnabled(true)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        finder.start()
        assertEquals(PlaceSearch.SEARCHING, seen.last())
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(121))
        assertEquals(PlaceSearch.NOT_FOUND, seen.last())
        assertTrue(places.isEmpty())
    }

    @Test
    fun `a planned measurement stops by itself and is saved`() {
        app.meter.stopAfterSeconds = { 5 }
        app.meter.start()
        await { !app.meter.state.value.running }
        assertFalse(app.meter.state.value.failed)
        assertEquals(4.0, app.sessions.list().single().summary.seconds.toDouble(), 1.0)
    }

    @Test
    fun `the generator plays, changes and stops`() {
        val generator = app.generator
        generator.start()
        assertTrue(generator.playing.value)
        generator.settings = generator.settings.copy(signal = Signal.TONE)
        generator.stop()
        assertFalse(generator.playing.value)
        generator.start()
        assertTrue(generator.playing.value)
        generator.stop()
    }

    @Test
    fun `a microphone that stops answering is reported`() {
        ShadowAudioRecord.setSourceProvider {
            object : ShadowAudioRecord.AudioRecordSource {
                override fun readInFloatArray(data: FloatArray, offset: Int, size: Int, blocking: Boolean) = -3
            }
        }
        app.meter.start()
        await { !app.meter.state.value.running }
        assertTrue(app.meter.state.value.failed)
        assertFalse(app.meter.state.value.running)
    }

    private fun await(condition: () -> Boolean) {
        val deadline = System.nanoTime() + 20_000_000_000
        while (!condition()) {
            check(System.nanoTime() < deadline) { "Timed out: ${app.meter.state.value}" }
            Thread.sleep(5)
        }
    }

    /** 1 kHz at RMS 2500 of 32768, about ten times faster than real time. */
    private class ToneMicrophone : ShadowAudioRecord.AudioRecordSource {
        private var position = 0
        @Volatile
        var gain = 1.0

        override fun readInFloatArray(data: FloatArray, offset: Int, size: Int, blocking: Boolean): Int {
            for (i in 0 until size) {
                data[offset + i] = (gain * sqrt(2.0) * 2500 / 32768 * sin(2 * PI * position++ / 48)).toFloat()
            }
            Thread.sleep(10)
            return size
        }

        override fun readInDirectBuffer(buffer: ByteBuffer, size: Int, blocking: Boolean) = 0
    }

    /** Quiet noise with a burst every eight seconds that dies away in [reverb] seconds. */
    private class ClapMicrophone(private val reverb: Double, private val background: Double = 1e-5) : ShadowAudioRecord.AudioRecordSource {
        private val random = java.util.Random(4)
        private var position = 0

        override fun readInFloatArray(data: FloatArray, offset: Int, size: Int, blocking: Boolean): Int {
            for (i in 0 until size) {
                val t = position++ % (8 * 48000) / 48000.0
                val decay = 0.1 * 10.0.pow(-3 * t / reverb) + background
                data[offset + i] = (random.nextGaussian() * decay).toFloat()
            }
            Thread.sleep(5)
            return size
        }

        override fun readInDirectBuffer(buffer: ByteBuffer, size: Int, blocking: Boolean) = 0
    }
}
