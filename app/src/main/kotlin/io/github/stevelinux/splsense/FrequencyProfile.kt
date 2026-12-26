package io.github.stevelinux.splsense

import io.github.stevelinux.splsense.core.FrequencyCorrection
import io.github.stevelinux.splsense.core.MicrophoneFile

/** What the user set up for one microphone's frequency response. */
data class FrequencyProfile(
    val fileName: String? = null,
    val fileText: String? = null,
    /** dB for each of [FrequencyCorrection.OCTAVES]. */
    val octaves: List<Double> = FLAT,
) {
    val correction by lazy { FrequencyCorrection(fileText?.let(MicrophoneFile::parse), octaves) }

    val summary: String
        get() = listOfNotNull(fileName, "octaves".takeIf { octaves != FLAT }).joinToString(" + ")

    companion object {
        val FLAT = FrequencyCorrection.OCTAVES.map { 0.0 }
    }
}
