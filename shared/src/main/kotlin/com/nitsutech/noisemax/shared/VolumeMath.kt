package com.nitsutech.noisemax.shared

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Converts DSP attenuation in dB and TV system volume steps into intuitive percentages.
 */
object VolumeMath {
    fun shownVolumePercent(step: Int, maxStep: Int): Int {
        val safeMax = maxStep.coerceAtLeast(1)
        val safeStep = step.coerceIn(0, safeMax)
        return ((safeStep.toFloat() / safeMax.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
    }

    fun perceivedScale(db: Float): Float {
        val clamped = GainRampEngine.clampDb(db)
        return 2.0.pow(clamped.toDouble() / 10.0).toFloat()
    }

    fun realVolumePercent(shownPercent: Int, effectiveDb: Float): Int {
        val clampedShown = shownPercent.coerceIn(0, 100)
        return (clampedShown * perceivedScale(effectiveDb)).roundToInt().coerceIn(0, 100)
    }

    fun attenuationPercentLabel(db: Float): Int {
        return (perceivedScale(db) * 100f).roundToInt().coerceIn(1, 100)
    }
}
