package io.github.stevelinux.splsense

import io.github.stevelinux.splsense.core.FrequencyCorrection
import io.github.stevelinux.splsense.core.MicrophoneFile

/** What the user set up for one microphone's frequency response. */
data class FrequencyProfile(
    val fileName: String? = null,
    val fileText: String? = null,
    /** dB for each octave or third octave, see [FrequencyCorrection]. */
    val bands: List<Double> = FLAT,
) {
    val correction by lazy { FrequencyCorrection(fileText?.let(MicrophoneFile::parse), bands) }

    val inThirds get() = bands.size != FLAT.size
    val hasBands get() = bands.any { it != 0.0 }

    val summary: String
        get() = listOfNotNull(fileName, (if (inThirds) "thirds" else "octaves").takeIf { hasBands }).joinToString(" + ")

    companion object {
        val FLAT = FrequencyCorrection.OCTAVES.map { 0.0 }
    }
}
