package com.phantom.tube.core.audio

import android.media.audiofx.Equalizer

/**
 * Small wrapper around [Equalizer] for the music player.
 *
 * The song plays inside a WebView, so the app cannot reach its audio session. The effect is
 * attached to the device output mix (session 0). Devices that block this simply report
 * [isAvailable] = false and the UI stays in "off" mode.
 */
object PhantomEqualizer {

    private var equalizer: Equalizer? = null
    private var failedOnce = false

    val isAvailable: Boolean
        get() = ensure() != null

    val isEnabled: Boolean
        get() = equalizer?.enabled == true

    val bandCount: Int
        get() = equalizer?.numberOfBands?.toInt() ?: 0

    val minLevel: Short
        get() = try {
            equalizer?.bandLevelRange?.get(0) ?: -1500
        } catch (_: Exception) {
            -1500
        }

    val maxLevel: Short
        get() = try {
            equalizer?.bandLevelRange?.get(1) ?: 1500
        } catch (_: Exception) {
            1500
        }

    /** Centre frequency of each band, in Hz, formatted for the UI. */
    fun bandLabels(): List<String> {
        val eq = ensure() ?: return emptyList()
        val labels = mutableListOf<String>()
        try {
            for (band in 0 until eq.numberOfBands.toInt()) {
                val mHz = eq.getCenterFreq(band.toShort())
                val hz = mHz / 1000
                labels.add(if (hz >= 1000) "${hz / 1000} kHz" else "$hz Hz")
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return labels
    }

    fun bandLevel(band: Int): Short {
        val eq = ensure() ?: return 0
        return try {
            eq.getBandLevel(band.toShort())
        } catch (_: Exception) {
            0
        }
    }

    fun setBandLevel(band: Int, level: Short) {
        val eq = ensure() ?: return
        try {
            eq.setBandLevel(band.toShort(), level)
            if (!eq.enabled) eq.enabled = true
        } catch (_: Exception) {
        }
    }

    fun setEnabled(enabled: Boolean) {
        val eq = ensure() ?: return
        try {
            eq.enabled = enabled
        } catch (_: Exception) {
        }
    }

    /** Preset shapes, scaled into the level range of the device. */
    fun applyPreset(preset: Preset) {
        val eq = ensure() ?: return
        val min = minLevel.toFloat()
        val max = maxLevel.toFloat()
        fun level(fraction: Float): Short = (min + (max - min) * fraction).toInt().toShort()
        try {
            val count = eq.numberOfBands.toInt()
            for (band in 0 until count) {
                val fraction = preset.curve(band, count)
                eq.setBandLevel(band.toShort(), level(fraction))
            }
            eq.enabled = true
        } catch (_: Exception) {
        }
    }

    fun release() {
        try {
            equalizer?.release()
        } catch (_: Exception) {
        }
        equalizer = null
    }

    private fun ensure(): Equalizer? {
        equalizer?.let { return it }
        if (failedOnce) return null
        return try {
            Equalizer(0, 0).also { equalizer = it }
        } catch (_: Exception) {
            failedOnce = true
            null
        }
    }

    enum class Preset(private val label: String) {
        FLAT("Flat"),
        BASS("Bass"),
        VOCAL("Vocal"),
        TREBLE("Treble");

        val displayName: String get() = label

        /** 0 = lowest band, 1 = highest band. Value 0..1 maps to the minimum..maximum level. */
        fun curve(band: Int, count: Int): Float {
            if (count <= 1) return 0.5f
            val position = band.toFloat() / (count - 1)
            return when (this) {
                FLAT -> 0.5f
                BASS -> 0.9f - position * 0.7f
                VOCAL -> 0.35f + (1f - kotlin.math.abs(position - 0.5f) * 2f) * 0.55f
                TREBLE -> 0.2f + position * 0.7f
            }
        }
    }
}
