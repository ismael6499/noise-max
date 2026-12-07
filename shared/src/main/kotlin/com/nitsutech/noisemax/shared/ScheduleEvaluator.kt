package com.nitsutech.noisemax.shared

data class ScheduleMatch(
    val rule: ScheduleRule,
)

/**
 * Evaluates active schedule rules against local day of week (1=Mon..7=Sun) and minute of day (0..1439).
 */
object ScheduleEvaluator {
    fun evaluate(
        schedules: List<ScheduleRule>,
        dayOfWeek: Int,
        minuteOfDay: Int,
    ): ScheduleMatch? {
        if (dayOfWeek !in 1..7 || minuteOfDay !in 0..1439) return null
        val previousDay = if (dayOfWeek == 1) 7 else dayOfWeek - 1

        val activeMatches = schedules.filter { rule ->
            if (!rule.enabled || rule.daysOfWeek.isEmpty()) return@filter false
            val start = rule.startMinute.coerceIn(0, 1439)
            val end = rule.endMinute.coerceIn(0, 1439)

            when {
                start == end -> dayOfWeek in rule.daysOfWeek
                start < end -> dayOfWeek in rule.daysOfWeek && minuteOfDay in start until end
                else -> {
                    (dayOfWeek in rule.daysOfWeek && minuteOfDay >= start) ||
                        (previousDay in rule.daysOfWeek && minuteOfDay < end)
                }
            }
        }

        val strongest = activeMatches.minByOrNull { it.targetDb } ?: return null
        return ScheduleMatch(strongest)
    }
}
