package com.laserpurrrsue.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.Json
import okhttp3.*
import okio.ByteString
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class DeviceLink {

    // --- Telemetry (UI observes these) ---
    var battery by mutableStateOf(1.0)          // 0..1
    var charging by mutableStateOf(false)
    var catDetected by mutableStateOf(false)
    var eyeRisk by mutableStateOf(false)

    // Servo/aim limits from backend
    var yawRange by mutableStateOf(-120.0..120.0)
    var pitchRange by mutableStateOf(-30.0..45.0)
    var rollRange by mutableStateOf(-15.0..15.0)

    // Connection status for UI
    var connected by mutableStateOf(false)
    var statusText by mutableStateOf("Disconnected")

    // Session/UI state
    var laserOn by mutableStateOf(false)
    var recording by mutableStateOf(false)
    var muted by mutableStateOf(false)
    var inCall by mutableStateOf(false)
    var lastSentYaw by mutableStateOf(0.0)
    var lastSentPitch by mutableStateOf(0.0)
    var lastSentRoll by mutableStateOf(0.0)

    private val json = Json { ignoreUnknownKeys = true }
    private var ws: WebSocket? = null

    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    fun connect(wsUrl: String) {
        if (wsUrl.isBlank()) {
            statusText = "WS URL not set"
            connected = false
            return
        }

        // close existing socket if any
        disconnect()

        statusText = "Connecting..."
        connected = false

        val req = Request.Builder().url(wsUrl.trim()).build()
        ws = client.newWebSocket(req, object : WebSocketListener() {

            override fun onOpen(webSocket: WebSocket, response: Response) {
                connected = true
                statusText = "Connected"
                // ask backend for limits as soon as we connect
                webSocket.send("""{"type":"get.limits"}""")
                // also request telemetry snapshot (optional, backend may ignore)
                webSocket.send("""{"type":"get.telemetry"}""")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    when {
                        "\"type\":\"telemetry\"" in text ->
                            json.decodeFromString(TelemetryMsg.serializer(), text).also { t ->
                                battery = t.battery
                                charging = t.charging
                                catDetected = t.catDetected
                                eyeRisk = t.eyeRisk
                            }

                        "\"type\":\"limits\"" in text ->
                            json.decodeFromString(LimitsMsg.serializer(), text).also { l ->
                                if (l.yaw.size >= 2) yawRange = l.yaw[0]..l.yaw[1]
                                if (l.pitch.size >= 2) pitchRange = l.pitch[0]..l.pitch[1]
                                if (l.roll.size >= 2) rollRange = l.roll[0]..l.roll[1]
                            }

                        "\"type\":\"error\"" in text -> {
                            statusText = "Error from device"
                        }
                    }
                } catch (_: Exception) {
                    // ignore malformed packets
                }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                // not used
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                connected = false
                statusText = "Closing..."
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                connected = false
                statusText = "Disconnected"
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                connected = false
                statusText = "Disconnected"
            }
        })
    }

    fun disconnect() {
        ws?.close(1000, "client disconnect")
        ws = null
        connected = false
        statusText = "Disconnected"
    }

    // ----- Commands (match backend JSON as closely as possible) -----
    fun setLaser(on: Boolean) {
        laserOn = on
        ws?.send("""{"type":"laser","on":$on}""")
    }

    fun startRecording() {
        recording = true
        ws?.send("""{"type":"record.start"}""")
    }

    fun stopRecording() {
        recording = false
        ws?.send("""{"type":"record.stop"}""")
    }

    fun toggleRecording() {
        if (recording) stopRecording() else startRecording()
    }

    fun snapshot() {
        ws?.send("""{"type":"snapshot"}""")
    }

    fun toggleMute() {
        muted = !muted
        ws?.send("""{"type":"audio.mute","muted":$muted}""")
    }

    fun toggleCall() {
        inCall = !inCall
        val t = if (inCall) "audio.call.start" else "audio.call.end"
        ws?.send("""{"type":"$t"}""")
    }

    fun startSession(mode: String = "manual") {
        ws?.send("""{"type":"session.start","mode":"$mode"}""")
    }

    fun endSession() {
        ws?.send("""{"type":"session.end"}""")
    }

    /**
     * Joystick gives x,y in [-1..1].
     * Map to yaw/pitch inside limits and send a "control" packet.
     */
    fun sendJoystick(x: Float, y: Float, speed: Float) {
        val yaw = lerp(yawRange.start, yawRange.endInclusive, (x + 1f) / 2f)
        val pitch = lerp(pitchRange.start, pitchRange.endInclusive, (y + 1f) / 2f)

        lastSentYaw = yaw
        lastSentPitch = pitch

        val sp = speed.coerceIn(0f, 1f)
        ws?.send(
            """{"type":"control","yaw":${fmt(yaw)},"pitch":${fmt(pitch)},"roll":${fmt(lastSentRoll)},"speed":${fmt(sp.toDouble())},"laser":$laserOn}"""
        )
    }

    private fun lerp(a: Double, b: Double, t: Float): Double = a + (b - a) * t.coerceIn(0f, 1f)

    private fun fmt(v: Double): String {
        // keep messages compact
        return ((v * 100.0).roundToInt() / 100.0).toString()
    }
}