package com.nitsutech.noisemax.storage

import android.content.Context
import com.nitsutech.noisemax.shared.Constants
import com.nitsutech.noisemax.shared.NoiseMaxJson
import com.nitsutech.noisemax.shared.SavedTvProfile
import com.nitsutech.noisemax.shared.ScheduleRule
import com.nitsutech.noisemax.shared.TvProfileRegistry
import com.nitsutech.noisemax.shared.TvSettings
import com.nitsutech.noisemax.shared.TvStatus
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

@Serializable
data class CachedTvSnapshot(
    val status: TvStatus? = null,
    val schedules: List<ScheduleRule> = emptyList(),
    val settings: TvSettings? = null,
    val updatedAtMs: Long = 0L,
)

class MobilePrefs(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadProfiles(): List<SavedTvProfile> {
        val raw = prefs.getString(KEY_SAVED_TVS, null)
        if (!raw.isNullOrBlank()) {
            try {
                return NoiseMaxJson.decodeFromString<List<SavedTvProfile>>(raw)
                    .sortedByDescending { it.lastUsedAtMs }
            } catch (_: Throwable) {
            }
        }
        val legacyHost = prefs.getString(KEY_HOST, null)?.takeIf { it.isNotBlank() } ?: return emptyList()
        val legacyPort = prefs.getInt(KEY_PORT, Constants.DEFAULT_PORT)
        val legacyName = prefs.getString(KEY_NAME, null) ?: legacyHost
        val legacyPin = prefs.getString(KEY_PIN, "") ?: ""
        val (migrated, target) = TvProfileRegistry.upsertManual(
            profiles = emptyList(),
            host = legacyHost,
            port = legacyPort,
            name = legacyName,
            nowMs = System.currentTimeMillis(),
        )
        val withPin = TvProfileRegistry.updateFromTv(migrated, target.id, pin = legacyPin)
        saveProfiles(withPin)
        saveLastActiveId(target.id)
        return withPin
    }

    fun saveProfiles(profiles: List<SavedTvProfile>) {
        prefs.edit().putString(KEY_SAVED_TVS, NoiseMaxJson.encodeToString(profiles)).apply()
    }

    fun loadLastActiveId(): String? = prefs.getString(KEY_LAST_ACTIVE_TV_ID, null)

    fun saveLastActiveId(id: String?) {
        prefs.edit().putString(KEY_LAST_ACTIVE_TV_ID, id).apply()
    }

    fun loadSnapshot(tvId: String): CachedTvSnapshot? {
        val raw = prefs.getString("$KEY_CACHE_PREFIX$tvId", null) ?: return null
        return try {
            NoiseMaxJson.decodeFromString<CachedTvSnapshot>(raw)
        } catch (_: Throwable) {
            null
        }
    }

    fun saveSnapshot(tvId: String, snapshot: CachedTvSnapshot) {
        prefs.edit().putString("$KEY_CACHE_PREFIX$tvId", NoiseMaxJson.encodeToString(snapshot)).apply()
    }

    fun deleteSnapshot(tvId: String) {
        prefs.edit().remove("$KEY_CACHE_PREFIX$tvId").apply()
    }

    fun loadRampSeconds(): Int = prefs.getInt(KEY_RAMP_SECONDS, 60)

    fun saveRampSeconds(seconds: Int) {
        prefs.edit().putInt(KEY_RAMP_SECONDS, seconds).apply()
    }

    companion object {
        private const val PREFS_NAME = "noisemax_mobile_prefs"
        private const val KEY_SAVED_TVS = "saved_tvs"
        private const val KEY_LAST_ACTIVE_TV_ID = "last_active_tv_id"
        private const val KEY_CACHE_PREFIX = "cached_tv_"
        private const val KEY_HOST = "tv_host"
        private const val KEY_PORT = "tv_port"
        private const val KEY_NAME = "tv_name"
        private const val KEY_PIN = "tv_pin"
        private const val KEY_RAMP_SECONDS = "ramp_seconds"
    }
}
