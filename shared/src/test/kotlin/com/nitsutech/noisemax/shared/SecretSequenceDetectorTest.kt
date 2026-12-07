package com.nitsutech.noisemax.shared

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretSequenceDetectorTest {
    @Test
    fun unlocksOnExactUpDownLeftRightSequence() {
        val detector = SecretSequenceDetector()
        assertFalse(detector.onInput(DpadDirection.UP))
        assertFalse(detector.onInput(DpadDirection.DOWN))
        assertFalse(detector.onInput(DpadDirection.LEFT))
        assertTrue(detector.onInput(DpadDirection.RIGHT))
    }

    @Test
    fun resetsOnMismatchAndRecoversIfMismatchMatchesFirstStep() {
        val detector = SecretSequenceDetector()
        assertFalse(detector.onInput(DpadDirection.UP))
        assertFalse(detector.onInput(DpadDirection.DOWN))
        // Mismatch with UP restarts at step 1
        assertFalse(detector.onInput(DpadDirection.UP))
        assertFalse(detector.onInput(DpadDirection.DOWN))
        assertFalse(detector.onInput(DpadDirection.LEFT))
        assertTrue(detector.onInput(DpadDirection.RIGHT))
    }
}
