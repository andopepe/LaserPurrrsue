package com.laserpurrrsue.app


import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.Json
import okhttp3.*
import okio.ByteString
import java.util.concurrent.TimeUnit

class DeviceLink {
    var battery by mutableStateOf(0.82)
    var charging by mutableStateOf(false)
    var catDetected by mutableStateOf(true)
    var eyeRisk by mutableStateOf(false)
    var yawRange by mutableStateOf(-120.0..120.0)
    var pitchRange by mutableStateOf(-30.0..45.0)
    var rollRange by mutableStateOf(-15.0..15.0)

    private val json = Json { ignoreUnknownKeys = true }
    private var ws: WebSocket? = null
    private val client = OkHttpClient.Builder().readTimeout(0, TimeUnit.MILLISECONDS).build()

    fun connect(url: String = "ws://10.0.2.2:8080/ws") {
        val req = Request.Builder().url(url).build()
        ws = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send("""{"type":"get.limits"}""")
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    when {
                        "\"type\":\"telemetry\"" in text ->
                            json.decodeFromString(TelemetryMsg.serializer(), text).also { t ->
                                battery = t.battery; charging = t.charging
                                catDetected = t.catDetected; eyeRisk = t.eyeRisk
                            }
                        "\"type\":\"limits\"" in text ->
                            json.decodeFromString(LimitsMsg.serializer(), text).also { l ->
                                yawRange = l.yaw[0]..l.yaw[1]
                                pitchRange = l.pitch[0]..l.pitch[1]
                                rollRange = l.roll[0]..l.roll[1]
                            }
                    }
                } catch (_: Exception) {}
            }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {}
        })
    }

    fun sendControl(yaw: Double, pitch: Double, roll: Double, laser: Boolean, speed: Double) {
        ws?.send("""{"type":"control","yaw":$yaw,"pitch":$pitch,"roll":$roll,"laser":$laser,"speed":$speed}""")
    }
    fun setAuto(on: Boolean) { ws?.send("""{"type":"mode","auto":$on}""") }
}
