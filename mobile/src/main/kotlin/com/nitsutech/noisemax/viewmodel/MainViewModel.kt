package com.nitsutech.noisemax.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nitsutech.noisemax.network.ApiResult
import com.nitsutech.noisemax.network.DiscoveredTv
import com.nitsutech.noisemax.network.StreamStopReason
import com.nitsutech.noisemax.network.TvApiClient
import com.nitsutech.noisemax.network.TvDiscoveryClient
import com.nitsutech.noisemax.shared.AttenuateRequest
import com.nitsutech.noisemax.shared.ControlMode
import com.nitsutech.noisemax.shared.SavedTvProfile
import com.nitsutech.noisemax.shared.ScheduleRule
import com.nitsutech.noisemax.shared.TvProfileRegistry
import com.nitsutech.noisemax.shared.TvSettings
import com.nitsutech.noisemax.shared.TvStatus
import com.nitsutech.noisemax.storage.CachedTvSnapshot
import com.nitsutech.noisemax.storage.MobilePrefs
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class ConnectionState {
    CONNECTED,
    RECONNECTING,
    OFFLINE,
}

data class MainUiState(
    val savedTvs: List<SavedTvProfile> = emptyList(),
    val activeTvId: String? = null,
    val connectionState: ConnectionState = ConnectionState.RECONNECTING,
    val status: TvStatus? = null,
    val schedules: List<ScheduleRule> = emptyList(),
    val settings: TvSettings? = null,
    val selectedRampSeconds: Int = 60,
    val sliderDb: Float = -6.0f,
    val pinRequiredPrompt: Boolean = false,
    val discoveredTvs: List<DiscoveredTv> = emptyList(),
    val isScanning: Boolean = false,
    val snackbarMessage: String? = null,
) {
    val activeTv: SavedTvProfile?
        get() = savedTvs.firstOrNull { it.id == activeTvId } ?: savedTvs.firstOrNull()

    val isConnected: Boolean
        get() = connectionState == ConnectionState.CONNECTED

    val connectionError: Boolean
        get() = connectionState == ConnectionState.OFFLINE
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = MobilePrefs(application)
    private val api = TvApiClient()
    private val discovery = TvDiscoveryClient(application)

    private val _uiState = MutableStateFlow(loadInitialState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var syncJob: Job? = null
    private var isForeground = false

    init {
        viewModelScope.launch {
            discovery.discoveredTvs.collect { list ->
                var autoSelectedNewTv = false
                _uiState.update { state ->
                    var updatedProfiles = state.savedTvs
                    var updatedActiveId = state.activeTvId
                    val now = System.currentTimeMillis()

                    list.forEach { tv ->
                        updatedProfiles = TvProfileRegistry.syncDiscoveredIp(
                            updatedProfiles,
                            tv.serviceName,
                            tv.host,
                            tv.port,
                        )
                    }

                    if (updatedProfiles.isEmpty() && list.isNotEmpty()) {
                        val first = list.first()
                        val (nextProfiles, added) = TvProfileRegistry.upsertDiscovered(
                            updatedProfiles,
                            first.serviceName,
                            first.host,
                            first.port,
                            now,
                        )
                        updatedProfiles = nextProfiles
                        updatedActiveId = added.id
                        autoSelectedNewTv = true
                    }

                    if (updatedProfiles != state.savedTvs || updatedActiveId != state.activeTvId) {
                        prefs.saveProfiles(updatedProfiles)
                        prefs.saveLastActiveId(updatedActiveId)
                    }

                    state.copy(
                        discoveredTvs = list,
                        savedTvs = updatedProfiles,
                        activeTvId = updatedActiveId,
                    )
                }
                if (autoSelectedNewTv && isForeground) {
                    restartLiveSync()
                }
            }
        }
        viewModelScope.launch {
            discovery.isScanning.collect { scanning ->
                _uiState.update { it.copy(isScanning = scanning) }
            }
        }
    }

    private fun loadInitialState(): MainUiState {
        val profiles = prefs.loadProfiles()
        val lastId = prefs.loadLastActiveId()
        val initialActive = TvProfileRegistry.resolveInitialActive(profiles, lastId)
        if (initialActive != null && initialActive.id != lastId) {
            prefs.saveLastActiveId(initialActive.id)
        }
        val cached = initialActive?.let { prefs.loadSnapshot(it.id) }
        return MainUiState(
            savedTvs = profiles,
            activeTvId = initialActive?.id,
            connectionState = if (initialActive != null) ConnectionState.RECONNECTING else ConnectionState.OFFLINE,
            status = cached?.status,
            schedules = cached?.schedules ?: emptyList(),
            settings = cached?.settings,
            selectedRampSeconds = prefs.loadRampSeconds(),
        )
    }

    fun onForeground() {
        isForeground = true
        discovery.startDiscovery()
        restartLiveSync()
    }

    fun onBackground() {
        isForeground = false
        syncJob?.cancel()
        syncJob = null
        discovery.stopDiscovery()
    }

    fun rescan() {
        discovery.startDiscovery()
    }

    fun selectProfile(id: String) {
        val now = System.currentTimeMillis()
        val updated = TvProfileRegistry.selectActive(_uiState.value.savedTvs, id, now)
        prefs.saveProfiles(updated)
        prefs.saveLastActiveId(id)
        val cached = prefs.loadSnapshot(id)
        _uiState.update {
            it.copy(
                savedTvs = updated,
                activeTvId = id,
                connectionState = ConnectionState.RECONNECTING,
                status = cached?.status,
                schedules = cached?.schedules ?: emptyList(),
                settings = cached?.settings,
                pinRequiredPrompt = false,
            )
        }
        restartLiveSync()
    }

    fun addOrSelectDiscovered(tv: DiscoveredTv) {
        val now = System.currentTimeMillis()
        val (updated, selected) = TvProfileRegistry.upsertDiscovered(
            _uiState.value.savedTvs,
            tv.serviceName,
            tv.host,
            tv.port,
            now,
        )
        prefs.saveProfiles(updated)
        prefs.saveLastActiveId(selected.id)
        val cached = prefs.loadSnapshot(selected.id)
        _uiState.update {
            it.copy(
                savedTvs = updated,
                activeTvId = selected.id,
                connectionState = ConnectionState.RECONNECTING,
                status = cached?.status,
                schedules = cached?.schedules ?: emptyList(),
                settings = cached?.settings,
                pinRequiredPrompt = false,
            )
        }
        restartLiveSync()
    }

    fun addOrSelectManual(host: String, port: Int, alias: String) {
        val now = System.currentTimeMillis()
        val (updated, selected) = TvProfileRegistry.upsertManual(
            _uiState.value.savedTvs,
            host,
            port,
            alias,
            now,
        )
        prefs.saveProfiles(updated)
        prefs.saveLastActiveId(selected.id)
        val cached = prefs.loadSnapshot(selected.id)
        _uiState.update {
            it.copy(
                savedTvs = updated,
                activeTvId = selected.id,
                connectionState = ConnectionState.RECONNECTING,
                status = cached?.status,
                schedules = cached?.schedules ?: emptyList(),
                settings = cached?.settings,
                pinRequiredPrompt = false,
            )
        }
        restartLiveSync()
    }

    fun removeProfile(id: String) {
        val (remaining, nextActiveId) = TvProfileRegistry.remove(
            _uiState.value.savedTvs,
            id,
            _uiState.value.activeTvId,
        )
        val activeChanged = nextActiveId != _uiState.value.activeTvId
        prefs.saveProfiles(remaining)
        prefs.saveLastActiveId(nextActiveId)
        prefs.deleteSnapshot(id)
        val cached = if (activeChanged && nextActiveId != null) prefs.loadSnapshot(nextActiveId) else null
        _uiState.update { state ->
            state.copy(
                savedTvs = remaining,
                activeTvId = nextActiveId,
                connectionState = when {
                    nextActiveId == null -> ConnectionState.OFFLINE
                    activeChanged -> ConnectionState.RECONNECTING
                    else -> state.connectionState
                },
                status = if (activeChanged) cached?.status else state.status,
                schedules = if (activeChanged) (cached?.schedules ?: emptyList()) else state.schedules,
                settings = if (activeChanged) cached?.settings else state.settings,
                pinRequiredPrompt = if (activeChanged) false else state.pinRequiredPrompt,
            )
        }
        if (activeChanged) {
            restartLiveSync()
        }
    }

    fun submitPin(pin: String) {
        val active = _uiState.value.activeTv ?: return
        val updated = TvProfileRegistry.updateFromTv(_uiState.value.savedTvs, active.id, pin = pin.trim())
        prefs.saveProfiles(updated)
        _uiState.update { it.copy(savedTvs = updated, pinRequiredPrompt = false) }
        restartLiveSync()
    }

    fun dismissPinPrompt() {
        _uiState.update { it.copy(pinRequiredPrompt = false) }
    }

    fun setRampSeconds(seconds: Int) {
        prefs.saveRampSeconds(seconds)
        _uiState.update { it.copy(selectedRampSeconds = seconds) }
    }

    fun setSliderDb(db: Float) {
        _uiState.update { it.copy(sliderDb = db) }
    }

    fun applyStealthAttenuation(targetDb: Float) {
        val target = _uiState.value.activeTv ?: return
        val rampSec = _uiState.value.selectedRampSeconds
        _uiState.update { it.copy(sliderDb = targetDb) }
        touchLastUsed(target.id)
        viewModelScope.launch {
            val req = AttenuateRequest(targetDb = targetDb, rampSeconds = rampSec, mode = ControlMode.MANUAL_OVERRIDE)
            when (val res = executeWithRetry { api.attenuate(target.host, target.port, target.pin, req) }) {
                is ApiResult.Success -> onLiveStatusReceived(target.id, res.data)
                is ApiResult.Unauthorized -> _uiState.update { it.copy(pinRequiredPrompt = true) }
                is ApiResult.Failure -> _uiState.update { it.copy(connectionState = ConnectionState.RECONNECTING) }
            }
        }
    }

    fun returnToSchedule() {
        val target = _uiState.value.activeTv ?: return
        val rampSec = _uiState.value.selectedRampSeconds
        touchLastUsed(target.id)
        viewModelScope.launch {
            val req = AttenuateRequest(targetDb = 0.0f, rampSeconds = rampSec, mode = ControlMode.AUTO_SCHEDULE)
            when (val res = executeWithRetry { api.attenuate(target.host, target.port, target.pin, req) }) {
                is ApiResult.Success -> onLiveStatusReceived(target.id, res.data)
                is ApiResult.Unauthorized -> _uiState.update { it.copy(pinRequiredPrompt = true) }
                is ApiResult.Failure -> _uiState.update { it.copy(connectionState = ConnectionState.RECONNECTING) }
            }
        }
    }

    fun saveSchedules(schedules: List<ScheduleRule>) {
        val target = _uiState.value.activeTv ?: return
        touchLastUsed(target.id)
        viewModelScope.launch {
            when (val res = executeWithRetry { api.saveSchedules(target.host, target.port, target.pin, schedules) }) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(schedules = res.data, connectionState = ConnectionState.CONNECTED) }
                    persistSnapshot(target.id, schedules = res.data)
                }
                is ApiResult.Unauthorized -> _uiState.update { it.copy(pinRequiredPrompt = true) }
                is ApiResult.Failure -> _uiState.update { it.copy(connectionState = ConnectionState.RECONNECTING) }
            }
        }
    }

    fun saveSettings(settings: TvSettings, savedToastMessage: String) {
        val target = _uiState.value.activeTv ?: return
        touchLastUsed(target.id)
        viewModelScope.launch {
            when (val res = executeWithRetry { api.saveSettings(target.host, target.port, target.pin, settings) }) {
                is ApiResult.Success -> {
                    val updatedProfiles = TvProfileRegistry.updateFromTv(
                        _uiState.value.savedTvs,
                        target.id,
                        deviceName = res.data.deviceName,
                        pin = res.data.pin,
                    )
                    prefs.saveProfiles(updatedProfiles)
                    prefs.saveLastActiveId(target.id)
                    _uiState.update {
                        it.copy(
                            savedTvs = updatedProfiles,
                            settings = res.data,
                            snackbarMessage = savedToastMessage,
                            connectionState = ConnectionState.CONNECTED,
                        )
                    }
                    persistSnapshot(target.id, settings = res.data)
                }
                is ApiResult.Unauthorized -> _uiState.update { it.copy(pinRequiredPrompt = true) }
                is ApiResult.Failure -> _uiState.update { it.copy(connectionState = ConnectionState.RECONNECTING) }
            }
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun restartLiveSync() {
        syncJob?.cancel()
        val active = _uiState.value.activeTv
        if (!isForeground || active == null) return

        syncJob = viewModelScope.launch {
            val tvId = active.id
            var consecutiveFailures = 0
            var sseSupported = true

            while (isActive && _uiState.value.activeTvId == tvId) {
                val currentProfile = _uiState.value.activeTv ?: break
                val statusRes = api.getStatus(currentProfile.host, currentProfile.port, currentProfile.pin)
                if (_uiState.value.activeTvId != tvId) break

                when (statusRes) {
                    is ApiResult.Success -> {
                        consecutiveFailures = 0
                        onLiveStatusReceived(tvId, statusRes.data)
                        if (statusRes.data.pinRequired) {
                            delay(2500L)
                            continue
                        }
                        val schedRes = api.getSchedules(currentProfile.host, currentProfile.port, currentProfile.pin)
                        val settRes = api.getSettings(currentProfile.host, currentProfile.port, currentProfile.pin)
                        if (_uiState.value.activeTvId != tvId) break
                        val loadedSchedules = (schedRes as? ApiResult.Success)?.data
                        val loadedSettings = (settRes as? ApiResult.Success)?.data
                        _uiState.update { state ->
                            state.copy(
                                schedules = loadedSchedules ?: state.schedules,
                                settings = loadedSettings ?: state.settings,
                            )
                        }
                        persistSnapshot(tvId, status = statusRes.data, schedules = loadedSchedules, settings = loadedSettings)

                        if (sseSupported) {
                            val stopReason = api.streamEvents(
                                currentProfile.host,
                                currentProfile.port,
                                currentProfile.pin,
                            ) { liveStatus ->
                                if (_uiState.value.activeTvId == tvId) {
                                    consecutiveFailures = 0
                                    onLiveStatusReceived(tvId, liveStatus)
                                }
                            }
                            when (stopReason) {
                                StreamStopReason.UNAUTHORIZED -> {
                                    _uiState.update { it.copy(pinRequiredPrompt = true) }
                                    delay(2500L)
                                }
                                StreamStopReason.NOT_SUPPORTED -> {
                                    sseSupported = false
                                    delay(POLL_INTERVAL_MS)
                                }
                                StreamStopReason.DISCONNECTED -> {
                                    consecutiveFailures++
                                    if (consecutiveFailures >= OFFLINE_THRESHOLD) {
                                        _uiState.update { it.copy(connectionState = ConnectionState.OFFLINE) }
                                    } else {
                                        _uiState.update { it.copy(connectionState = ConnectionState.RECONNECTING) }
                                    }
                                    delay(1200L)
                                }
                            }
                        } else {
                            // Resilient polling loop for TVs without SSE (/api/events)
                            while (isActive && _uiState.value.activeTvId == tvId) {
                                delay(POLL_INTERVAL_MS)
                                val latest = _uiState.value.activeTv ?: break
                                when (val poll = api.getStatus(latest.host, latest.port, latest.pin)) {
                                    is ApiResult.Success -> {
                                        consecutiveFailures = 0
                                        onLiveStatusReceived(tvId, poll.data)
                                    }
                                    is ApiResult.Unauthorized -> {
                                        _uiState.update { it.copy(pinRequiredPrompt = true) }
                                        break
                                    }
                                    is ApiResult.Failure -> {
                                        consecutiveFailures++
                                        val nextState = if (consecutiveFailures >= OFFLINE_THRESHOLD) {
                                            ConnectionState.OFFLINE
                                        } else {
                                            ConnectionState.RECONNECTING
                                        }
                                        _uiState.update { it.copy(connectionState = nextState) }
                                    }
                                }
                            }
                        }
                    }
                    is ApiResult.Unauthorized -> {
                        _uiState.update { it.copy(pinRequiredPrompt = true) }
                        delay(2500L)
                    }
                    is ApiResult.Failure -> {
                        consecutiveFailures++
                        val nextState = if (consecutiveFailures >= OFFLINE_THRESHOLD) {
                            ConnectionState.OFFLINE
                        } else {
                            ConnectionState.RECONNECTING
                        }
                        _uiState.update { it.copy(connectionState = nextState) }
                        delay(if (nextState == ConnectionState.OFFLINE) 3000L else 1200L)
                    }
                }
            }
        }
    }

    private suspend fun <T> executeWithRetry(call: suspend () -> ApiResult<T>): ApiResult<T> {
        val first = call()
        if (first !is ApiResult.Failure) return first
        delay(250L)
        return call()
    }

    private fun onLiveStatusReceived(tvId: String, status: TvStatus) {
        if (_uiState.value.activeTvId != tvId) return
        syncProfileNameIfNeeded(tvId, status.deviceName)
        _uiState.update {
            it.copy(
                status = status,
                connectionState = ConnectionState.CONNECTED,
                pinRequiredPrompt = if (status.pinRequired) true else it.pinRequiredPrompt,
            )
        }
        persistSnapshot(tvId, status = status)
    }

    private fun persistSnapshot(
        tvId: String,
        status: TvStatus? = null,
        schedules: List<ScheduleRule>? = null,
        settings: TvSettings? = null,
    ) {
        val existing = prefs.loadSnapshot(tvId) ?: CachedTvSnapshot()
        prefs.saveSnapshot(
            tvId,
            existing.copy(
                status = status ?: existing.status,
                schedules = schedules ?: existing.schedules,
                settings = settings ?: existing.settings,
                updatedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    private fun touchLastUsed(tvId: String) {
        val now = System.currentTimeMillis()
        val updated = TvProfileRegistry.selectActive(_uiState.value.savedTvs, tvId, now)
        prefs.saveProfiles(updated)
        prefs.saveLastActiveId(tvId)
        _uiState.update { it.copy(savedTvs = updated, activeTvId = tvId) }
    }

    private fun syncProfileNameIfNeeded(tvId: String, remoteName: String) {
        val cleanRemote = remoteName.trim()
        if (cleanRemote.isBlank()) return
        val current = _uiState.value.savedTvs.firstOrNull { it.id == tvId } ?: return
        if (current.name == current.host && cleanRemote != current.name) {
            val updated = TvProfileRegistry.updateFromTv(_uiState.value.savedTvs, tvId, deviceName = cleanRemote)
            prefs.saveProfiles(updated)
            _uiState.update { it.copy(savedTvs = updated) }
        }
    }

    override fun onCleared() {
        onBackground()
        super.onCleared()
    }

    companion object {
        private const val POLL_INTERVAL_MS = 2000L
        private const val OFFLINE_THRESHOLD = 3
    }
}
