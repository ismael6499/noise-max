package com.nitsutech.noisemax.tv.storage

import android.content.Context
import android.os.Build
import com.nitsutech.noisemax.shared.ControlMode
import com.nitsutech.noisemax.shared.NoiseMaxJson
import com.nitsutech.noisemax.shared.ScheduleRule
import com.nitsutech.noisemax.shared.TvSettings
import kotlinx.serialization.encodeToString

class TvPreferencesStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): TvSettings {
        val raw = prefs.getString(KEY_SETTINGS, null)
        if (raw != null) {
            try {
                return NoiseMaxJson.decodeFromString<TvSettings>(raw)
            } catch (_: Throwable) {
            }
        }
        val defaultName = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Chromecast TV"
        return TvSettings(deviceName = defaultName).also { saveSettings(it) }
    }

    fun saveSettings(settings: TvSettings) {
        prefs.edit().putString(KEY_SETTINGS, NoiseMaxJson.encodeToString(settings)).apply()
    }

    fun loadSchedules(): List<ScheduleRule> {
        val raw = prefs.getString(KEY_SCHEDULES, null)
        if (raw != null) {
            try {
                return NoiseMaxJson.decodeFromString<List<ScheduleRule>>(raw)
            } catch (_: Throwable) {
            }
        }
        val seed = listOf(
            ScheduleRule(
                id = "default-night",
                name = "Night Mode",
                enabled = false,
                startMinute = 23 * 60,
                endMinute = 8 * 60,
                daysOfWeek = setOf(1, 2, 3, 4, 5, 6, 7),
                targetDb = -8.0f,
                transitionSeconds = 120,
            ),
        )
        saveSchedules(seed)
        return seed
    }

    fun saveSchedules(schedules: List<ScheduleRule>) {
        prefs.edit().putString(KEY_SCHEDULES, NoiseMaxJson.encodeToString(schedules)).apply()
    }

    fun loadControlMode(): ControlMode {
        val name = prefs.getString(KEY_CONTROL_MODE, ControlMode.AUTO_SCHEDULE.name)
        return try {
            ControlMode.valueOf(name ?: ControlMode.AUTO_SCHEDULE.name)
        } catch (_: Throwable) {
            ControlMode.AUTO_SCHEDULE
        }
    }

    fun saveControlMode(mode: ControlMode) {
        prefs.edit().putString(KEY_CONTROL_MODE, mode.name).apply()
    }

    fun loadManualTargetDb(): Float = prefs.getFloat(KEY_MANUAL_DB, 0.0f)

    fun saveManualTargetDb(db: Float) {
        prefs.edit().putFloat(KEY_MANUAL_DB, db).apply()
    }

    fun loadLastDailyResetDate(): String? = prefs.getString(KEY_LAST_DAILY_RESET_DATE, null)

    fun saveLastDailyResetDate(date: String?) {
        prefs.edit().putString(KEY_LAST_DAILY_RESET_DATE, date).apply()
    }

    fun loadSuppressedScheduleId(): String? = prefs.getString(KEY_SUPPRESSED_SCHEDULE_ID, null)

    fun saveSuppressedScheduleId(id: String?) {
        prefs.edit().putString(KEY_SUPPRESSED_SCHEDULE_ID, id).apply()
    }

    companion object {
        private const val PREFS_NAME = "noisemax_tv_prefs"
        private const val KEY_SETTINGS = "tv_settings"
        private const val KEY_SCHEDULES = "tv_schedules"
        private const val KEY_CONTROL_MODE = "control_mode"
        private const val KEY_MANUAL_DB = "manual_db"
        private const val KEY_LAST_DAILY_RESET_DATE = "last_daily_reset_date"
        private const val KEY_SUPPRESSED_SCHEDULE_ID = "suppressed_schedule_id"
    }
}
