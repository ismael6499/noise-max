package com.nitsutech.noisemax.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ScheduleEvaluatorTest {
    @Test
    fun sameDayWindowMatchesInsideAndNotOutside() {
        val rule = ScheduleRule(
            id = "siesta",
            name = "Afternoon",
            enabled = true,
            startMinute = 14 * 60,
            endMinute = 16 * 60,
            daysOfWeek = setOf(1, 2, 3, 4, 5),
            targetDb = -6.0f,
        )
        assertNull(ScheduleEvaluator.evaluate(listOf(rule), dayOfWeek = 1, minuteOfDay = 13 * 60 + 59))
        assertNotNull(ScheduleEvaluator.evaluate(listOf(rule), dayOfWeek = 1, minuteOfDay = 14 * 60))
        assertNull(ScheduleEvaluator.evaluate(listOf(rule), dayOfWeek = 1, minuteOfDay = 16 * 60))
        assertNull(ScheduleEvaluator.evaluate(listOf(rule), dayOfWeek = 6, minuteOfDay = 15 * 60))
    }

    @Test
    fun overnightWindowWrapsAcrossMidnight() {
        val rule = ScheduleRule(
            id = "night",
            name = "Night Mode",
            enabled = true,
            startMinute = 23 * 60,
            endMinute = 8 * 60,
            daysOfWeek = setOf(1), // Monday night into Tuesday morning
            targetDb = -8.0f,
        )
        assertNotNull(ScheduleEvaluator.evaluate(listOf(rule), dayOfWeek = 1, minuteOfDay = 23 * 60 + 30))
        assertNotNull(ScheduleEvaluator.evaluate(listOf(rule), dayOfWeek = 2, minuteOfDay = 3 * 60))
        assertNull(ScheduleEvaluator.evaluate(listOf(rule), dayOfWeek = 2, minuteOfDay = 8 * 60))
        assertNull(ScheduleEvaluator.evaluate(listOf(rule), dayOfWeek = 1, minuteOfDay = 3 * 60))
    }

    @Test
    fun overlappingRulesPickStrongestAttenuationAndIgnoreDisabled() {
        val soft = ScheduleRule(
            id = "soft",
            name = "Soft",
            enabled = true,
            startMinute = 20 * 60,
            endMinute = 23 * 60,
            daysOfWeek = setOf(1, 2, 3, 4, 5, 6, 7),
            targetDb = -4.0f,
        )
        val strong = ScheduleRule(
            id = "strong",
            name = "Strong",
            enabled = true,
            startMinute = 21 * 60,
            endMinute = 22 * 60,
            daysOfWeek = setOf(1, 2, 3, 4, 5, 6, 7),
            targetDb = -12.0f,
        )
        val disabled = ScheduleRule(
            id = "disabled",
            name = "Disabled",
            enabled = false,
            startMinute = 21 * 60,
            endMinute = 22 * 60,
            daysOfWeek = setOf(1, 2, 3, 4, 5, 6, 7),
            targetDb = -25.0f,
        )
        val match = ScheduleEvaluator.evaluate(listOf(soft, strong, disabled), dayOfWeek = 3, minuteOfDay = 21 * 60 + 30)
        assertEquals("strong", match?.rule?.id)
    }
}
