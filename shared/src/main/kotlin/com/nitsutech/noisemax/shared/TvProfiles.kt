package com.nitsutech.noisemax.shared

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class SavedTvProfile(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = Constants.DEFAULT_PORT,
    val pin: String = "",
    val mdnsServiceName: String? = null,
    val lastUsedAtMs: Long = 0L,
)

/**
 * Pure registry operations for managing multiple Chromecast profiles and remembering the most recently used one.
 */
object TvProfileRegistry {
    fun upsertManual(
        profiles: List<SavedTvProfile>,
        host: String,
        port: Int,
        name: String,
        nowMs: Long,
    ): Pair<List<SavedTvProfile>, SavedTvProfile> {
        val cleanHost = host.trim()
        val cleanName = name.trim().ifBlank { cleanHost }
        val existing = profiles.firstOrNull { it.host == cleanHost && it.port == port }
        val target = if (existing != null) {
            existing.copy(
                name = if (name.isNotBlank()) cleanName else existing.name,
                lastUsedAtMs = nowMs,
            )
        } else {
            SavedTvProfile(
                id = UUID.randomUUID().toString(),
                name = cleanName,
                host = cleanHost,
                port = port,
                lastUsedAtMs = nowMs,
            )
        }
        val updated = (profiles.filterNot { it.id == target.id } + target)
            .sortedByDescending { it.lastUsedAtMs }
        return updated to target
    }

    fun upsertDiscovered(
        profiles: List<SavedTvProfile>,
        serviceName: String,
        host: String,
        port: Int,
        nowMs: Long,
    ): Pair<List<SavedTvProfile>, SavedTvProfile> {
        val cleanHost = host.trim()
        val existing = profiles.firstOrNull { !it.mdnsServiceName.isNullOrBlank() && it.mdnsServiceName == serviceName }
            ?: profiles.firstOrNull { it.host == cleanHost && it.port == port }

        val target = if (existing != null) {
            existing.copy(
                host = cleanHost,
                port = port,
                mdnsServiceName = serviceName,
                lastUsedAtMs = nowMs,
            )
        } else {
            val friendlyName = serviceName.removePrefix("NoiseMax-").ifBlank { serviceName }
            SavedTvProfile(
                id = UUID.randomUUID().toString(),
                name = friendlyName,
                host = cleanHost,
                port = port,
                mdnsServiceName = serviceName,
                lastUsedAtMs = nowMs,
            )
        }
        val updated = (profiles.filterNot { it.id == target.id } + target)
            .sortedByDescending { it.lastUsedAtMs }
        return updated to target
    }

    fun syncDiscoveredIp(
        profiles: List<SavedTvProfile>,
        serviceName: String,
        host: String,
        port: Int,
    ): List<SavedTvProfile> {
        val idx = profiles.indexOfFirst {
            !it.mdnsServiceName.isNullOrBlank() && it.mdnsServiceName == serviceName
        }
        if (idx == -1) return profiles
        val current = profiles[idx]
        if (current.host == host && current.port == port) return profiles
        return profiles.toMutableList().apply {
            this[idx] = current.copy(host = host, port = port)
        }
    }

    fun selectActive(
        profiles: List<SavedTvProfile>,
        id: String,
        nowMs: Long,
    ): List<SavedTvProfile> {
        return profiles.map { if (it.id == id) it.copy(lastUsedAtMs = nowMs) else it }
            .sortedByDescending { it.lastUsedAtMs }
    }

    fun updateFromTv(
        profiles: List<SavedTvProfile>,
        id: String,
        deviceName: String? = null,
        pin: String? = null,
    ): List<SavedTvProfile> {
        return profiles.map { profile ->
            if (profile.id != id) {
                profile
            } else {
                profile.copy(
                    name = deviceName?.trim()?.takeIf { it.isNotBlank() } ?: profile.name,
                    pin = pin ?: profile.pin,
                )
            }
        }
    }

    fun remove(
        profiles: List<SavedTvProfile>,
        id: String,
        currentActiveId: String?,
    ): Pair<List<SavedTvProfile>, String?> {
        val remaining = profiles.filterNot { it.id == id }.sortedByDescending { it.lastUsedAtMs }
        val nextActiveId = if (currentActiveId == id) {
            remaining.firstOrNull()?.id
        } else {
            currentActiveId?.takeIf { active -> remaining.any { it.id == active } } ?: remaining.firstOrNull()?.id
        }
        return remaining to nextActiveId
    }

    fun resolveInitialActive(
        profiles: List<SavedTvProfile>,
        lastActiveId: String?,
    ): SavedTvProfile? {
        if (profiles.isEmpty()) return null
        if (!lastActiveId.isNullOrBlank()) {
            profiles.firstOrNull { it.id == lastActiveId }?.let { return it }
        }
        return profiles.maxByOrNull { it.lastUsedAtMs }
    }
}
