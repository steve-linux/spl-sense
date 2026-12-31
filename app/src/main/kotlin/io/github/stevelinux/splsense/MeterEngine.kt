package io.github.stevelinux.splsense

import android.Manifest
import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Handler
import android.os.Looper
import android.os.Process
import androidx.annotation.RequiresPermission
import androidx.annotation.VisibleForTesting
import io.github.stevelinux.splsense.core.AlertMonitor
import io.github.stevelinux.splsense.core.AlertStatus
import io.github.stevelinux.splsense.core.Calibration
import io.github.stevelinux.splsense.core.CalibrationCapture
import io.github.stevelinux.splsense.core.CalibrationReading
import io.github.stevelinux.splsense.core.CorrectionFilter
import io.github.stevelinux.splsense.core.DayLevels
import io.github.stevelinux.splsense.core.DayScheme
import io.github.stevelinux.splsense.core.EventStatus
import io.github.stevelinux.splsense.core.HourlyLevels
import io.github.stevelinux.splsense.core.LevelMeter
import io.github.stevelinux.splsense.core.Marker
import io.github.stevelinux.splsense.core.Place
import io.github.stevelinux.splsense.core.ReverbAnalysis
import io.github.stevelinux.splsense.core.ReverbCapture
import io.github.stevelinux.splsense.core.ReverbResult
import io.github.stevelinux.splsense.core.RollingLeq
import io.github.stevelinux.splsense.core.SessionInfo
import io.github.stevelinux.splsense.core.Snapshot
import io.github.stevelinux.splsense.core.Speed
import io.github.stevelinux.splsense.core.SpectrumAnalyzer
import io.github.stevelinux.splsense.core.SpectrumFrame
import io.github.stevelinux.splsense.core.Weighting
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.ZoneId
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.concurrent.thread

/** The microphone in use; [key] identifies its calibration. */
data class Microphone(
    val key: String,
    /** Null for the built-in microphone. */
    val externalName: String?,
    val unprocessed: Boolean,
    val correctionDb: Double?,
    val frequency: FrequencyProfile = FrequencyProfile(),
)

/** A selectable input; [name] is null for the built-in microphone. */
data class InputOption(val key: String, val name: String?)

data class MeterState(
    val running: Boolean = false,
    val failed: Boolean = false,
    /** Start of the session being measured, which identifies it in the store. */
    val startedAtMillis: Long? = null,
    val microphone: Microphone? = null,
    val snapshot: Snapshot? = null,
    val spectrum: SpectrumFrame? = null,
    /** Highest levels shown since the user last cleared them. */
    val held: HeldLevels? = null,
    /** Last minute, ten points per second. */
    val trace: List<Snapshot> = emptyList(),
    /** Narrow-band levels of the last minute, for the spectrogram. */
    val columns: List<FloatArray> = emptyList(),
    /** Null while the threshold alert is off. */
    val alert: AlertStatus? = null,
    /** Null while the event control is off. */
    val event: EventStatus? = null,
    val markers: List<Marker> = emptyList(),
    val place: Place? = null,
    val placeSearch: PlaceSearch? = null,
    val hourly: HourlyState? = null,
    /** Null unless a reverberation measurement is under way. */
    val reverb: ReverbCapture.Phase? = null,
    /** The last impulse was too weak to measure, so the app is listening again. */
    val reverbRejected: Boolean = false,
    val captureProgress: Float? = null,
    val captureResult: CalibrationReading? = null,
)

/** Highest reading for every weighting and speed. */
data class HeldLevels(private val levels: List<Double>) {
    operator fun get(weighting: Weighting, speed: Speed) = levels[index(weighting, speed)]

    companion object {
        private fun index(weighting: Weighting, speed: Speed) = weighting.ordinal * Speed.entries.size + speed.ordinal

        fun after(previous: HeldLevels?, snapshot: Snapshot) = HeldLevels(
            Weighting.entries.flatMap { weighting ->
                Speed.entries.map { speed ->
                    val now = snapshot[weighting][speed].current
                    previous?.let { maxOf(it[weighting, speed], now) } ?: now
                }
            },
        )
    }
}

/** Levels by hour and part of the day, refreshed once a second. */
class HourlyState(val hours: List<Double?>, private val levels: Map<DayScheme, DayLevels>) {
    operator fun get(scheme: DayScheme) = levels.getValue(scheme)
}

/** Owns the microphone and the measuring thread. Lives as long as the process. */
class MeterEngine(
    context: Context,
    private val settings: Settings,
    private val sessions: SessionStore,
) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val mutableState = MutableStateFlow(MeterState())
    val state: StateFlow<MeterState> = mutableState.asStateFlow()

    private val mutableInputs = MutableStateFlow(listInputs())
    /** Connected microphones, updated when one is plugged in or removed. */
    val inputs: StateFlow<List<InputOption>> = mutableInputs.asStateFlow()

    private val mutableAlerts = MutableSharedFlow<Double>(extraBufferCapacity = 8)
    /** Emits the level that started each threshold event. */
    val alerts: SharedFlow<Double> = mutableAlerts.asSharedFlow()

    private val mutableReverbs = MutableStateFlow(emptyList<ReverbResult>())
    /** Reverberation measurements to average, kept until cleared. */
    val reverbs: StateFlow<List<ReverbResult>> = mutableReverbs.asStateFlow()

    private val commands = ConcurrentLinkedQueue<Command>()
    private var worker: Thread? = null

    @Volatile
    private var stopping = false

    /** Where the current measurement takes place, once known. */
    @Volatile
    private var place: Place? = null

    @Volatile
    private var placeSearch: PlaceSearch? = null

    @VisibleForTesting
    internal var stopAfterSeconds: () -> Long = { settings.autoStopHours * 3600L }

    init {
        audioManager.registerAudioDeviceCallback(
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = refresh()
                override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = refresh()

                private fun refresh() {
                    mutableInputs.value = listInputs()
                    // A chosen microphone that comes back is used again.
                    commands += Command.SelectInput
                }
            },
            Handler(Looper.getMainLooper()),
        )
    }

    private sealed interface Command {
        data object SelectInput : Command
        data object ReloadAlert : Command
        data object ReloadEvent : Command
        data object ResetHold : Command
        data class Mark(val marker: Marker) : Command
        data class Reverb(val start: Boolean) : Command
        data class Capture(val weighting: Weighting) : Command
        /** Changes the settings of the microphone with the given key and restarts the session. */
        class Recalibrate(val change: (micKey: String) -> Unit) : Command
    }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    @Synchronized
    fun start() {
        if (worker?.isAlive == true && !stopping) return
        worker?.join()
        stopping = false
        commands.clear()
        place = null
        placeSearch = null
        mutableState.value = MeterState(running = true)
        worker = thread(name = "meter") {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            val ok = run()
            sessions.closeActive()
            mutableState.update {
                it.copy(running = false, failed = !ok, reverb = null, captureProgress = null, captureResult = null)
            }
        }
    }

    fun stop() {
        stopping = true
    }

    fun capture(weighting: Weighting) {
        commands += Command.Capture(weighting)
    }

    fun setPlace(value: Place?) {
        place = value
    }

    fun setPlaceSearch(value: PlaceSearch) {
        placeSearch = value
    }

    /** Adds a note to the running session at the given second. */
    fun mark(marker: Marker) {
        commands += Command.Mark(marker)
    }

    /** Waits for the next impulse and adds its analysis to [reverbs]. */
    fun startReverb() {
        commands += Command.Reverb(true)
    }

    fun cancelReverb() {
        commands += Command.Reverb(false)
    }

    /** Forgets the highest levels, so that [MeterState.held] starts again from the current one. */
    fun resetHold() {
        commands += Command.ResetHold
    }

    fun removeLastReverb() = mutableReverbs.update { it.dropLast(1) }

    fun clearReverbs() {
        mutableReverbs.value = emptyList()
    }

    fun setAlert(alert: AlertSettings) {
        settings.alert = alert
        commands += Command.ReloadAlert
    }

    /** Can change at any time: the levels of the last hour are always kept. */
    fun setEvent(event: EventSettings) {
        settings.event = event
        commands += Command.ReloadEvent
    }

    /** Chooses a microphone by [InputOption.key]; null follows the system. */
    fun selectInput(key: String?) {
        settings.inputKey = key
        commands += Command.SelectInput
    }

    /** Sets the correction of the current microphone and restarts the session. */
    fun setCorrection(value: Double?) {
        commands += Command.Recalibrate { settings.setCorrection(it, value) }
    }

    /** Like [setCorrection], for the frequency response. */
    fun setFrequencyProfile(profile: FrequencyProfile) {
        commands += Command.Recalibrate { settings.setFrequencyProfile(it, profile) }
    }

    /** Returns false if the microphone could not be used. */
    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    private fun run(): Boolean {
        val unprocessed =
            audioManager.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
        val record = openRecord(unprocessed) ?: return false
        val effects = disableProcessing(record.audioSessionId)
        try {
            record.preferredDevice = selectedDevice()
            record.startRecording()
            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) return false
            return measure(record, unprocessed)
        } catch (_: IllegalStateException) {
            return false
        } finally {
            effects.forEach { it.release() }
            record.release()
        }
    }

    private fun measure(record: AudioRecord, unprocessed: Boolean): Boolean {
        val block = FloatArray(SAMPLE_RATE / BLOCKS_PER_SECOND)
        var device = record.routedDevice
        var session = Session(describe(device, unprocessed), unprocessed)
        var capture: CalibrationCapture? = null
        var captureWeighting = Weighting.A
        var reverb: ReverbCapture? = null
        var reverbRejected = false
        var blocks = 0L

        while (!stopping) {
            val limit = stopAfterSeconds() * BLOCKS_PER_SECOND
            if (limit in 1..blocks++) break
            var filled = 0
            while (filled < block.size) {
                val n = record.read(block, filled, block.size - filled, AudioRecord.READ_BLOCKING)
                if (n <= 0) {
                    session.finish()
                    return false
                }
                filled += n
            }

            // Another microphone has another calibration: begin a new session.
            val routed = record.routedDevice
            if (routed != null && routed.id != device?.id) {
                val firstRoute = device == null
                device = routed
                val microphone = describe(routed, unprocessed)
                if (microphone.key != session.microphone.key) {
                    if (firstRoute) session.writer.discard() else session.finish()
                    session = Session(microphone, unprocessed)
                    capture = null
                    reverb = null
                }
            }

            while (true) {
                when (val command = commands.poll() ?: break) {
                    is Command.Capture -> {
                        capture = CalibrationCapture(CAPTURE_SECONDS * BLOCKS_PER_SECOND)
                        captureWeighting = command.weighting
                        mutableState.update { it.copy(captureResult = null) }
                    }
                    Command.SelectInput -> record.preferredDevice = selectedDevice()
                    Command.ReloadAlert -> session.reloadAlert()
                    Command.ReloadEvent -> session.updateEvent()
                    Command.ResetHold -> session.held = null
                    is Command.Mark -> session.mark(command.marker)
                    is Command.Reverb -> {
                        reverb = if (command.start) ReverbCapture(SAMPLE_RATE) else null
                        reverbRejected = false
                    }
                    is Command.Recalibrate -> {
                        command.change(session.microphone.key)
                        session.writer.discard()
                        session = Session(describe(device, unprocessed), unprocessed)
                        capture = null
                        mutableState.update { it.copy(captureResult = null) }
                    }
                }
            }

            session.process(block)
            if (reverb?.process(block) == ReverbCapture.Phase.DONE) {
                val result = ReverbAnalysis.analyze(reverb.samples, SAMPLE_RATE, reverb.clipped)
                // A noise in the room can look like an impulse: it must not count as a measurement.
                reverbRejected = !result.usable
                if (result.usable) mutableReverbs.update { it + result }
                reverb = if (result.usable) null else ReverbCapture(SAMPLE_RATE)
            }
            val snapshot = session.meter.snapshot()
            if (snapshot != null) capture?.add(snapshot[captureWeighting].block)

            val finished = capture?.takeIf { it.done }?.result()
            if (finished != null) capture = null
            mutableState.update {
                it.copy(
                    startedAtMillis = session.startedAt,
                    microphone = session.microphone,
                    snapshot = snapshot,
                    spectrum = session.spectrum,
                    held = session.held,
                    trace = session.trace.toList(),
                    columns = session.columns.toList(),
                    alert = session.alert?.status,
                    event = session.event,
                    place = place,
                    placeSearch = placeSearch,
                    markers = session.markers.toList(),
                    hourly = session.hourlyState,
                    reverb = reverb?.phase,
                    reverbRejected = reverbRejected,
                    captureProgress = capture?.progress,
                    captureResult = finished ?: it.captureResult,
                )
            }
        }
        session.finish()
        return true
    }

    private inner class Session(val microphone: Microphone, unprocessed: Boolean) {
        private val offset = baseOffset(unprocessed) + (microphone.correctionDb ?: 0.0)
        private val filter = microphone.frequency.correction.takeUnless { it.isFlat }
            ?.let { CorrectionFilter(it, SAMPLE_RATE) }
        private val analyzer = SpectrumAnalyzer(SAMPLE_RATE, offset)
        val meter = LevelMeter(SAMPLE_RATE, offset)
        val trace = ArrayDeque<Snapshot>()
        val columns = ArrayDeque<FloatArray>()
        var spectrum: SpectrumFrame? = null
            private set
        val markers = ArrayList<Marker>()
        var held: HeldLevels? = null
        val startedAt = System.currentTimeMillis()
        private val hourly = HourlyLevels(startedAt, ZoneId.systemDefault())
        private val rolling = RollingLeq()
        var event: EventStatus? = null
            private set
        private var savedPlace: Place? = null
        var hourlyState: HourlyState? = null
            private set
        val writer = sessions.open(
            SessionInfo(
                startedAtMillis = startedAt,
                source = if (unprocessed) "UNPROCESSED" else "VOICE_RECOGNITION",
                device = microphone.externalName ?: "built-in",
                offsetDb = offset,
                calibrated = microphone.correctionDb != null,
                frequencyCorrection = microphone.frequency.summary,
            ),
        )

        var alert = newAlert()
            private set

        /** A new rule starts counting from zero. */
        fun reloadAlert() {
            if (settings.alert.let { if (it.enabled) it.rule else null } != alert?.status?.rule) alert = newAlert()
        }

        fun updateEvent() {
            event = settings.event.takeIf { it.enabled }?.let { rolling.status(it.rule) }
        }

        private fun newAlert() = settings.alert.takeIf { it.enabled }?.let { AlertMonitor(it.rule) }

        fun mark(marker: Marker) {
            // A second beyond the end belongs to a session that has just been closed.
            if (marker.second > (meter.snapshot()?.seconds ?: 0.0)) return
            writer.mark(marker)
            markers += marker
        }

        fun finish() = writer.finish(spectrum?.averageBands, alert?.status)

        fun process(raw: FloatArray) {
            val block = filter?.process(raw) ?: raw
            meter.process(block, raw).forEach {
                writer.append(it)
                val found = place
                if (found != savedPlace) {
                    if (found != null) writer.locate(found) else writer.forgetPlace()
                    savedPlace = found
                }
                rolling.add(it.laeq, it.lceq)
                updateEvent()
                hourly.add(it.second, it.laeq)
                hourlyState = HourlyState(hourly.hours(), DayScheme.entries.associateWith(hourly::levels))
                if (alert?.add(it.laeq) == true) mutableAlerts.tryEmit(it.laeq)
            }
            analyzer.process(block)?.let {
                spectrum = it
                columns.addLast(it.column)
                if (columns.size > SPECTROGRAM_COLUMNS) columns.removeFirst()
            }
            meter.snapshot()?.let {
                held = HeldLevels.after(held, it)
                trace.addLast(it)
                if (trace.size > TRACE_POINTS) trace.removeFirst()
            }
        }
    }

    private fun baseOffset(unprocessed: Boolean) =
        if (unprocessed) Calibration.DEFAULT_OFFSET_UNPROCESSED
        else Calibration.DEFAULT_OFFSET_VOICE_RECOGNITION

    private fun inputDevices() = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
        .filter { it.type in SELECTABLE_INPUTS }

    private fun listInputs() = inputDevices()
        .map { InputOption(inputKey(it), externalName(it)) }
        .distinctBy { it.key }
        .sortedBy { it.name != null }

    /** Null, meaning the system default, also when the chosen one is unplugged. */
    private fun selectedDevice(): AudioDeviceInfo? {
        val key = settings.inputKey ?: return null
        return inputDevices().find { inputKey(it) == key }
    }

    private fun inputKey(device: AudioDeviceInfo) =
        externalName(device)?.let { "${device.type}/$it" } ?: "builtin"

    private fun externalName(device: AudioDeviceInfo) =
        if (device.type == AudioDeviceInfo.TYPE_BUILTIN_MIC) null else device.productName.toString()

    private fun describe(device: AudioDeviceInfo?, unprocessed: Boolean): Microphone {
        val source = if (unprocessed) "raw" else "voice"
        val key = source + "/" + (device?.let(::inputKey) ?: "builtin")
        return Microphone(key, device?.let(::externalName), unprocessed, settings.correction(key), settings.frequencyProfile(key))
    }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    private fun openRecord(unprocessed: Boolean): AudioRecord? {
        val source = if (unprocessed) MediaRecorder.AudioSource.UNPROCESSED
        else MediaRecorder.AudioSource.VOICE_RECOGNITION
        val minimum = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT,
        )
        if (minimum <= 0) return null
        return try {
            AudioRecord(
                source,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_FLOAT,
                maxOf(minimum, SAMPLE_RATE * Float.SIZE_BYTES),
            ).let {
                if (it.state == AudioRecord.STATE_INITIALIZED) it
                else {
                    it.release()
                    null
                }
            }
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /** Automatic gain or noise reduction would falsify the level. */
    private fun disableProcessing(audioSession: Int) = listOfNotNull(
        if (AutomaticGainControl.isAvailable()) AutomaticGainControl.create(audioSession) else null,
        if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(audioSession) else null,
        if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(audioSession) else null,
    ).onEach { it.enabled = false }

    companion object {
        /** One minute of overlapping analysis windows. */
        const val SPECTROGRAM_COLUMNS = 352
        private const val SAMPLE_RATE = 48000

        /** Bluetooth is left out: its voice link compresses and processes the signal. */
        private val SELECTABLE_INPUTS = setOf(
            AudioDeviceInfo.TYPE_BUILTIN_MIC,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
            AudioDeviceInfo.TYPE_LINE_ANALOG,
        )
        private const val BLOCKS_PER_SECOND = 10
        private const val CAPTURE_SECONDS = 5
        private const val TRACE_POINTS = 60 * BLOCKS_PER_SECOND
    }
}
