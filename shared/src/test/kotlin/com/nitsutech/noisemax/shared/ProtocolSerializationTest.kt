package com.nitsutech.noisemax.shared

import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Test

class ProtocolSerializationTest {
    @Test
    fun roundTripsStatusAndSchedulesAndSettings() {
        val status = TvStatus(
            currentDb = -6.5f,
            targetDb = -10.0f,
            effectiveDb = -6.5f,
            isRamping = true,
            rampRemainingSec = 42,
            outputMode = OutputMode.TV_HDMI,
            controlMode = ControlMode.MANUAL_OVERRIDE,
            activeScheduleId = "night",
            activeScheduleName = "Night",
            serviceEnabled = true,
            dspActive = true,
            dspError = null,
            pinRequired = false,
            deviceName = "Living Room TV",
        )
        val decodedStatus = NoiseMaxJson.decodeFromString<TvStatus>(NoiseMaxJson.encodeToString(status))
        assertEquals(status, decodedStatus)

        val request = AttenuateRequest(targetDb = -8.0f, rampSeconds = 30, mode = ControlMode.MANUAL_OVERRIDE)
        val decodedReq = NoiseMaxJson.decodeFromString<AttenuateRequest>(NoiseMaxJson.encodeToString(request))
        assertEquals(request, decodedReq)

        val schedules = SchedulesPayload(
            listOf(
                ScheduleRule(
                    id = "1",
                    name = "Night",
                    enabled = true,
                    startMinute = 1380,
                    endMinute = 480,
                    daysOfWeek = setOf(1, 2, 3),
                    targetDb = -8.0f,
                    transitionSeconds = 60,
                )
            )
        )
        val decodedSchedules = NoiseMaxJson.decodeFromString<SchedulesPayload>(NoiseMaxJson.encodeToString(schedules))
        assertEquals(schedules, decodedSchedules)

        val settings = TvSettings(serviceEnabled = true, bypassOnBluetooth = true, pin = "1234", deviceName = "TV", defaultRampSeconds = 45)
        val decodedSettings = NoiseMaxJson.decodeFromString<TvSettings>(NoiseMaxJson.encodeToString(settings))
        assertEquals(settings, decodedSettings)
    }
}
