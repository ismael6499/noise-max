package com.nitsutech.noisemax.shared

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

object Constants {
    const val MDNS_SERVICE_TYPE = "_noisemax._tcp."
    const val DEFAULT_PORT = 8765
    const val MIN_ATTENUATION_DB = -30.0f
    const val MAX_ATTENUATION_DB = 0.0f
    const val HEADER_PIN = "X-NoiseMax-Pin"
    const val APP_VERSION = "1.0.3"
    const val DEFAULT_DAILY_RESET_MINUTE = 5 * 60
}

val NoiseMaxJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

@Serializable
enum class OutputMode {
    TV_HDMI,
    BLUETOOTH_BYPASS,
    HEADPHONES_BYPASS,
}

@Serializable
enum class ControlMode {
    AUTO_SCHEDULE,
    MANUAL_OVERRIDE,
}

@Serializable
data class ScheduleRule(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    val startMinute: Int,
    val endMinute: Int,
    val daysOfWeek: Set<Int> = setOf(1, 2, 3, 4, 5, 6, 7),
    val targetDb: Float,
    val transitionSeconds: Int = 60,
)

@Serializable
data class TvSettings(
    val serviceEnabled: Boolean = true,
    val bypassOnBluetooth: Boolean = true,
    val pin: String = "",
    val deviceName: String = "Chromecast TV",
    val defaultRampSeconds: Int = 60,
    val dailyResetEnabled: Boolean = true,
    val dailyResetMinute: Int = Constants.DEFAULT_DAILY_RESET_MINUTE,
    val dailyResetInstant: Boolean = true,
)

@Serializable
data class TvStatus(
    val currentDb: Float = 0.0f,
    val targetDb: Float = 0.0f,
    val effectiveDb: Float = 0.0f,
    val isRamping: Boolean = false,
    val rampRemainingSec: Int = 0,
    val outputMode: OutputMode = OutputMode.TV_HDMI,
    val controlMode: ControlMode = ControlMode.AUTO_SCHEDULE,
    val activeScheduleId: String? = null,
    val activeScheduleName: String? = null,
    val serviceEnabled: Boolean = true,
    val dspActive: Boolean = false,
    val dspError: String? = null,
    val pinRequired: Boolean = false,
    val deviceName: String = "Chromecast TV",
    val appVersion: String = Constants.APP_VERSION,
    val tvVolumeStep: Int = 15,
    val tvMaxVolumeStep: Int = 15,
)

@Serializable
data class AttenuateRequest(
    val targetDb: Float,
    val rampSeconds: Int = 60,
    val mode: ControlMode = ControlMode.MANUAL_OVERRIDE,
)

@Serializable
data class SchedulesPayload(
    val schedules: List<ScheduleRule>,
)

@Serializable
data class ApiResponse<T>(
    val ok: Boolean = true,
    val data: T? = null,
    val error: String? = null,
)

@Serializable
data class ErrorResponse(
    val ok: Boolean = false,
    val error: String,
    val code: Int = 400,
)
