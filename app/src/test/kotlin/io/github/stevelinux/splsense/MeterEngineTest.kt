package io.github.stevelinux.splsense

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.stevelinux.splsense.core.Weighting
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAudioRecord
import java.nio.ByteBuffer
import kotlin.math.PI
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
        assertEquals(octaves, app.settings.frequencyProfile(key).octaves)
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

        override fun readInFloatArray(data: FloatArray, offset: Int, size: Int, blocking: Boolean): Int {
            for (i in 0 until size) {
                data[offset + i] = (sqrt(2.0) * 2500 / 32768 * sin(2 * PI * position++ / 48)).toFloat()
            }
            Thread.sleep(10)
            return size
        }

        override fun readInDirectBuffer(buffer: ByteBuffer, size: Int, blocking: Boolean) = 0
    }
}
