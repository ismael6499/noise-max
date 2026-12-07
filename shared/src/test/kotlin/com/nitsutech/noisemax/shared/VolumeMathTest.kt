package com.nitsutech.noisemax.shared

import org.junit.Assert.assertEquals
import org.junit.Test

class VolumeMathTest {
    @Test
    fun calculatesShownAndRealVolumePercentages() {
        assertEquals(100, VolumeMath.attenuationPercentLabel(0.0f))
        assertEquals(50, VolumeMath.attenuationPercentLabel(-10.0f))
        assertEquals(25, VolumeMath.attenuationPercentLabel(-20.0f))

        assertEquals(80, VolumeMath.shownVolumePercent(step = 12, maxStep = 15))
        assertEquals(40, VolumeMath.realVolumePercent(shownPercent = 80, effectiveDb = -10.0f))
        assertEquals(80, VolumeMath.realVolumePercent(shownPercent = 80, effectiveDb = 0.0f))
    }

    @Test
    fun guardsAgainstZeroMaxStep() {
        assertEquals(0, VolumeMath.shownVolumePercent(step = 0, maxStep = 0))
    }
}
