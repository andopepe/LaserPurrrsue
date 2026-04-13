package com.laserpurrrsue.app.device

import android.net.Uri
import com.laserpurrrsue.app.pairing.PairedPi
import com.laserpurrrsue.app.pairing.PiConnector

data class DeviceEndpoints(
    val controlBaseUrl: String,
    val rtspUrl: String
)

class PiEndpointResolver(
    private val connector: PiConnector = PiConnector()
) {
    fun resolve(pairedPi: PairedPi): DeviceEndpoints? {
        val pairBaseUrl = connector.findWorkingBaseUrl(pairedPi) ?: return null
        val uri = Uri.parse(pairBaseUrl)
        val host = uri.host ?: return null
        val scheme = uri.scheme ?: "http"

        return DeviceEndpoints(
            controlBaseUrl = "$scheme://$host:8082",
            rtspUrl = "rtsp://$host:8554/cam"
        )
    }
}
