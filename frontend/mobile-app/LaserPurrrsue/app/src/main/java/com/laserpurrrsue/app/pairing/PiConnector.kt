package com.laserpurrrsue.app.pairing

class PiConnector(
    private val api: PairingApi = PairingApi()
) {
    fun buildCandidateBaseUrls(pi: PairedPi): List<String> {
        val urls = linkedSetOf<String>()

        pi.localIp?.takeIf { it.isNotBlank() }?.let {
            urls.add("http://$it:${pi.port}")
        }

        pi.localHostname?.takeIf { it.isNotBlank() }?.let {
            urls.add("http://$it:${pi.port}")
        }

        pi.tailscaleHostname?.takeIf { it.isNotBlank() }?.let {
            urls.add("http://$it:${pi.port}")
        }

        pi.tailscaleIp?.takeIf { it.isNotBlank() }?.let {
            urls.add("http://$it:${pi.port}")
        }

        return urls.toList()
    }

    fun findWorkingBaseUrl(pi: PairedPi): String? {
        val candidates = buildCandidateBaseUrls(pi)

        for (baseUrl in candidates) {
            try {
                val trusted = api.checkTrusted(baseUrl, pi)
                if (trusted.ok && trusted.trusted == true) {
                    return baseUrl
                }
            } catch (_: Exception) {
            }
        }

        return null
    }
}
