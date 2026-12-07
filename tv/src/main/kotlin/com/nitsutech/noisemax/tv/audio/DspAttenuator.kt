package com.nitsutech.noisemax.tv.audio

import android.media.audiofx.DynamicsProcessing
import com.nitsutech.noisemax.shared.GainRampEngine
import kotlin.math.abs

/**
 * Applies invisible global audio attenuation in decibels on output mix session 0
 * via Android's DynamicsProcessing AudioEffect without touching system volume UI.
 */
class DspAttenuator {
    private var effect: DynamicsProcessing? = null
    private var lastAppliedDb: Float = 0.0f

    var isActive: Boolean = false
        private set

    var lastError: String? = null
        private set

    @Synchronized
    fun attach(): Boolean {
        if (effect != null) return true
        return try {
            val config = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                CHANNEL_COUNT,
                false,
                0,
                false,
                0,
                false,
                0,
                true,
            ).build()

            val dp = DynamicsProcessing(0, 0, config)
            val transparentLimiter = DynamicsProcessing.Limiter(
                true,
                true,
                0,
                5.0f,
                100.0f,
                1.0f,
                0.0f,
                0.0f,
            )
            dp.setLimiterAllChannelsTo(transparentLimiter)
            dp.setInputGainAllChannelsTo(0.0f)
            dp.enabled = false
            effect = dp
            isActive = true
            lastError = null
            true
        } catch (t: Throwable) {
            isActive = false
            lastError = t.message ?: t.javaClass.simpleName
            releaseInternal()
            false
        }
    }

    @Synchronized
    fun setGainDb(db: Float) {
        val clamped = GainRampEngine.clampDb(db)
        val dp = effect ?: if (attach()) effect else return
        if (dp == null) return

        try {
            val shouldBypass = clamped >= -0.05f
            if (shouldBypass) {
                if (dp.enabled || abs(lastAppliedDb) > 0.05f) {
                    dp.setInputGainAllChannelsTo(0.0f)
                    dp.enabled = false
                    lastAppliedDb = 0.0f
                }
            } else {
                if (!dp.enabled) {
                    dp.enabled = true
                }
                if (abs(clamped - lastAppliedDb) >= 0.02f || lastAppliedDb == 0.0f) {
                    dp.setInputGainAllChannelsTo(clamped)
                    lastAppliedDb = clamped
                }
            }
            isActive = true
            lastError = null
        } catch (t: Throwable) {
            isActive = false
            lastError = t.message ?: t.javaClass.simpleName
            releaseInternal()
        }
    }

    @Synchronized
    fun release() {
        releaseInternal()
        isActive = false
    }

    private fun releaseInternal() {
        try {
            effect?.enabled = false
            effect?.release()
        } catch (_: Throwable) {
        } finally {
            effect = null
            lastAppliedDb = 0.0f
        }
    }

    companion object {
        private const val CHANNEL_COUNT = 2
    }
}
