package com.nitsutech.noisemax.tv.network

import com.nitsutech.noisemax.shared.AttenuateRequest
import com.nitsutech.noisemax.shared.Constants
import com.nitsutech.noisemax.shared.ErrorResponse
import com.nitsutech.noisemax.shared.NoiseMaxJson
import com.nitsutech.noisemax.shared.ScheduleRule
import com.nitsutech.noisemax.shared.SchedulesPayload
import com.nitsutech.noisemax.shared.TvSettings
import com.nitsutech.noisemax.shared.TvStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

/**
 * Minimal HTTP/1.1 JSON + SSE server for LAN control from the companion mobile app.
 */
class LanApiServer(
    private val scope: CoroutineScope,
    private val statusFlow: StateFlow<TvStatus>,
    private val getPin: () -> String,
    private val onAttenuate: (AttenuateRequest) -> TvStatus,
    private val getSchedules: () -> List<ScheduleRule>,
    private val onSaveSchedules: (List<ScheduleRule>) -> List<ScheduleRule>,
    private val getSettings: () -> TvSettings,
    private val onSaveSettings: (TvSettings) -> TvSettings,
) {
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    var boundPort: Int = Constants.DEFAULT_PORT
        private set

    fun start(): Int {
        val socket = try {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(Constants.DEFAULT_PORT))
            }
        } catch (_: Throwable) {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(0))
            }
        }
        serverSocket = socket
        boundPort = socket.localPort

        acceptJob = scope.launch(Dispatchers.IO) {
            while (isActive && !socket.isClosed) {
                try {
                    val client = socket.accept()
                    launch(Dispatchers.IO) { handleClient(client) }
                } catch (_: Throwable) {
                    if (socket.isClosed) break
                }
            }
        }
        return boundPort
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        try {
            serverSocket?.close()
        } catch (_: Throwable) {
        }
        serverSocket = null
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { client ->
            client.soTimeout = 5000
            client.tcpNoDelay = true
            val input = BufferedInputStream(client.getInputStream())
            val request = readHttpRequest(input) ?: return

            val expectedPin = getPin()
            val providedPin = request.headers[Constants.HEADER_PIN.lowercase()] ?: ""
            val pinValid = expectedPin.isBlank() || providedPin == expectedPin

            if (request.method == "GET" && request.path == "/api/events") {
                if (!pinValid) {
                    val unauthorized = jsonResponse(
                        401,
                        NoiseMaxJson.encodeToString(ErrorResponse(error = "PIN required", code = 401)),
                    )
                    client.getOutputStream().apply {
                        write(unauthorized)
                        flush()
                    }
                    return
                }
                streamSseEvents(client)
                return
            }

            val response = try {
                when {
                    request.method == "POST" && request.path == "/api/ping" -> {
                        jsonResponse(200, """{"ok":true}""")
                    }
                    request.method == "GET" && request.path == "/api/status" -> {
                        val status = statusFlow.value.copy(pinRequired = !pinValid)
                        jsonResponse(200, NoiseMaxJson.encodeToString(status))
                    }
                    !pinValid -> {
                        jsonResponse(
                            401,
                            NoiseMaxJson.encodeToString(ErrorResponse(error = "PIN required", code = 401)),
                        )
                    }
                    request.method == "POST" && request.path == "/api/attenuate" -> {
                        val req = NoiseMaxJson.decodeFromString<AttenuateRequest>(request.body)
                        val updated = onAttenuate(req)
                        jsonResponse(200, NoiseMaxJson.encodeToString(updated))
                    }
                    request.method == "GET" && request.path == "/api/schedules" -> {
                        val payload = SchedulesPayload(getSchedules())
                        jsonResponse(200, NoiseMaxJson.encodeToString(payload))
                    }
                    request.method == "PUT" && request.path == "/api/schedules" -> {
                        val payload = NoiseMaxJson.decodeFromString<SchedulesPayload>(request.body)
                        val saved = onSaveSchedules(payload.schedules)
                        jsonResponse(200, NoiseMaxJson.encodeToString(SchedulesPayload(saved)))
                    }
                    request.method == "GET" && request.path == "/api/settings" -> {
                        jsonResponse(200, NoiseMaxJson.encodeToString(getSettings()))
                    }
                    request.method == "PUT" && request.path == "/api/settings" -> {
                        val incoming = NoiseMaxJson.decodeFromString<TvSettings>(request.body)
                        val saved = onSaveSettings(incoming)
                        jsonResponse(200, NoiseMaxJson.encodeToString(saved))
                    }
                    else -> {
                        jsonResponse(
                            404,
                            NoiseMaxJson.encodeToString(ErrorResponse(error = "Not found", code = 404)),
                        )
                    }
                }
            } catch (t: Throwable) {
                jsonResponse(
                    400,
                    NoiseMaxJson.encodeToString(
                        ErrorResponse(error = t.message ?: "Bad request", code = 400),
                    ),
                )
            }

            val output = client.getOutputStream()
            output.write(response)
            output.flush()
        }
    }

    private suspend fun streamSseEvents(client: Socket) {
        client.soTimeout = 0
        val output = client.getOutputStream()
        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/event-stream; charset=utf-8\r\n")
            append("Cache-Control: no-cache\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
        output.write(header.toByteArray(Charsets.US_ASCII))
        output.flush()

        val channel = Channel<String>(Channel.CONFLATED)
        val collectorJob = scope.launch {
            statusFlow.collect { status ->
                val payload = "data: ${NoiseMaxJson.encodeToString(status)}\n\n"
                channel.trySend(payload)
            }
        }
        try {
            while (scope.isActive && !client.isClosed) {
                val eventText = withTimeoutOrNull(SSE_HEARTBEAT_MS) {
                    channel.receive()
                } ?: ": ping\n\n"
                output.write(eventText.toByteArray(Charsets.UTF_8))
                output.flush()
            }
        } catch (_: Throwable) {
            // Client closed connection
        } finally {
            collectorJob.cancel()
            channel.close()
        }
    }

    private data class HttpRequest(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
        val body: String,
    )

    private fun readHttpRequest(input: BufferedInputStream): HttpRequest? {
        val headerBytes = ByteArrayOutputStream()
        var matched = 0
        while (true) {
            val b = input.read()
            if (b == -1) return null
            headerBytes.write(b)
            matched = when {
                matched == 0 && b == '\r'.code -> 1
                matched == 1 && b == '\n'.code -> 2
                matched == 2 && b == '\r'.code -> 3
                matched == 3 && b == '\n'.code -> 4
                b == '\r'.code -> 1
                else -> 0
            }
            if (matched == 4 || headerBytes.size() > 16384) break
        }

        val headerText = headerBytes.toString(Charsets.UTF_8.name())
        val lines = headerText.split("\r\n").filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null

        val requestParts = lines[0].split(" ")
        if (requestParts.size < 2) return null
        val method = requestParts[0].uppercase()
        val path = requestParts[1].substringBefore("?")

        val headers = mutableMapOf<String, String>()
        for (i in 1 until lines.size) {
            val idx = lines[i].indexOf(':')
            if (idx > 0) {
                val key = lines[i].substring(0, idx).trim().lowercase()
                val value = lines[i].substring(idx + 1).trim()
                headers[key] = value
            }
        }

        val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 1_048_576) ?: 0
        val body = if (contentLength > 0) {
            val buf = ByteArray(contentLength)
            var offset = 0
            while (offset < contentLength) {
                val read = input.read(buf, offset, contentLength - offset)
                if (read == -1) break
                offset += read
            }
            String(buf, 0, offset, Charsets.UTF_8)
        } else {
            ""
        }

        return HttpRequest(method, path, headers, body)
    }

    private fun jsonResponse(statusCode: Int, jsonBody: String): ByteArray {
        val statusText = when (statusCode) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            404 -> "Not Found"
            else -> "Error"
        }
        val bodyBytes = jsonBody.toByteArray(Charsets.UTF_8)
        val header = buildString {
            append("HTTP/1.1 $statusCode $statusText\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
        return header.toByteArray(Charsets.US_ASCII) + bodyBytes
    }

    companion object {
        private const val SSE_HEARTBEAT_MS = 5000L
    }
}
