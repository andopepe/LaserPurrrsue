package com.laserpurrrsue.app.pairing

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class PiConnectorTest {

    private lateinit var connector: PiConnector

    private fun makePi(
        localIp: String? = null,
        localHostname: String? = null,
        tailscaleHostname: String? = null,
        tailscaleIp: String? = null,
        port: Int = 8081
    ) = PairedPi(
        piId = "pi-test",
        localIp = localIp,
        localHostname = localHostname,
        tailscaleHostname = tailscaleHostname,
        tailscaleIp = tailscaleIp,
        port = port,
        androidDeviceId = "device-123",
        deviceToken = "token-abc"
    )

    @Before
    fun setUp() {
        // Use a real PiConnector with a fake PairingApi that always returns untrusted
        // so we can test URL building without hitting the network
        connector = PiConnector(api = object : PairingApi() {
            override fun checkTrusted(baseUrl: String, pi: PairedPi): TrustedResponse {
                return TrustedResponse(ok = false, trusted = false)
            }
        })
    }

    // ── buildCandidateBaseUrls ────────────────────────────────────────────────

    @Test
    fun `returns empty list when all fields are null`() {
        val pi = makePi()
        val urls = connector.buildCandidateBaseUrls(pi)
        assertTrue(urls.isEmpty())
    }

    @Test
    fun `includes localIp url when localIp is set`() {
        val pi = makePi(localIp = "192.168.1.10")
        val urls = connector.buildCandidateBaseUrls(pi)
        assertTrue(urls.contains("http://192.168.1.10:8081"))
    }

    @Test
    fun `includes localHostname url when localHostname is set`() {
        val pi = makePi(localHostname = "mypi.local")
        val urls = connector.buildCandidateBaseUrls(pi)
        assertTrue(urls.contains("http://mypi.local:8081"))
    }

    @Test
    fun `includes tailscaleHostname url when set`() {
        val pi = makePi(tailscaleHostname = "mypi.tail12345.ts.net")
        val urls = connector.buildCandidateBaseUrls(pi)
        assertTrue(urls.contains("http://mypi.tail12345.ts.net:8081"))
    }

    @Test
    fun `includes tailscaleIp url when set`() {
        val pi = makePi(tailscaleIp = "100.64.0.1")
        val urls = connector.buildCandidateBaseUrls(pi)
        assertTrue(urls.contains("http://100.64.0.1:8081"))
    }

    @Test
    fun `includes all four urls when all fields are set`() {
        val pi = makePi(
            localIp = "192.168.1.10",
            localHostname = "mypi.local",
            tailscaleHostname = "mypi.tail.ts.net",
            tailscaleIp = "100.64.0.1"
        )
        val urls = connector.buildCandidateBaseUrls(pi)
        assertEquals(4, urls.size)
    }

    @Test
    fun `blank strings are excluded from candidate urls`() {
        val pi = makePi(localIp = "  ", localHostname = "")
        val urls = connector.buildCandidateBaseUrls(pi)
        assertTrue(urls.isEmpty())
    }

    @Test
    fun `uses correct port in all urls`() {
        val pi = makePi(localIp = "192.168.1.10", port = 9090)
        val urls = connector.buildCandidateBaseUrls(pi)
        assertTrue(urls.all { it.endsWith(":9090") })
    }

    @Test
    fun `no duplicate urls are returned`() {
        // Even if two fields resolve to same address, it should deduplicate
        val pi = makePi(localIp = "192.168.1.10", localHostname = "192.168.1.10")
        val urls = connector.buildCandidateBaseUrls(pi)
        assertEquals(urls.size, urls.toSet().size)
    }

    // ── findWorkingBaseUrl ────────────────────────────────────────────────────

    @Test
    fun `findWorkingBaseUrl returns null when no candidates`() {
        val pi = makePi()
        assertNull(connector.findWorkingBaseUrl(pi))
    }

    @Test
    fun `findWorkingBaseUrl returns null when all candidates are untrusted`() {
        // The fake PairingApi always returns untrusted
        val pi = makePi(localIp = "192.168.1.10", tailscaleIp = "100.64.0.1")
        assertNull(connector.findWorkingBaseUrl(pi))
    }

    @Test
    fun `findWorkingBaseUrl returns first working url`() {
        val workingUrl = "http://192.168.1.10:8081"
        val pi = makePi(localIp = "192.168.1.10", tailscaleIp = "100.64.0.1")

        val connectorWithOneWorking = PiConnector(api = object : PairingApi() {
            override fun checkTrusted(baseUrl: String, pi: PairedPi): TrustedResponse {
                return if (baseUrl == workingUrl) {
                    TrustedResponse(ok = true, trusted = true, pi_id = "pi-test")
                } else {
                    TrustedResponse(ok = false, trusted = false)
                }
            }
        })

        assertEquals(workingUrl, connectorWithOneWorking.findWorkingBaseUrl(pi))
    }

    @Test
    fun `findWorkingBaseUrl skips throwing candidates and returns next working one`() {
        val pi = makePi(localIp = "192.168.1.10", tailscaleIp = "100.64.0.1")

        val connectorWithFirstThrowing = PiConnector(api = object : PairingApi() {
            override fun checkTrusted(baseUrl: String, pi: PairedPi): TrustedResponse {
                if (baseUrl.contains("192.168.1.10")) throw Exception("Connection refused")
                return TrustedResponse(ok = true, trusted = true, pi_id = "pi-test")
            }
        })

        assertEquals(
            "http://100.64.0.1:8081",
            connectorWithFirstThrowing.findWorkingBaseUrl(pi)
        )
    }
}
