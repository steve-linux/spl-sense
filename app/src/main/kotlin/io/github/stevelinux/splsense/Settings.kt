package io.github.stevelinux.splsense

import android.content.Context
import androidx.core.content.edit
import io.github.stevelinux.splsense.core.Speed
import io.github.stevelinux.splsense.core.Weighting

class Settings(context: Context) {
    private val display = context.getSharedPreferences("display", Context.MODE_PRIVATE)
    private val calibration = context.getSharedPreferences("calibration", Context.MODE_PRIVATE)

    var weighting: Weighting
        get() = Weighting.entries.find { it.name == display.getString("weighting", null) } ?: Weighting.A
        set(value) = display.edit { putString("weighting", value.name) }

    var speed: Speed
        get() = Speed.entries.find { it.name == display.getString("speed", null) } ?: Speed.FAST
        set(value) = display.edit { putString("speed", value.name) }

    /** Input chosen by the user, or null to follow the system. */
    var inputKey: String?
        get() = display.getString("input", null)
        set(value) = display.edit { putString("input", value) }

    /** User correction in dB for one microphone, or null if it was never calibrated. */
    fun correction(micKey: String): Double? =
        if (calibration.contains(micKey)) calibration.getFloat(micKey, 0f).toDouble() else null

    fun setCorrection(micKey: String, value: Double?) = calibration.edit {
        if (value == null) remove(micKey) else putFloat(micKey, value.toFloat())
    }

    fun frequencyProfile(micKey: String): FrequencyProfile {
        val octaves = calibration.getString("octaves/$micKey", null)
            ?.split(";")?.mapNotNull { it.toDoubleOrNull() }
            ?.takeIf { it.size == FrequencyProfile.FLAT.size }
        return FrequencyProfile(
            fileName = calibration.getString("file/$micKey", null),
            fileText = calibration.getString("response/$micKey", null),
            octaves = octaves ?: FrequencyProfile.FLAT,
        )
    }

    fun setFrequencyProfile(micKey: String, profile: FrequencyProfile) = calibration.edit {
        putString("file/$micKey", profile.fileName)
        putString("response/$micKey", profile.fileText)
        putString("octaves/$micKey", profile.octaves.joinToString(";"))
    }
}
