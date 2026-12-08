package com.nitsutech.noisemax.shared

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyResetEvaluatorTest {
    @Test
    fun resetsOnceAtOrAfterConfiguredTimeOnNewDay() {
        // Before 5:00 AM (e.g. 02:30 AM) does not reset
        assertFalse(
            DailyResetEvaluator.shouldReset(
                enabled = true,
                resetMinute = 300,
                lastResetDate = "2026-12-07",
                currentDate = "2026-12-08",
                currentMinuteOfDay = 150,
            ),
        )

        // Exactly at 5:00 AM resets
        assertTrue(
            DailyResetEvaluator.shouldReset(
                enabled = true,
                resetMinute = 300,
                lastResetDate = "2026-12-07",
                currentDate = "2026-12-08",
                currentMinuteOfDay = 300,
            ),
        )

        // Already reset today -> does not reset again at 14:00
        assertFalse(
            DailyResetEvaluator.shouldReset(
                enabled = true,
                resetMinute = 300,
                lastResetDate = "2026-12-08",
                currentDate = "2026-12-08",
                currentMinuteOfDay = 14 * 60,
            ),
        )
    }

    @Test
    fun resetsImmediatelyOnBootAfterResetTimeWhenLastResetWasYesterdayOrNull() {
        assertTrue(
            DailyResetEvaluator.shouldReset(
                enabled = true,
                resetMinute = 300,
                lastResetDate = "2026-12-07",
                currentDate = "2026-12-08",
                currentMinuteOfDay = 9 * 60 + 15,
            ),
        )
        assertTrue(
            DailyResetEvaluator.shouldReset(
                enabled = true,
                resetMinute = 300,
                lastResetDate = null,
                currentDate = "2026-12-08",
                currentMinuteOfDay = 9 * 60 + 15,
            ),
        )
    }

    @Test
    fun respectsDisabledFlag() {
        assertFalse(
            DailyResetEvaluator.shouldReset(
                enabled = false,
                resetMinute = 300,
                lastResetDate = null,
                currentDate = "2026-12-08",
                currentMinuteOfDay = 10 * 60,
            ),
        )
    }
}
