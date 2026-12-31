package io.github.stevelinux.splsense

import android.content.Context
import androidx.core.content.edit
import io.github.stevelinux.splsense.core.AlertRule
import io.github.stevelinux.splsense.core.DayScheme
import io.github.stevelinux.splsense.core.EventRule
import io.github.stevelinux.splsense.core.Speed
import io.github.stevelinux.splsense.core.SpectrumAnalyzer
import io.github.stevelinux.splsense.core.Weighting
import io.github.stevelinux.splsense.ui.LevelDisplay
import io.github.stevelinux.splsense.ui.PeakHold
import java.util.Locale

data class AlertSettings(
    val enabled: Boolean = false,
    val rule: AlertRule = AlertRule(thresholdDb = 85, holdSeconds = 5),
    val vibrate: Boolean = false,
)

data class EventSettings(val enabled: Boolean = false, val rule: EventRule = EventRule())

class Settings(context: Context) {
    private val screen = context.getSharedPreferences("display", Context.MODE_PRIVATE)
    private val calibration = context.getSharedPreferences("calibration", Context.MODE_PRIVATE)

    var weighting: Weighting
        get() = Weighting.entries.find { it.name == screen.getString("weighting", null) } ?: Weighting.A
        set(value) = screen.edit { putString("weighting", value.name) }

    var speed: Speed
        get() = Speed.entries.find { it.name == screen.getString("speed", null) } ?: Speed.FAST
        set(value) = screen.edit { putString("speed", value.name) }

    var display: LevelDisplay
        get() = LevelDisplay.entries.find { it.name == screen.getString("level_display", null) } ?: LevelDisplay.ARC
        set(value) = screen.edit { putString("level_display", value.name) }

    var peakHold: PeakHold
        get() = PeakHold.entries.find { it.name == screen.getString("peak_hold", null) } ?: PeakHold.S3
        set(value) = screen.edit { putString("peak_hold", value.name) }

    var alert: AlertSettings
        get() {
            val default = AlertSettings()
            return AlertSettings(
                enabled = screen.getBoolean("alert", default.enabled),
                rule = AlertRule(
                    screen.getInt("alert_threshold", default.rule.thresholdDb),
                    screen.getInt("alert_hold", default.rule.holdSeconds),
                ),
                vibrate = screen.getBoolean("alert_vibrate", default.vibrate),
            )
        }
        set(value) = screen.edit {
            putBoolean("alert", value.enabled)
            putInt("alert_threshold", value.rule.thresholdDb)
            putInt("alert_hold", value.rule.holdSeconds)
            putBoolean("alert_vibrate", value.vibrate)
        }

    var event: EventSettings
        get() {
            val rule = EventSettings().rule
            return EventSettings(
                enabled = screen.getBoolean("event", false),
                rule = EventRule(
                    windowMinutes = screen.getInt("event_window", rule.windowMinutes),
                    weighting = if (screen.getString("event_weighting", null) == Weighting.C.name) Weighting.C else Weighting.A,
                    limitDb = screen.getInt("event_limit", rule.limitDb),
                    audienceA = screen.getFloat("event_audience_a", 0f).toDouble(),
                    audienceC = screen.getFloat("event_audience_c", 0f).toDouble(),
                ),
            )
        }
        set(value) = screen.edit {
            putBoolean("event", value.enabled)
            putInt("event_window", value.rule.windowMinutes)
            putString("event_weighting", value.rule.weighting.name)
            putInt("event_limit", value.rule.limitDb)
            putFloat("event_audience_a", value.rule.audienceA.toFloat())
            putFloat("event_audience_c", value.rule.audienceC.toFloat())
        }

    var dayScheme: DayScheme
        get() = DayScheme.entries.find { it.name == screen.getString("day_scheme", null) }
            ?: if (Locale.getDefault().country == "IT") DayScheme.ITALY else DayScheme.EU
        set(value) = screen.edit { putString("day_scheme", value.name) }

    /** Hours after which a measurement stops by itself, 0 for never. */
    var autoStopHours: Int
        get() = screen.getInt("auto_stop", 0)
        set(value) = screen.edit { putInt("auto_stop", value) }

    var savePlace: Boolean
        get() = screen.getBoolean("save_place", false)
        set(value) = screen.edit { putBoolean("save_place", value) }

    var overlay: OverlayOptions
        get() {
            val default = OverlayOptions()
            return OverlayOptions(
                items = screen.getStringSet("overlay", null)
                    ?.mapNotNull { name -> OverlayItem.entries.find { it.name == name } }?.toSet() ?: default.items,
                note = screen.getString("overlay_note", null).orEmpty(),
                place = screen.getBoolean("overlay_place", default.place),
            )
        }
        set(value) = screen.edit {
            putStringSet("overlay", value.items.mapTo(HashSet()) { it.name })
            putString("overlay_note", value.note)
            putBoolean("overlay_place", value.place)
        }

    /** Input chosen by the user, or null to follow the system. */
    var inputKey: String?
        get() = screen.getString("input", null)
        set(value) = screen.edit { putString("input", value) }

    /** User correction in dB for one microphone, or null if it was never calibrated. */
    fun correction(micKey: String): Double? =
        if (calibration.contains(micKey)) calibration.getFloat(micKey, 0f).toDouble() else null

    fun setCorrection(micKey: String, value: Double?) = calibration.edit {
        if (value == null) remove(micKey) else putFloat(micKey, value.toFloat())
    }

    fun frequencyProfile(micKey: String): FrequencyProfile {
        val bands = calibration.getString("octaves/$micKey", null)
            ?.split(";")?.mapNotNull { it.toDoubleOrNull() }
            ?.takeIf { it.size == FrequencyProfile.FLAT.size || it.size == SpectrumAnalyzer.CENTERS.size }
        return FrequencyProfile(
            fileName = calibration.getString("file/$micKey", null),
            fileText = calibration.getString("response/$micKey", null),
            bands = bands ?: FrequencyProfile.FLAT,
        )
    }

    fun setFrequencyProfile(micKey: String, profile: FrequencyProfile) = calibration.edit {
        putString("file/$micKey", profile.fileName)
        putString("response/$micKey", profile.fileText)
        putString("octaves/$micKey", profile.bands.joinToString(";"))
    }
}
