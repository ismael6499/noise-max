package com.nitsutech.noisemax.shared

/**
 * Determines whether the once-per-day normal-volume reset should fire for the given local date and minute of day.
 */
object DailyResetEvaluator {
    fun shouldReset(
        enabled: Boolean,
        resetMinute: Int,
        lastResetDate: String?,
        currentDate: String,
        currentMinuteOfDay: Int,
    ): Boolean {
        if (!enabled) return false
        if (lastResetDate == currentDate) return false
        val safeResetMinute = resetMinute.coerceIn(0, 1439)
        return currentMinuteOfDay in safeResetMinute..1439
    }
}
