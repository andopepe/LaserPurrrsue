package com.laserpurrrsue.app.device

import android.net.Uri
import com.laserpurrrsue.app.pairing.PairedPi
import com.laserpurrrsue.app.pairing.PiConnector

data class DeviceEndpoints(
    val controlBaseUrl: String,
    val wsUrl: String,
    val rtspUrl: String
)

class PiEndpointResolver(
    private val connector: PiConnector = PiConnector()
) {
    fun resolve(pairedPi: PairedPi): DeviceEndpoints? {
        val baseUrl = connector.findWorkingBaseUrl(pairedPi) ?: return null
        val uri = Uri.parse(baseUrl)

        val host = uri.host ?: return null
        val scheme = uri.scheme ?: "http"
        val wsScheme = if (scheme == "https") "wss" else "ws"

        return DeviceEndpoints(
            controlBaseUrl = baseUrl,
            wsUrl = "$wsScheme://$host:8080/ws",
            rtspUrl = "rtsp://$host:8554/cam"
        )
    }
}
