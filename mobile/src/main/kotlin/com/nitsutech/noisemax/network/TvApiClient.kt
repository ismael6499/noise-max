package com.nitsutech.noisemax.network

import com.nitsutech.noisemax.shared.AttenuateRequest
import com.nitsutech.noisemax.shared.Constants
import com.nitsutech.noisemax.shared.NoiseMaxJson
import com.nitsutech.noisemax.shared.ScheduleRule
import com.nitsutech.noisemax.shared.SchedulesPayload
import com.nitsutech.noisemax.shared.TvSettings
import com.nitsutech.noisemax.shared.TvStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data object Unauthorized : ApiResult<Nothing>()
    data class Failure(val message: String) : ApiResult<Nothing>()
}

enum class StreamStopReason {
    UNAUTHORIZED,
    NOT_SUPPORTED,
    DISCONNECTED,
}

class TvApiClient {
    suspend fun getStatus(host: String, port: Int, pin: String): ApiResult<TvStatus> {
        return request("GET", host, port, "/api/status", pin, null) { body ->
            NoiseMaxJson.decodeFromString<TvStatus>(body)
        }
    }

    suspend fun attenuate(
        host: String,
        port: Int,
        pin: String,
        req: AttenuateRequest,
    ): ApiResult<TvStatus> {
        val json = NoiseMaxJson.encodeToString(req)
        return request("POST", host, port, "/api/attenuate", pin, json) { body ->
            NoiseMaxJson.decodeFromString<TvStatus>(body)
        }
    }

    suspend fun getSchedules(host: String, port: Int, pin: String): ApiResult<List<ScheduleRule>> {
        return request("GET", host, port, "/api/schedules", pin, null) { body ->
            NoiseMaxJson.decodeFromString<SchedulesPayload>(body).schedules
        }
    }

    suspend fun saveSchedules(
        host: String,
        port: Int,
        pin: String,
        schedules: List<ScheduleRule>,
    ): ApiResult<List<ScheduleRule>> {
        val json = NoiseMaxJson.encodeToString(SchedulesPayload(schedules))
        return request("PUT", host, port, "/api/schedules", pin, json) { body ->
            NoiseMaxJson.decodeFromString<SchedulesPayload>(body).schedules
        }
    }

    suspend fun getSettings(host: String, port: Int, pin: String): ApiResult<TvSettings> {
        return request("GET", host, port, "/api/settings", pin, null) { body ->
            NoiseMaxJson.decodeFromString<TvSettings>(body)
        }
    }

    suspend fun saveSettings(
        host: String,
        port: Int,
        pin: String,
        settings: TvSettings,
    ): ApiResult<TvSettings> {
        val json = NoiseMaxJson.encodeToString(settings)
        return request("PUT", host, port, "/api/settings", pin, json) { body ->
            NoiseMaxJson.decodeFromString<TvSettings>(body)
        }
    }

    /**
     * Opens a persistent SSE stream for instant live TvStatus updates + 5s heartbeats.
     */
    suspend fun streamEvents(
        host: String,
        port: Int,
        pin: String,
        onStatus: (TvStatus) -> Unit,
    ): StreamStopReason = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL("http://$host:$port/api/events")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4000
                readTimeout = 10000
                setRequestProperty("Accept", "text/event-stream")
                if (pin.isNotBlank()) {
                    setRequestProperty(Constants.HEADER_PIN, pin)
                }
            }
            val code = conn.responseCode
            if (code == 401) return@withContext StreamStopReason.UNAUTHORIZED
            if (code == 404) return@withContext StreamStopReason.NOT_SUPPORTED
            if (code !in 200..299) return@withContext StreamStopReason.DISCONNECTED

            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                while (currentCoroutineContext().isActive) {
                    val line = reader.readLine() ?: break
                    if (line.startsWith("data:")) {
                        val payload = line.removePrefix("data:").trim()
                        if (payload.isNotEmpty()) {
                            try {
                                onStatus(NoiseMaxJson.decodeFromString<TvStatus>(payload))
                            } catch (_: Throwable) {
                            }
                        }
                    }
                }
            }
            StreamStopReason.DISCONNECTED
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            StreamStopReason.DISCONNECTED
        } finally {
            conn?.disconnect()
        }
    }

    private suspend fun <T> request(
        method: String,
        host: String,
        port: Int,
        path: String,
        pin: String,
        bodyJson: String?,
        parser: (String) -> T,
    ): ApiResult<T> = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL("http://$host:$port$path")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 4000
                readTimeout = 4500
                setRequestProperty("Accept", "application/json")
                if (pin.isNotBlank()) {
                    setRequestProperty(Constants.HEADER_PIN, pin)
                }
                if (bodyJson != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    outputStream.use { os ->
                        os.write(bodyJson.toByteArray(Charsets.UTF_8))
                    }
                }
            }

            val code = conn.responseCode
            if (code == 401) {
                return@withContext ApiResult.Unauthorized
            }
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText()
            } ?: ""

            if (code !in 200..299) {
                return@withContext ApiResult.Failure("HTTP $code: $text")
            }
            ApiResult.Success(parser(text))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            ApiResult.Failure(t.message ?: t.javaClass.simpleName)
        } finally {
            conn?.disconnect()
        }
    }
}
