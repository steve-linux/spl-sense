package io.github.stevelinux.splsense

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.stevelinux.splsense.core.AlertRule
import io.github.stevelinux.splsense.core.AlertStatus
import io.github.stevelinux.splsense.core.BandDecay
import io.github.stevelinux.splsense.core.CalibrationReading
import io.github.stevelinux.splsense.core.ComparisonResult
import io.github.stevelinux.splsense.core.DayScheme
import io.github.stevelinux.splsense.core.DecayRange
import io.github.stevelinux.splsense.core.EventRule
import io.github.stevelinux.splsense.core.HourlyLevels
import io.github.stevelinux.splsense.core.LevelMeter
import io.github.stevelinux.splsense.core.Marker
import io.github.stevelinux.splsense.core.Place
import io.github.stevelinux.splsense.core.ReverbCapture
import io.github.stevelinux.splsense.core.ReverbResult
import io.github.stevelinux.splsense.core.RollingLeq
import io.github.stevelinux.splsense.core.RoomItem
import io.github.stevelinux.splsense.core.RoomShape
import io.github.stevelinux.splsense.core.RoomSketch
import io.github.stevelinux.splsense.core.SecondRecord
import io.github.stevelinux.splsense.core.SessionInfo
import io.github.stevelinux.splsense.core.Snapshot
import io.github.stevelinux.splsense.core.SpectrumAnalyzer
import io.github.stevelinux.splsense.core.SpectrumFrame
import io.github.stevelinux.splsense.core.Speed
import io.github.stevelinux.splsense.core.Spot
import io.github.stevelinux.splsense.core.Weighting
import io.github.stevelinux.splsense.ui.AutoCalibration
import io.github.stevelinux.splsense.ui.AutoCalibrationContent
import io.github.stevelinux.splsense.ui.AutoPhotoLimiter
import io.github.stevelinux.splsense.ui.CalibrationScreen
import io.github.stevelinux.splsense.ui.CameraScreen
import io.github.stevelinux.splsense.ui.EventCard
import io.github.stevelinux.splsense.ui.EventPanel
import io.github.stevelinux.splsense.ui.HistoryScreen
import io.github.stevelinux.splsense.ui.LevelDisplay
import io.github.stevelinux.splsense.ui.LocationPanel
import io.github.stevelinux.splsense.ui.MeasureScreen
import io.github.stevelinux.splsense.ui.MonitorTool
import io.github.stevelinux.splsense.ui.ObjectLibrary
import io.github.stevelinux.splsense.ui.OverlayOptionsPanel
import io.github.stevelinux.splsense.ui.PeakHold
import io.github.stevelinux.splsense.ui.PlanContent
import io.github.stevelinux.splsense.ui.ReverbContent
import io.github.stevelinux.splsense.ui.SpectrumScreen
import io.github.stevelinux.splsense.ui.SplSenseScreen
import io.github.stevelinux.splsense.ui.SplSenseTheme
import io.github.stevelinux.splsense.ui.label
import io.github.stevelinux.splsense.ui.loadPicture
import io.github.stevelinux.splsense.ui.markLabels
import io.github.stevelinux.splsense.ui.overlayText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Shows every screen with realistic data and saves it to build/screenshots. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "+it-night")
class ScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app get() = compose.activity.application as SplSenseApp

    @Test
    fun `navigation reaches every tab`() {
        compose.setContent { SplSenseTheme { SplSenseScreen(app) } }
        compose.onNodeWithTag("level").assertTextEquals("–")
        save("start")
        compose.onNodeWithText("Spettro").performClick()
        compose.onNodeWithText("Avvia una misura per vedere lo spettro.").assertIsDisplayed()
        compose.onNodeWithText("Storico").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Strumenti").performClick()
        compose.onNodeWithText("Generatore").performClick()
        compose.onNodeWithText("Tono").performClick()
        save("generator")
        compose.onNodeWithText("Giorno e notte").performClick()
        compose.onNodeWithText("24 h").performClick()
        assertEquals(24, app.settings.autoStopHours)
        compose.onNodeWithText("Misura").performClick()
        compose.onNodeWithText("Strumenti").performClick()
        compose.onNodeWithText("Ferma da sola dopo").assertIsDisplayed()
        compose.onNodeWithText("Calibrazione").performClick()
        compose.onNodeWithText("Automatico (scelto da Android)").assertIsDisplayed()
    }

    @Test
    fun measure() {
        val state = measured(94.0)
        show { MeasureScreen(state, Weighting.A, Speed.FAST, LevelDisplay.ARC, AlertSettings(), {}, {}, {}, {}, {}, {}) }
        compose.onNodeWithText("Ferma e salva").assertIsDisplayed()
        save("measure")
        compose.onNodeWithText("LEX,8h").performScrollTo()
        save("measure-bottom")
    }

    @Test
    @Config(qualifiers = "+notnight")
    fun measureLight() {
        val state = measured(74.0)
        show { MeasureScreen(state, Weighting.C, Speed.SLOW, LevelDisplay.ARC, AlertSettings(), {}, {}, {}, {}, {}, {}) }
        save("measure-light")
    }

    @Test
    @Config(qualifiers = "+w320dp-h640dp", fontScale = 1.3f)
    fun measureSmallScreenLargeText() {
        val state = measured(108.0)
        show { MeasureScreen(state, Weighting.A, Speed.FAST, LevelDisplay.ARC, AlertSettings(), {}, {}, {}, {}, {}, {}) }
        save("measure-small")
    }

    @Test
    fun `every display can be chosen and the choice is kept`() {
        val state = measured(112.0)
        var display by mutableStateOf(LevelDisplay.ARC)
        show {
            MeasureScreen(state, Weighting.A, Speed.FAST, display, AlertSettings(), {}, {}, { display = it }, {}, {}, {})
        }
        for (label in listOf("Ago", "Grande", "Barre", "Andamento", "Tabella")) {
            compose.onNodeWithText(label).performScrollTo().performClick()
            compose.waitForIdle()
            save("display-$label")
        }
        assertEquals(LevelDisplay.TABLE, display)
        app.settings.display = display
        assertEquals(LevelDisplay.TABLE, Settings(app).display)
    }

    @Test
    @Config(qualifiers = "+w411dp-h1500dp")
    fun eventControl() {
        fun levels(vararg parts: Pair<Int, Double>) =
            RollingLeq().apply { for ((seconds, db) in parts) repeat(seconds) { add(db, db + 8) } }
        var event by mutableStateOf(EventSettings())
        var state by mutableStateOf(measured(112.0))
        show { Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
            if (event.enabled) EventCard(state, event)
            EventPanel(event, state) { event = it }
        } }
        compose.onNodeWithText("Controlla il livello medio").performClick()
        compose.onNodeWithText("5 min").performClick()
        assertEquals(EventSettings(true, EventRule(windowMinutes = 5)), event)

        // Desk, then audience: the later sound is 4 dB louder.
        fun later(seconds: Int, by: Double) {
            val last = state.trace.last()
            val more = List(seconds * 10) {
                last.copy(
                    seconds = last.seconds + (it + 1) / 10.0,
                    a = last.a.copy(block = 90 + by), c = last.c.copy(block = 95 + by / 2),
                )
            }
            state = state.copy(snapshot = more.last(), trace = (state.trace + more).takeLast(600))
            compose.waitForIdle()
        }
        compose.onNodeWithText("1. Misura in regia").performClick()
        compose.onNodeWithText("Tieni fermo il telefono per 10 secondi").assertIsDisplayed()
        later(11, 0.0)
        compose.onNodeWithText("In regia: 90,0 dBA, 95,0 dBC", substring = true).assertIsDisplayed()
        compose.onNodeWithText("2. Misura dal pubblico").performClick()
        later(11, 4.0)
        assertEquals(4.0, event.rule.audienceA, 1e-9)
        assertEquals(2.0, event.rule.audienceC, 1e-9)
        app.settings.event = event
        assertEquals(event, Settings(app).event)
        compose.onNodeWithText("Azzera la differenza").performClick()
        assertEquals(0.0, event.rule.audienceA, 0.0)
        assertEquals(0.0, event.rule.audienceC, 0.0)
        event = app.settings.event

        state = state.copy(event = levels(240 to 87.0, 60 to 92.0).status(event.rule))
        save("event")
        compose.onNodeWithText("superi il limite tra", substring = true).assertIsDisplayed()
        state = state.copy(event = levels(300 to 96.0).status(event.rule))
        compose.onNodeWithText("Margine -5,0 dB").assertIsDisplayed()
        save("event-over")
    }

    @Test
    fun eventOnMeasureScreen() {
        val event = EventSettings(true, EventRule(15, Weighting.A, 100, audienceA = 3.0))
        val status = RollingLeq().apply { repeat(900) { add(95.0, 103.0) } }.status(event.rule)
        val state = measured(128.0).copy(event = status)
        var display by mutableStateOf(LevelDisplay.LARGE)
        show {
            MeasureScreen(state, Weighting.A, Speed.FAST, display, AlertSettings(), {}, {}, {}, {}, {}, {}, event = event)
        }
        for (each in listOf(LevelDisplay.LARGE, LevelDisplay.NEEDLE, LevelDisplay.BARS)) {
            display = each
            save("event-$each")
        }
    }

    @Test
    @Config(fontScale = 1.15f)
    fun `messages that come and go leave the controls in place`() {
        val rule = EventRule(1, Weighting.A, 95)
        val calm = measured(128.0)
        fun event(vararg parts: Pair<Int, Double>) =
            RollingLeq().apply { for ((seconds, db) in parts) repeat(seconds) { add(db, db) } }.status(rule)
        var state by mutableStateOf(calm.copy(event = event(5 to 80.0)))
        show {
            MeasureScreen(
                state, Weighting.A, Speed.FAST, LevelDisplay.ARC, AlertSettings(), {}, {}, {}, {}, {}, {},
                peakHold = PeakHold.FIXED, event = EventSettings(true, rule),
            )
        }
        val camera = compose.onNodeWithText("Foto o video con il livello")
        val place = camera.fetchSemanticsNode().positionInRoot
        save("steady-calm")
        compose.onNodeWithText("Ferma e salva").assertIsDisplayed()
        val alert = AlertStatus(AlertRule(85, 5), active = true, events = 1, secondsAbove = 9)
        for (each in listOf(
            calm.copy(event = event(40 to 90.0, 10 to 99.0), alert = alert),
            calm.copy(event = event(80 to 104.0), snapshot = calm.snapshot!!.copy(clipping = true)),
            calm.copy(event = event(60 to 97.0, 10 to 60.0)),
            calm.copy(event = event(80 to 60.0), snapshot = calm.snapshot!!.copy(muted = true)),
        )) {
            state = each
            compose.waitForIdle()
            assertEquals(place, camera.fetchSemanticsNode().positionInRoot)
        }
        state = calm.copy(event = event(40 to 90.0, 10 to 99.0), alert = alert)
        save("steady-alert")
        compose.onNodeWithText("Ferma e salva").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "+w800dp-h340dp-land")
    fun `the button scrolls with the page on a phone on its side`() {
        show { MeasureScreen(measured(128.0), Weighting.A, Speed.FAST, LevelDisplay.ARC, AlertSettings(), {}, {}, {}, {}, {}, {}) }
        compose.onNodeWithText("Ferma e salva").performScrollTo().assertIsDisplayed()
        save("measure-land")
    }

    @Test
    fun `labels of near marks are joined`() {
        fun labels(vararg at: Float) = markLabels(at.toList(), 100f, 2f, { "F${it + 1}" }) { it.length * 5f }
        assertEquals(listOf("F1" to 5f, "F2" to 45f), labels(10f, 50f))
        assertEquals(listOf("F1" to 5f, "F2–F4" to 41.5f, "F5" to 90f), labels(10f, 50f, 54f, 58f, 100f))
        // A joined label is wider and may reach the one before.
        assertEquals(listOf("F1–F3" to 21.5f), labels(25f, 41f, 43f))
        assertEquals(emptyList<Any>(), labels())
    }

    @Test
    fun peakHold() {
        val all = measured(112.0)
        val top = all.trace.maxOf { it.a.fast.current }
        var held = HeldLevels.after(null, all.trace.first())
        all.trace.forEach { held = HeldLevels.after(held, it) }
        val state = all.copy(held = held)
        assertEquals(top, PeakHold.FIXED.level(state, Weighting.A, Speed.FAST)!!, 0.0)
        assertEquals(null, PeakHold.OFF.level(state, Weighting.A, Speed.FAST))
        assertEquals(
            state.trace.takeLast(30).maxOf { it.c.slow.current }, PeakHold.S3.level(state, Weighting.C, Speed.SLOW)!!, 0.0,
        )
        var hold by mutableStateOf(PeakHold.S3)
        var display by mutableStateOf(LevelDisplay.ARC)
        var cleared = 0
        show {
            MeasureScreen(
                state, Weighting.A, Speed.FAST, display, AlertSettings(), {}, {}, {}, {}, {}, {},
                peakHold = hold, onPeakHold = { hold = it }, onResetHold = { cleared++ },
            )
        }
        compose.onNodeWithText("Tieni il massimo: 3 s").performClick()
        compose.onNodeWithText("fisso").performClick()
        assertEquals(PeakHold.FIXED, hold)
        for (each in listOf(LevelDisplay.ARC, LevelDisplay.NEEDLE, LevelDisplay.LARGE, LevelDisplay.BARS)) {
            display = each
            compose.waitForIdle()
            save("hold-$each")
        }
        compose.onNodeWithText("Azzera").performClick()
        compose.waitForIdle()
        assertEquals(1, cleared)
        display = LevelDisplay.ARC
        compose.onNodeWithTag("level", useUnmergedTree = true).performTouchInput { click() }
        assertEquals(2, cleared)
        app.settings.peakHold = hold
        assertEquals(PeakHold.FIXED, Settings(app).peakHold)
    }

    @Test
    @Config(qualifiers = "+w320dp-h640dp-notnight", fontScale = 1.3f)
    fun displaysOnSmallScreenWithLargeText() {
        val state = measured(100.0)
        var display by mutableStateOf(LevelDisplay.TABLE)
        show {
            MeasureScreen(state, Weighting.A, Speed.FAST, display, AlertSettings(), {}, {}, {}, {}, {}, {})
        }
        for (each in LevelDisplay.entries) {
            display = each
            compose.waitForIdle()
            save("small-$each")
        }
    }

    @Test
    fun spectrum() {
        val state = measured(80.0, tone = 0.05)
        show { SpectrumScreen(state) {} }
        compose.onNodeWithText("Spettrogramma, ultimi 60 secondi").performScrollTo()
        save("spectrum")
        compose.onNodeWithText("FFT").performScrollTo().performClick()
        compose.onNodeWithText("Mantieni i massimi").performScrollTo().performClick()
        compose.onNodeWithText("Spettro FFT (dBZ)").performScrollTo()
        save("fft")
        compose.onNodeWithText("Toni principali").performScrollTo()
        // The only tone in the test noise.
        compose.onNodeWithText("440,", substring = true).assertExists()
        save("fft-peaks")
    }

    @Test
    fun alert() {
        val state = measured(112.0).copy(alert = AlertStatus(AlertRule(75, 5), active = true, events = 3, secondsAbove = 41))
        var settings by mutableStateOf(AlertSettings(rule = AlertRule(75, 5)))
        show {
            MeasureScreen(
                state, Weighting.A, Speed.FAST, LevelDisplay.ARC, settings, {}, {}, {}, { settings = it }, {}, {},
            )
        }
        compose.onNodeWithText("Oltre la soglia di 75 dBA").assertIsDisplayed()
        compose.onNodeWithText("Avvisa a 75 dBA").performScrollTo().performClick()
        assertTrue(settings.enabled)
        compose.onNodeWithText("30 s").performScrollTo().performClick()
        assertEquals(30, settings.rule.holdSeconds)
        compose.onNodeWithText("Fai anche vibrare").performScrollTo()
        save("alert")
    }

    @Test
    fun calibration() {
        val state = measured(80.0).copy(captureResult = CalibrationReading(88.2, 2.4))
        show { CalibrationScreen(state, Weighting.A, app.meter, null, {}, {}) }
        save("calibration")
        compose.onNodeWithText("Applica la correzione").performScrollTo()
        compose.onNodeWithText("Misurati 88,2 dB, correzione +7,3 dB").assertIsDisplayed()
        save("calibration-result")
        compose.onNodeWithText("Correggi per bande").performScrollTo().performClick()
        compose.onNodeWithText("Azzera").performScrollTo().assertIsDisplayed()
        save("calibration-bands")
        compose.onNodeWithText("Terzi d'ottava").performScrollTo().performClick()
        compose.onNodeWithText("31.5").performScrollTo()
        save("calibration-thirds")
    }

    @Test
    fun automaticCalibration() {
        val state = measured(100.0)
        var phase by mutableStateOf<AutoCalibration>(AutoCalibration.Aiming)
        var applied: Double? = null
        show {
            AutoCalibrationContent(
                state, Weighting.A, Speed.SLOW, phase, 73.6, false, 1f, {}, {}, {}, {}, {}, { applied = it }, {}, {},
            ) { Box(Modifier.fillMaxSize().background(Color.DarkGray)) }
        }
        save("auto-aim")
        phase = AutoCalibration.Comparing(0.4f)
        save("auto-run")
        phase = AutoCalibration.Finished(ComparisonResult(6.4, 0.3, 73.6, 0.6, null))
        save("auto-ok")
        compose.onNodeWithText("Applica la correzione").performClick()
        assertEquals(6.4, applied!!, 0.0)
        phase = AutoCalibration.Finished(ComparisonResult(6.4, 3.0, 73.6, 0.6, ComparisonResult.Issue.INCONSISTENT))
        save("auto-bad")
        compose.onNodeWithText("Applica la correzione").assertDoesNotExist()
    }

    @Test
    fun cameraAsksForPermission() {
        show {
            CameraScreen(
                MeterState(), Weighting.A, Speed.FAST, {}, {}, OverlayOptions(), {}, AlertSettings(), {},
                app.meter.alerts, false, {}, { _, _, _, _ -> false },
            )
        }
        compose.onNodeWithText("Serve la fotocamera").assertIsDisplayed()
        save("camera-permission")
    }

    @Test
    @Config(qualifiers = "+w400dp-h1500dp")
    fun overlayOptions() {
        val state = measured(94.0).copy(alert = AlertStatus(AlertRule(75, 1), events = 2))
        var options by mutableStateOf(OverlayOptions())
        var alert by mutableStateOf(AlertSettings())
        var automatic by mutableStateOf(false)
        show { OverlayOptionsPanel(state, options, { options = it }, false, {}, automatic, { automatic = it }, alert) { alert = it } }
        compose.onNodeWithText("Spettro").performClick()
        compose.onNodeWithText("Leq e massimo").performClick()
        assertEquals(setOf(OverlayItem.DATE, OverlayItem.ALERT, OverlayItem.BANDS), options.items)
        // An automatic photo needs the alert, so it is turned on as well.
        compose.onNodeWithText("Foto automatica oltre la soglia").performScrollTo().performClick()
        assertTrue(automatic && alert.enabled)
        options = options.copy(note = "Sala prove, porta chiusa")
        app.settings.overlay = options
        assertEquals(options, Settings(app).overlay)
        save("overlay-options")
    }

    @Test
    @Config(qualifiers = "+w360dp-h800dp", fontScale = 1.3f)
    fun largeText() {
        var state by mutableStateOf(MeterState(running = true, reverb = ReverbCapture.Phase.SETTLING, reverbRejected = true))
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION)
        show {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(16.dp)) {
                ReverbContent(state, emptyList(), {}, {}, {}, {}, {})
                LocationPanel(true, state) {}
                MonitorTool(app.settings, state) {}
            }
        }
        save("large-reverb")
        state = MeterState(running = true, placeSearch = PlaceSearch.OFF)
        compose.onNodeWithText("Accendi la posizione").assertExists()
        save("large-place")
        state = state.copy(placeSearch = PlaceSearch.NOT_FOUND)
        compose.onNodeWithText("Posizione non trovata", substring = true).assertExists()
        compose.onNodeWithText("7 giorni").performScrollTo()
        save("large-monitor")
    }

    @Test
    fun overlayOnPhotos() {
        val alert = AlertStatus(AlertRule(75, 5), active = true, events = 3)
        val state = measured(112.0).copy(alert = alert, place = Place(45.464211, 9.191383, 8.0))
        val all = OverlayOptions(OverlayItem.entries.toSet(), "Sala prove, porta chiusa", place = true)
        val full = overlayText(app, state, Weighting.A, Speed.FAST, all)
        assertTrue(full.warning)
        assertTrue(!overlayText(app, state.copy(alert = AlertStatus(AlertRule(85, 5))), Weighting.A, Speed.FAST, all).warning)
        assertEquals("Sala prove, porta chiusa", full.details.first())
        assertTrue("45.46421, 9.19138 (±8 m)" in full.details)
        assertEquals(2, full.charts.size)
        write(shot(1080, 1920, full), "photo-tall")
        write(shot(1920, 1080, full), "photo-wide")
        val long = overlayText(app, state, Weighting.C, Speed.SLOW, OverlayOptions(note = "Prova con un testo molto lungo ".repeat(5).take(100)))
        write(shot(1080, 1920, long), "photo-note")

        // Without the option the coordinates never reach the picture.
        val plain = overlayText(app, state, Weighting.A, Speed.FAST, all.copy(items = emptySet(), note = "", place = false))
        assertEquals(emptyList<String>(), plain.details)
        assertTrue(!plain.warning && plain.charts.isEmpty())
    }

    @Test
    fun photosInHistory() {
        val start = 1_798_270_000_000
        val writer = app.sessions.open(SessionInfo(start, "UNPROCESSED", "built-in", 130.0, true))
        assertTrue("no file yet", !app.sessions.addPhoto(start, 0, false, shot(160, 90, overlay)))
        LevelMeter(RATE, 100.0).process(noise(90)).forEach(writer::append)
        writer.mark(Marker(21, "Passa un camion"))
        assertTrue(app.sessions.addPhoto(start, 12, false, shot(1080, 1920, overlay)))
        writer.forgetPlace()
        writer.finish(SpectrumAnalyzer.LABELS.indices.map { 40.0 - it / 2 }, null)
        app.sessions.closeActive()
        assertEquals(1, app.sessions.list().single().photos.size)
        // A slow photo may arrive after the end.
        assertTrue(app.sessions.addPhoto(start, 64, true, shot(1920, 1080, overlay)))
        val session = app.sessions.list().single()
        assertEquals(listOf(12 to false, 64 to true), session.photos.map { it.second to it.automatic })
        assertEquals(1600, maxOf(loadPicture(session.photos[0].file, 1600)!!.width, loadPicture(session.photos[0].file, 1600)!!.height))

        show { HistoryScreen(app.sessions, running = false, DayScheme.ITALY) }
        compose.waitUntil(5000) {
            compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Foto 2 della misura")).fetchSemanticsNodes().isNotEmpty()
        }
        save("history-photos")
        val report = ReportPdf(compose.activity, session.summary, "", DayScheme.ITALY, session.photos)
        val near = session.photos + listOf(66, 67, 69).map { session.photos[1].copy(second = it) }
        fun page(draw: (Canvas) -> Unit) = Bitmap.createBitmap(ReportPdf.WIDTH * 2, ReportPdf.HEIGHT * 2, Bitmap.Config.ARGB_8888)
            .also { draw(Canvas(it).apply { scale(2f, 2f) }) }
        write(page { report.draw(it) }, "report-photo-marks")
        write(page { assertEquals(2, report.drawPhotos(it, 0)) }, "report-photos")
        write(page { ReportPdf(compose.activity, session.summary, "", DayScheme.ITALY, near).draw(it) }, "report-photos-near")

        app.sessions.removePhoto(session, session.photos[0])
        val rest = app.sessions.list().single()
        assertEquals(listOf(64), rest.photos.map { it.second })
        assertEquals(session.summary.copy(photos = rest.summary.photos, hourly = rest.summary.hourly), rest.summary)
        app.sessions.delete(rest)
        assertTrue(!rest.photos.single().file.exists())
        assertTrue("session is gone", !app.sessions.addPhoto(start, 70, false, shot(160, 90, overlay)))
    }

    @Test
    fun `automatic photos are spaced out and limited`() {
        val limiter = AutoPhotoLimiter()
        assertTrue(limiter.allows(500))
        assertTrue(!limiter.allows(10_400))
        assertEquals(49, (1..100).count { limiter.allows(500 + it * 10_000L) })
    }

    private val overlay = OverlayText("86,4", "dBA", listOf("Leq 81,0  Max 92,3"), warning = true)

    /** A made-up street scene with the overlay on top. */
    private fun shot(width: Int, height: Int, text: OverlayText) = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
        val canvas = Canvas(it)
        canvas.drawColor(android.graphics.Color.rgb(120, 160, 190))
        val paint = android.graphics.Paint().apply { color = android.graphics.Color.rgb(95, 100, 105) }
        canvas.drawRect(0f, height * 0.6f, width.toFloat(), height.toFloat(), paint)
        LevelOverlay().draw(canvas, width, height, text)
    }

    @Test
    fun history() {
        val writer = app.sessions.open(SessionInfo(1_798_270_000_000, "UNPROCESSED", "built-in", 130.0, true))
        LevelMeter(RATE, 100.0).process(noise(90)).forEach(writer::append)
        writer.locate(Place(45.464211, 9.191383, 8.0))
        writer.mark(Marker(21, "Passa un camion"))
        writer.mark(Marker(57, "Finestra chiusa"))
        writer.finish(
            SpectrumAnalyzer.LABELS.indices.map { 40.0 - it / 2 },
            AlertStatus(AlertRule(65, 1), events = 9, secondsAbove = 48),
        )
        app.sessions.closeActive()
        show { HistoryScreen(app.sessions, running = false, DayScheme.ITALY) }
        compose.waitUntil(5000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText("Esporta CSV")).fetchSemanticsNodes().isNotEmpty()
        }
        save("history")
        compose.onNodeWithText("Esporta i punti per Google Earth").assertIsDisplayed()
        app.sessions.sharePlaces(app.sessions.list())
        assertTrue("9.191383,45.464211" in File(app.cacheDir, "reports/spl-sense.kml").readText())
        val session = app.sessions.list().single()
        // Robolectric has no PdfDocument, so the page is drawn on a bitmap instead.
        val report = ReportPdf(compose.activity, session.summary, "Cortile interno, finestra aperta, traffico regolare", DayScheme.ITALY)
        val scale = 2
        val page = Bitmap.createBitmap(ReportPdf.WIDTH * scale, ReportPdf.HEIGHT * scale, Bitmap.Config.ARGB_8888)
        report.draw(Canvas(page).apply { scale(scale.toFloat(), scale.toFloat()) })
        write(page, "report")

        // The note dialog is not opened: its text field never becomes idle under Robolectric.
        compose.onNodeWithText("Rapporto PDF").assertIsDisplayed()
        compose.onNodeWithText("Elimina").performClick()
        compose.onNodeWithText("Eliminare questa sessione?").assertIsDisplayed()
    }

    @Test
    fun reverberation() {
        fun result(scale: Double) = ReverbResult(
            listOf(1.10, 0.92, 0.81, 0.74, 0.70, 0.61, null).mapIndexed { i, rt ->
                val seconds = rt?.times(scale)
                val curve = List(120) { (-60 * it * 0.01 / (seconds ?: 0.5)).toFloat() }
                BandDecay(seconds, seconds?.let { DecayRange.T30 }, if (rt == null) 28.0 else 52.0 - i, i != 0, curve)
            },
            clipped = false,
        )
        var state by mutableStateOf(MeterState(running = true, reverb = ReverbCapture.Phase.READY))
        var results by mutableStateOf(emptyList<ReverbResult>())
        show {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(16.dp)) {
                ReverbContent(state, results, {}, {}, {}, {}, {})
            }
        }
        save("reverb-ready")
        state = MeterState(running = true)
        results = listOf(result(1.0), result(1.04))
        compose.onNodeWithText("0,79 s").assertIsDisplayed()
        save("reverb")
        compose.onNodeWithText("Condividi").performScrollTo()
        compose.onNodeWithText("8k").performScrollTo().performClick()
        compose.onNodeWithText("Picco solo 28,0 dB sopra il rumore: ne servono almeno 35").performScrollTo()
        save("reverb-curve")
    }

    @Test
    fun monitor() {
        val rome = java.time.ZoneId.of("Europe/Rome")
        val hourly = HourlyLevels(1_798_300_000_000, rome)
        repeat(20 * 3600) { hourly.add(it, 52 + 9 * sin(PI * it / 43200)) }
        val state = measured(80.0).copy(
            hourly = HourlyState(hourly.hours(), DayScheme.entries.associateWith(hourly::levels)),
        )
        show {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(16.dp)) {
                MonitorTool(app.settings, state) {}
            }
        }
        compose.onNodeWithText("Italia: 6, 20, 22").performScrollTo().performClick()
        compose.onNodeWithText("Impostazioni della batteria").performScrollTo()
        save("monitor")
    }

    @Test
    fun notesAndLongSession() {
        val state = measured(94.0).copy(markers = listOf(Marker(12, "Inizia la musica"), Marker(48, "Passa un camion")))
        show { MeasureScreen(state, Weighting.A, Speed.FAST, LevelDisplay.ARC, AlertSettings(), {}, {}, {}, {}, {}, {}, autoStopHours = 8) }
        compose.onNodeWithText("Aggiungi una nota adesso").performScrollTo()
        save("markers")

        val writer = app.sessions.open(SessionInfo(1_798_270_000_000, "UNPROCESSED", "built-in", 130.0, true))
        for (second in 0 until 30 * 3600) {
            val level = 52 + 9 * sin(PI * second / 43200)
            writer.append(SecondRecord(second, level, level + 4, level + 20))
        }
        for (i in 1..30) writer.mark(Marker(i * 3500, "Nota numero $i, con un testo abbastanza lungo da occupare quasi tutta la riga"))
        writer.finish(SpectrumAnalyzer.LABELS.indices.map { 40.0 - it / 2 }, null)
        app.sessions.closeActive()
        val summary = app.sessions.list().single().summary
        val page = Bitmap.createBitmap(ReportPdf.WIDTH * 2, ReportPdf.HEIGHT * 2, Bitmap.Config.ARGB_8888)
        val written = ReportPdf(compose.activity, summary, "", DayScheme.ITALY).draw(Canvas(page).apply { scale(2f, 2f) })
        write(page, "report-long")
        assertTrue("$written notes on the first page", written in 0..29)
    }

    @Test
    fun roomSketch() {
        var plan by mutableStateOf(app.plans.create("Sala prove", RoomSketch())!!)
        var state by mutableStateOf(measured(112.0))
        show {
            val names = RoomItem.entries.associateWith { stringResource(it.label) }
            val picture = remember(plan.room) { plan.room!!.run { SketchPainter.picture(sketch, frame, names::getValue) } }
            PlanContent(plan, picture, state, {}, {}, { plan = plan.copy(points = it) }, {}) { plan = plan.redrawn(it) }
        }
        fun sketch() = plan.room!!.sketch
        compose.onNodeWithText("A L").performClick()
        // Drag the right corner inwards, then type the length of the first wall.
        compose.onNodeWithTag("sketch").performTouchInput {
            val scale = minOf((width - 108 * density) / 10, (height - 92 * density) / 8)
            fun at(x: Float, y: Float) = Offset(width / 2 + (x - 5) * scale, height / 2 + (y - 4) * scale)
            down(at(10f, 0f)); moveTo(at(9.4f, 0f)); moveTo(at(9f, 0.1f)); up()
        }
        assertEquals(9.0, sketch().length(0), 1e-9)
        compose.onNodeWithTag("sketch").performTouchInput {
            val scale = minOf((width - 108 * density) / 9, (height - 92 * density) / 8)
            click(Offset(width / 2f, height / 2 - 4 * scale))
        }
        save("sketch-room")
        compose.onNodeWithText("Parete 9,0 m").assertIsDisplayed()
        compose.onNodeWithText("+0,5").performClick()
        assertEquals(9.5, sketch().length(0), 1e-9)
        compose.onNodeWithText("Annulla").performClick()
        assertEquals(9.0, sketch().length(0), 1e-9)

        compose.onNodeWithText("Oggetti").performClick()
        save("sketch-shelf")
        for (name in listOf("Palco", "Cassa", "Cassa", "Sub", "Mixer", "Pubblico")) {
            compose.onNodeWithText(name).performClick()
            compose.onNodeWithText("Fatto").performClick()
        }
        for (name in listOf("Vetrata", "Porta", "Etichetta")) {
            compose.onNodeWithText("Tutti").performClick()
            compose.onNodeWithText(name).performScrollTo().performClick()
            if (name != "Etichetta") compose.onNodeWithText("Fatto").performClick()
        }
        compose.onNodeWithText("Testo").performTextReplacement("Bar")
        assertEquals("Bar", sketch().objects.last().text)
        compose.onNodeWithText("Fatto").performClick()
        fun tap(spot: Spot) = compose.onNodeWithTag("sketch").performTouchInput {
            val scale = minOf((width - 108 * density) / 9, (height - 92 * density) / 8)
            click(Offset((width / 2 + (spot.x - 4.5) * scale).toFloat(), (height / 2 + (spot.y - 4) * scale).toFloat()))
        }
        tap(sketch().objects[2].at)
        compose.onNodeWithText("Gira").performClick()
        assertEquals(45.0, sketch().objects[2].degrees, 0.0)
        save("sketch-objects")

        // Points measured in a room stay where they were when it changes.
        compose.onNodeWithText("Misura").performClick()
        compose.onNodeWithTag("plan").performTouchInput { click(center) }
        compose.onNodeWithText("Misura qui").performClick()
        val last = state.trace.last()
        val later = List(100) { last.copy(seconds = last.seconds + (it + 1) / 10.0) }
        state = state.copy(snapshot = later.last(), trace = state.trace + later)
        compose.waitUntil(5000) { plan.points.isNotEmpty() }
        val spot = plan.room!!.frame.run { spot(plan.points[0].x.toDouble(), plan.points[0].y.toDouble()) }
        plan = plan.copy(points = plan.points + PlanPoint(0.3f, 0.75f, 84.2, 90.0, 88.0, 10, 1_798_270_000_000))
        save("sketch-measure")
        plan = plan.redrawn(sketch().moveCorner(0, Spot(-3.0, -2.0))!!)
        val after = plan.room!!.frame.run { spot(plan.points[0].x.toDouble(), plan.points[0].y.toDouble()) }
        assertEquals(0.0, spot.to(after), 1e-4)
        app.plans.save(plan)
        assertEquals(plan, app.plans.list().single())
        app.plans.delete(plan)
    }

    @Test
    @Config(qualifiers = "+w360dp-h640dp", fontScale = 1.3f)
    fun objectLibrary() {
        show { ObjectLibrary({}, {}) }
        save("sketch-library")
    }

    @Test
    @Config(qualifiers = "+w360dp-h640dp", fontScale = 1.3f)
    fun roomSketchSmall() {
        show { PlanContent(Plan("x", "Sala", room = DrawnRoom(RoomSketch().add(RoomItem.STAGE))), Bitmap.createBitmap(9, 9, Bitmap.Config.ARGB_8888), MeterState(), {}, {}, {}, {}) }
        save("sketch-small")
        compose.onNodeWithText("Oggetti").performClick()
        save("sketch-small-objects")
    }

    @Test
    @Config(qualifiers = "+w800dp-h340dp-land")
    fun roomSketchOnItsSide() {
        show { PlanContent(Plan("x", "Sala", room = DrawnRoom(RoomSketch().add(RoomItem.STAGE))), Bitmap.createBitmap(90, 70, Bitmap.Config.ARGB_8888), MeterState(), {}, {}, {}, {}) }
        save("sketch-land")
        compose.onNodeWithTag("sketch").assertHeightIsAtLeast(180.dp)
        compose.onNodeWithText("Misura").performClick()
        compose.onNodeWithTag("plan").assertHeightIsAtLeast(180.dp)
    }

    @Test
    fun `lengths near an inner corner do not overlap`() {
        for (shape in RoomShape.entries) for (scale in listOf(20f, 22f, 30f)) {
            val labels = SketchView(scale, 0f, 0f).labels(RoomSketch(shape.corners), 30f, 54f, 34f)
            for (i in labels.indices) for (k in 0 until i) {
                val (x, y) = labels[i]
                assertTrue("$shape $scale $i $k", abs(labels[k].first - x) >= 50 || abs(labels[k].second - y) >= 30)
            }
        }
    }

    @Test
    fun `the keyboard does not change the layout of the sketch`() {
        var height by mutableStateOf(800.dp)
        show {
            Box(Modifier.height(height)) {
                PlanContent(Plan("x", "Sala", room = DrawnRoom(RoomSketch())), Bitmap.createBitmap(9, 9, Bitmap.Config.ARGB_8888), MeterState(), {}, {}, {}, {})
            }
        }
        val width = compose.onNodeWithTag("sketch").fetchSemanticsNode().size.width
        height = 430.dp
        compose.waitForIdle()
        assertEquals(width, compose.onNodeWithTag("sketch").fetchSemanticsNode().size.width)
    }

    @Test
    fun floorPlan() {
        val drawing = Bitmap.createBitmap(900, 600, Bitmap.Config.ARGB_8888)
        Canvas(drawing).apply {
            drawColor(android.graphics.Color.WHITE)
            val wall = android.graphics.Paint().apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = 8f }
            drawRect(30f, 30f, 870f, 570f, wall)
            drawRect(30f, 180f, 190f, 420f, wall)
        }
        var plan by mutableStateOf(app.plans.create("Sala grande", drawing)!!)
        val picture = app.plans.picture(plan)!!
        val levels = listOf(94.2, 92.8, 91.1, 90.4, 84.3, 88.9)
        val points = levels.mapIndexed { i, db ->
            PlanPoint(0.33f + 0.25f * (i % 3), if (i < 3) 0.3f else 0.7f, db, db + 6, db + 3, 10, 1_798_270_000_000 + i)
        }
        var state by mutableStateOf(measured(94.0))
        show { PlanContent(plan, picture, state, {}, {}, { plan = plan.copy(points = it); app.plans.save(plan) }, {}) }
        compose.onNodeWithText("Tocca la piantina dove ti trovi. Con due dita la ingrandisci.").assertIsDisplayed()
        compose.onNodeWithTag("plan").performTouchInput { click(center) }
        compose.onNodeWithText("5 s").performClick()
        compose.onNodeWithText("Misura qui").performClick()
        compose.onNodeWithText("Annulla").assertIsDisplayed()
        val last = state.trace.last()
        val later = List(50) { last.copy(seconds = last.seconds + (it + 1) / 10.0) }
        state = state.copy(snapshot = later.last(), trace = state.trace + later)
        compose.waitForIdle()
        val measured = plan.points.single()
        assertEquals(last.a.block, measured.laeq, 0.01)
        assertEquals(0.5f, measured.x, 0.02f)

        plan = plan.copy(points = points)
        app.plans.save(plan)
        assertEquals(plan, app.plans.list().single())
        save("plan")
        compose.onNodeWithText("Uniformità").performScrollTo().performClick()
        save("plan-even")
        write(PlanPainter(points, evenness = true).export(compose.activity, plan, picture), "plan-export")
        app.plans.delete(plan)
        assertTrue(app.plans.list().isEmpty())
    }

    @Test
    @Config(fontScale = 1.15f)
    fun comparison() {
        fun session(start: Long, offset: Double, bands: (Int) -> Double) {
            val writer = app.sessions.open(SessionInfo(start, "UNPROCESSED", "built-in", 130.0, true))
            LevelMeter(RATE, offset).process(noise(if (offset > 97) 90 else 70)).forEach(writer::append)
            writer.finish(SpectrumAnalyzer.LABELS.indices.map(bands), null)
        }
        session(1_798_270_000_000, 100.0) { 60.0 - it / 2 }
        session(1_798_290_000_000, 94.0) { 58.0 - it * 0.8 + if (it == 9) 6 else 0 }
        app.sessions.closeActive()
        show { HistoryScreen(app.sessions, running = false, DayScheme.ITALY) }
        compose.waitUntil(5000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText("Confronta")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodes(androidx.compose.ui.test.hasText("Confronta"))[0].performClick()
        save("compare-pick")
        compose.onNodeWithText("Confronta con questa").performClick()
        compose.onNodeWithText("Confronto tra due misure").assertIsDisplayed()
        assertTrue(compose.onAllNodes(androidx.compose.ui.test.hasText("-6,0")).fetchSemanticsNodes().size >= 3)
        save("compare")
        compose.onNodeWithText("Chiudi").performScrollTo()
        save("compare-bands")
    }

    private fun show(content: @Composable () -> Unit) =
        compose.setContent { SplSenseTheme { Surface(content = content) } }

    private fun measured(offset: Double, tone: Double = 0.01): MeterState {
        val meter = LevelMeter(RATE, offset)
        val analyzer = SpectrumAnalyzer(RATE, offset)
        val trace = ArrayList<Snapshot>()
        val columns = ArrayList<FloatArray>()
        var frame: SpectrumFrame? = null
        noise(60, tone).toList().chunked(RATE / 10).forEach { chunk ->
            val block = chunk.toFloatArray()
            meter.process(block)
            analyzer.process(block)?.let {
                frame = it
                columns += it.column
            }
            meter.snapshot()?.let(trace::add)
        }
        return MeterState(
            running = true,
            microphone = Microphone("raw/builtin", null, unprocessed = true, correctionDb = 1.5),
            snapshot = trace.last(),
            spectrum = frame,
            trace = trace,
            columns = columns,
        )
    }

    private fun noise(seconds: Int, tone: Double = 0.01): FloatArray {
        val random = Random(1)
        var low = 0.0
        return FloatArray(seconds * RATE) {
            low += 0.05 * (random.nextGaussian() - low)
            val swell = 0.05 + 0.2 * sin(PI * it / RATE / 9) * sin(PI * it / RATE / 9)
            (swell * low + tone * sin(2 * PI * 440 * it / RATE)).toFloat()
        }
    }

    private fun save(name: String) {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(bitmap)) }
        write(bitmap, name)
    }

    private fun write(bitmap: Bitmap, name: String) {
        val file = File("build/screenshots/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private companion object {
        const val RATE = 48000
    }
}
