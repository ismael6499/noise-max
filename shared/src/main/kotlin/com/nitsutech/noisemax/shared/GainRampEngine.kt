package com.nitsutech.noisemax.shared

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos

data class RampSample(
    val currentDb: Float,
    val targetDb: Float,
    val isRamping: Boolean,
    val remainingSeconds: Int,
)

/**
 * Computes smooth, imperceptible gain transitions in decibels.
 * Retargeting mid-ramp seamlessly continues from the current interpolated value.
 */
class GainRampEngine(initialDb: Float = 0.0f) {
    private var startDb: Float = clampDb(initialDb)
    private var currentDb: Float = clampDb(initialDb)
    private var targetDb: Float = clampDb(initialDb)
    private var startTimeMs: Long = 0L
    private var durationMs: Long = 0L

    fun setTarget(newTargetDb: Float, durationSeconds: Int, nowMs: Long) {
        val currentSample = sample(nowMs)
        val clampedTarget = clampDb(newTargetDb)
        val safeDurationSec = durationSeconds.coerceAtLeast(0)

        if (safeDurationSec == 0 || abs(clampedTarget - currentSample.currentDb) < 0.01f) {
            startDb = clampedTarget
            currentDb = clampedTarget
            targetDb = clampedTarget
            startTimeMs = nowMs
            durationMs = 0L
            return
        }

        startDb = currentSample.currentDb
        currentDb = currentSample.currentDb
        targetDb = clampedTarget
        startTimeMs = nowMs
        durationMs = safeDurationSec * 1000L
    }

    fun sample(nowMs: Long): RampSample {
        if (durationMs <= 0L) {
            return RampSample(
                currentDb = targetDb,
                targetDb = targetDb,
                isRamping = false,
                remainingSeconds = 0,
            )
        }

        val elapsedMs = nowMs - startTimeMs
        if (elapsedMs >= durationMs) {
            currentDb = targetDb
            startDb = targetDb
            durationMs = 0L
            return RampSample(
                currentDb = targetDb,
                targetDb = targetDb,
                isRamping = false,
                remainingSeconds = 0,
            )
        }

        if (elapsedMs <= 0L) {
            val remaining = ceil(durationMs / 1000.0).toInt().coerceAtLeast(1)
            return RampSample(
                currentDb = startDb,
                targetDb = targetDb,
                isRamping = true,
                remainingSeconds = remaining,
            )
        }

        val progress = (elapsedMs.toDouble() / durationMs.toDouble()).coerceIn(0.0, 1.0)
        val eased = 0.5 * (1.0 - cos(PI * progress))
        val interpolated = clampDb((startDb + (targetDb - startDb) * eased).toFloat())
        currentDb = interpolated
        val remaining = ceil((durationMs - elapsedMs) / 1000.0).toInt().coerceAtLeast(1)
        return RampSample(
            currentDb = interpolated,
            targetDb = targetDb,
            isRamping = true,
            remainingSeconds = remaining,
        )
    }

    companion object {
        fun clampDb(db: Float): Float {
            return db.coerceIn(Constants.MIN_ATTENUATION_DB, Constants.MAX_ATTENUATION_DB)
        }
    }
}
