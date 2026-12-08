package com.nitsutech.noisemax.tv.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import com.nitsutech.noisemax.shared.AttenuateRequest
import com.nitsutech.noisemax.shared.ControlMode
import com.nitsutech.noisemax.shared.DailyResetEvaluator
import com.nitsutech.noisemax.shared.GainRampEngine
import com.nitsutech.noisemax.shared.OutputMode
import com.nitsutech.noisemax.shared.ScheduleEvaluator
import com.nitsutech.noisemax.shared.ScheduleRule
import com.nitsutech.noisemax.shared.TvSettings
import com.nitsutech.noisemax.shared.TvStatus
import com.nitsutech.noisemax.tv.R
import com.nitsutech.noisemax.tv.audio.AudioOutputMonitor
import com.nitsutech.noisemax.tv.audio.DspAttenuator
import com.nitsutech.noisemax.tv.network.LanApiServer
import com.nitsutech.noisemax.tv.network.MdnsAdvertiser
import com.nitsutech.noisemax.tv.storage.TvPreferencesStore
import com.nitsutech.noisemax.tv.ui.TvMainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Calendar

class NoiseMaxService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private lateinit var prefsStore: TvPreferencesStore
    private lateinit var audioManager: AudioManager
    private lateinit var dspAttenuator: DspAttenuator
    private lateinit var outputMonitor: AudioOutputMonitor
    private lateinit var mdnsAdvertiser: MdnsAdvertiser
    private var wifiLock: WifiManager.WifiLock? = null
    private var volumeReceiverRegistered = false
    private var apiServer: LanApiServer? = null
    private var tickerJob: Job? = null

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            serviceScope.launch {
                evaluateAndTick(forceScheduleCheck = false)
            }
        }
    }

    private val lock = Any()
    private val rampEngine = GainRampEngine(0.0f)
    private var settings = TvSettings()
    private var schedules = emptyList<ScheduleRule>()
    private var controlMode = ControlMode.AUTO_SCHEDULE
    private var lastAppliedScheduleId: String? = null
    private var activeScheduleId: String? = null
    private var activeScheduleName: String? = null
    private var lastDailyResetDate: String? = null
    private var suppressedScheduleId: String? = null
    private var wasBypassed = false
    private var bypassExitTimeMs = 0L

    override fun onCreate() {
        super.onCreate()
        prefsStore = TvPreferencesStore(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        dspAttenuator = DspAttenuator()
        outputMonitor = AudioOutputMonitor(this)
        mdnsAdvertiser = MdnsAdvertiser(this)

        synchronized(lock) {
            settings = prefsStore.loadSettings()
            schedules = prefsStore.loadSchedules()
            controlMode = prefsStore.loadControlMode()
            lastDailyResetDate = prefsStore.loadLastDailyResetDate()
            suppressedScheduleId = prefsStore.loadSuppressedScheduleId()
            if (controlMode == ControlMode.MANUAL_OVERRIDE) {
                rampEngine.setTarget(prefsStore.loadManualTargetDb(), 0, System.currentTimeMillis())
            }
        }

        ensureNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())

        dspAttenuator.attach()
        outputMonitor.start()
        acquireWifiLock()
        registerVolumeReceiver()

        val server = LanApiServer(
            scope = serviceScope,
            statusFlow = _status.asStateFlow(),
            getPin = { synchronized(lock) { settings.pin } },
            onAttenuate = ::handleAttenuateRequest,
            getSchedules = { synchronized(lock) { schedules } },
            onSaveSchedules = ::handleSaveSchedules,
            getSettings = { synchronized(lock) { settings } },
            onSaveSettings = ::handleSaveSettings,
        )
        val boundPort = server.start()
        apiServer = server
        val safeName = "NoiseMax-${settings.deviceName.replace(Regex("[^A-Za-z0-9_-]"), "").ifBlank { "TV" }}"
        mdnsAdvertiser.register(safeName, boundPort)
        _lanEndpoint.value = resolveLocalIpAddress()?.let { "$it:$boundPort" }

        _isRunning.value = true
        evaluateAndTick(forceScheduleCheck = true)
        startTicker()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        _isRunning.value = false
        tickerJob?.cancel()
        unregisterVolumeReceiver()
        releaseWifiLock()
        mdnsAdvertiser.unregister()
        apiServer?.stop()
        outputMonitor.stop()
        dspAttenuator.release()
        _status.value = _status.value.copy(
            serviceEnabled = false,
            dspActive = false,
            effectiveDb = 0.0f,
            isRamping = false,
            rampRemainingSec = 0,
        )
        _lanEndpoint.value = null
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = serviceScope.launch {
            var lastScheduleEvalMs = 0L
            while (isActive) {
                val now = System.currentTimeMillis()
                val checkSchedule = now - lastScheduleEvalMs >= SCHEDULE_CHECK_INTERVAL_MS
                if (checkSchedule) {
                    lastScheduleEvalMs = now
                }
                val isRamping = evaluateAndTick(forceScheduleCheck = checkSchedule)
                val port = apiServer?.boundPort
                if (port != null && _lanEndpoint.value == null) {
                    _lanEndpoint.value = resolveLocalIpAddress()?.let { "$it:$port" }
                }
                delay(if (isRamping) RAMP_TICK_MS else IDLE_TICK_MS)
            }
        }
    }

    private fun handleAttenuateRequest(req: AttenuateRequest): TvStatus {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            suppressedScheduleId = null
            prefsStore.saveSuppressedScheduleId(null)
            controlMode = req.mode
            prefsStore.saveControlMode(controlMode)
            if (controlMode == ControlMode.MANUAL_OVERRIDE) {
                val clamped = GainRampEngine.clampDb(req.targetDb)
                prefsStore.saveManualTargetDb(clamped)
                rampEngine.setTarget(clamped, req.rampSeconds, now)
                lastAppliedScheduleId = null
                activeScheduleId = null
                activeScheduleName = null
            } else {
                lastAppliedScheduleId = null
            }
        }
        evaluateAndTick(forceScheduleCheck = true)
        return _status.value
    }

    private fun handleSaveSchedules(updated: List<ScheduleRule>): List<ScheduleRule> {
        synchronized(lock) {
            schedules = updated
            prefsStore.saveSchedules(updated)
            lastAppliedScheduleId = null
            suppressedScheduleId = null
            prefsStore.saveSuppressedScheduleId(null)
        }
        evaluateAndTick(forceScheduleCheck = true)
        return updated
    }

    private fun handleSaveSettings(updated: TvSettings): TvSettings {
        val cleaned = updated.copy(
            pin = updated.pin.trim().take(8),
            deviceName = updated.deviceName.trim().ifBlank { "Chromecast TV" },
            defaultRampSeconds = updated.defaultRampSeconds.coerceIn(0, 600),
            dailyResetMinute = updated.dailyResetMinute.coerceIn(0, 1439),
        )
        val nameChanged: Boolean
        synchronized(lock) {
            val prevResetMinute = settings.dailyResetMinute
            val prevResetEnabled = settings.dailyResetEnabled
            nameChanged = settings.deviceName != cleaned.deviceName
            settings = cleaned
            prefsStore.saveSettings(cleaned)

            if (cleaned.dailyResetEnabled && (!prevResetEnabled || cleaned.dailyResetMinute != prevResetMinute)) {
                val cal = Calendar.getInstance()
                val minuteNow = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
                if (cleaned.dailyResetMinute > minuteNow) {
                    lastDailyResetDate = null
                    prefsStore.saveLastDailyResetDate(null)
                }
            }
        }
        if (nameChanged) {
            val port = apiServer?.boundPort
            if (port != null) {
                val safeName = "NoiseMax-${cleaned.deviceName.replace(Regex("[^A-Za-z0-9_-]"), "").ifBlank { "TV" }}"
                mdnsAdvertiser.register(safeName, port)
            }
        }
        evaluateAndTick(forceScheduleCheck = true)
        return cleaned
    }

    private fun evaluateAndTick(forceScheduleCheck: Boolean): Boolean {
        val now = System.currentTimeMillis()
        val outputMode = outputMonitor.outputMode.value
        val volStep = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val maxVolStep = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)

        synchronized(lock) {
            if (!settings.serviceEnabled) {
                dspAttenuator.setGainDb(0.0f)
                val sample = rampEngine.sample(now)
                _status.value = TvStatus(
                    currentDb = sample.currentDb,
                    targetDb = sample.targetDb,
                    effectiveDb = 0.0f,
                    isRamping = false,
                    rampRemainingSec = 0,
                    outputMode = outputMode,
                    controlMode = controlMode,
                    activeScheduleId = activeScheduleId,
                    activeScheduleName = activeScheduleName,
                    serviceEnabled = false,
                    dspActive = dspAttenuator.isActive,
                    dspError = dspAttenuator.lastError,
                    pinRequired = false,
                    deviceName = settings.deviceName,
                    tvVolumeStep = volStep,
                    tvMaxVolumeStep = maxVolStep,
                )
                return false
            }

            if (forceScheduleCheck) {
                val cal = Calendar.getInstance()
                val rawDay = cal.get(Calendar.DAY_OF_WEEK)
                val isoDay = if (rawDay == Calendar.SUNDAY) 7 else rawDay - 1
                val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
                val today = "%04d-%02d-%02d".format(
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH) + 1,
                    cal.get(Calendar.DAY_OF_MONTH),
                )

                if (DailyResetEvaluator.shouldReset(
                        enabled = settings.dailyResetEnabled,
                        resetMinute = settings.dailyResetMinute,
                        lastResetDate = lastDailyResetDate,
                        currentDate = today,
                        currentMinuteOfDay = minuteOfDay,
                    )
                ) {
                    lastDailyResetDate = today
                    prefsStore.saveLastDailyResetDate(today)
                    controlMode = ControlMode.AUTO_SCHEDULE
                    prefsStore.saveControlMode(ControlMode.AUTO_SCHEDULE)
                    prefsStore.saveManualTargetDb(0.0f)
                    lastAppliedScheduleId = null
                    activeScheduleId = null
                    activeScheduleName = null
                    val currentMatch = ScheduleEvaluator.evaluate(schedules, isoDay, minuteOfDay)
                    suppressedScheduleId = currentMatch?.rule?.id
                    prefsStore.saveSuppressedScheduleId(suppressedScheduleId)
                    val resetRamp = if (settings.dailyResetInstant) 0 else settings.defaultRampSeconds
                    rampEngine.setTarget(0.0f, resetRamp, now)
                }

                if (controlMode == ControlMode.AUTO_SCHEDULE) {
                    val rawMatch = ScheduleEvaluator.evaluate(schedules, isoDay, minuteOfDay)
                    if (rawMatch == null && suppressedScheduleId != null) {
                        suppressedScheduleId = null
                        prefsStore.saveSuppressedScheduleId(null)
                    }
                    val match = if (rawMatch != null && rawMatch.rule.id == suppressedScheduleId) null else rawMatch

                    if (match != null) {
                        activeScheduleId = match.rule.id
                        activeScheduleName = match.rule.name
                        if (lastAppliedScheduleId != match.rule.id ||
                            kotlin.math.abs(rampEngine.sample(now).targetDb - match.rule.targetDb) > 0.05f
                        ) {
                            rampEngine.setTarget(match.rule.targetDb, match.rule.transitionSeconds, now)
                            lastAppliedScheduleId = match.rule.id
                        }
                    } else {
                        activeScheduleId = null
                        activeScheduleName = null
                        if (lastAppliedScheduleId != null || kotlin.math.abs(rampEngine.sample(now).targetDb) > 0.05f) {
                            val exitRamp = if (settings.dailyResetEnabled && suppressedScheduleId != null) 0 else settings.defaultRampSeconds
                            rampEngine.setTarget(0.0f, exitRamp, now)
                            lastAppliedScheduleId = null
                        }
                    }
                }
            }

            val sample = rampEngine.sample(now)
            val bypassed = settings.bypassOnBluetooth && outputMode != OutputMode.TV_HDMI
            val effectiveDb: Float
            val bypassRamping: Boolean

            if (bypassed) {
                wasBypassed = true
                effectiveDb = 0.0f
                bypassRamping = false
            } else {
                if (wasBypassed) {
                    wasBypassed = false
                    bypassExitTimeMs = now
                }
                val elapsedSinceExit = now - bypassExitTimeMs
                if (bypassExitTimeMs > 0L && elapsedSinceExit < BYPASS_RETURN_RAMP_MS) {
                    val factor = (elapsedSinceExit.toFloat() / BYPASS_RETURN_RAMP_MS.toFloat()).coerceIn(0f, 1f)
                    effectiveDb = sample.currentDb * factor
                    bypassRamping = true
                } else {
                    bypassExitTimeMs = 0L
                    effectiveDb = sample.currentDb
                    bypassRamping = false
                }
            }

            dspAttenuator.setGainDb(effectiveDb)

            _status.value = TvStatus(
                currentDb = sample.currentDb,
                targetDb = sample.targetDb,
                effectiveDb = effectiveDb,
                isRamping = sample.isRamping || bypassRamping,
                rampRemainingSec = sample.remainingSeconds,
                outputMode = outputMode,
                controlMode = controlMode,
                activeScheduleId = activeScheduleId,
                activeScheduleName = activeScheduleName,
                serviceEnabled = settings.serviceEnabled,
                dspActive = dspAttenuator.isActive,
                dspError = dspAttenuator.lastError,
                pinRequired = false,
                deviceName = settings.deviceName,
                tvVolumeStep = volStep,
                tvMaxVolumeStep = maxVolStep,
            )

            return sample.isRamping || bypassRamping
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_MIN,
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, TvMainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
    }

    @Suppress("DEPRECATION")
    private fun acquireWifiLock() {
        try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm.createWifiLock(mode, "noisemax_lan_lock").apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Throwable) {
        }
    }

    private fun releaseWifiLock() {
        try {
            if (wifiLock?.isHeld == true) {
                wifiLock?.release()
            }
        } catch (_: Throwable) {
        }
        wifiLock = null
    }

    private fun registerVolumeReceiver() {
        if (volumeReceiverRegistered) return
        try {
            val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(volumeReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(volumeReceiver, filter)
            }
            volumeReceiverRegistered = true
        } catch (_: Throwable) {
        }
    }

    private fun unregisterVolumeReceiver() {
        if (!volumeReceiverRegistered) return
        try {
            unregisterReceiver(volumeReceiver)
        } catch (_: Throwable) {
        }
        volumeReceiverRegistered = false
    }

    private fun resolveLocalIpAddress(): String? {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                for (addr in intf.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return addr.hostAddress
                    }
                }
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        private const val CHANNEL_ID = "noisemax_tv_bg"
        private const val NOTIFICATION_ID = 1001
        private const val RAMP_TICK_MS = 250L
        private const val IDLE_TICK_MS = 1000L
        private const val SCHEDULE_CHECK_INTERVAL_MS = 15_000L
        private const val BYPASS_RETURN_RAMP_MS = 5_000L

        const val ACTION_STOP = "com.nitsutech.noisemax.tv.STOP"

        private val _status = MutableStateFlow(TvStatus())
        val status: StateFlow<TvStatus> = _status.asStateFlow()

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _lanEndpoint = MutableStateFlow<String?>(null)
        val lanEndpoint: StateFlow<String?> = _lanEndpoint.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, NoiseMaxService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, NoiseMaxService::class.java))
        }
    }
}
