package com.nitsutech.noisemax.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GainRampEngineTest {
    @Test
    fun instantRampCompletesImmediately() {
        val engine = GainRampEngine(0.0f)
        engine.setTarget(-10.0f, durationSeconds = 0, nowMs = 1000L)
        val s = engine.sample(1000L)
        assertEquals(-10.0f, s.currentDb, 0.01f)
        assertEquals(-10.0f, s.targetDb, 0.01f)
        assertFalse(s.isRamping)
        assertEquals(0, s.remainingSeconds)
    }

    @Test
    fun smoothRampInterpolatesAndClamps() {
        val engine = GainRampEngine(0.0f)
        engine.setTarget(-40.0f, durationSeconds = 10, nowMs = 1000L)

        val start = engine.sample(1000L)
        assertEquals(0.0f, start.currentDb, 0.01f)
        assertTrue(start.isRamping)

        val mid = engine.sample(6000L)
        assertEquals(-15.0f, mid.currentDb, 0.1f)
        assertTrue(mid.isRamping)
        assertEquals(5, mid.remainingSeconds)

        val end = engine.sample(11000L)
        assertEquals(-30.0f, end.currentDb, 0.01f)
        assertFalse(end.isRamping)
        assertEquals(0, end.remainingSeconds)
    }

    @Test
    fun retargetingMidRampAvoidsJump() {
        val engine = GainRampEngine(0.0f)
        engine.setTarget(-12.0f, durationSeconds = 10, nowMs = 0L)
        val halfway = engine.sample(5000L)
        assertEquals(-6.0f, halfway.currentDb, 0.1f)

        engine.setTarget(0.0f, durationSeconds = 6, nowMs = 5000L)
        val rightAfterRetarget = engine.sample(5000L)
        assertEquals(-6.0f, rightAfterRetarget.currentDb, 0.1f)
        assertTrue(rightAfterRetarget.isRamping)

        val finished = engine.sample(11000L)
        assertEquals(0.0f, finished.currentDb, 0.01f)
        assertFalse(finished.isRamping)
    }
}
