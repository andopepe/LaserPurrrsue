package com.laserpurrrsue.app.device

import com.laserpurrrsue.app.pairing.PairedPi
import com.laserpurrrsue.app.pairing.PiConnector
import org.junit.Assert.*
import org.junit.Test

class PiEndpointResolverTest {

    private fun makePi(
        localIp: String? = "192.168.1.10",
        port: Int = 8081
    ) = PairedPi(
        piId = "pi-test",
        localIp = localIp,
        localHostname = null,
        tailscaleHostname = null,
        tailscaleIp = null,
        port = port,
        androidDeviceId = "device-123",
        deviceToken = "token-abc"
    )

    private fun resolverWith(workingUrl: String?) = PiEndpointResolver(
        connector = object : PiConnector() {
            override fun findWorkingBaseUrl(pi: PairedPi): String? = workingUrl
        }
    )

    // ── resolve ───────────────────────────────────────────────────────────────

    @Test
    fun `resolve returns null when no working url found`() {
        val resolver = resolverWith(null)
        assertNull(resolver.resolve(makePi()))
    }

    @Test
    fun `resolve returns control url on port 8082`() {
        val resolver = resolverWith("http://192.168.1.10:8081")
        val endpoints = resolver.resolve(makePi())
        assertNotNull(endpoints)
        assertEquals("http://192.168.1.10:8082", endpoints!!.controlBaseUrl)
    }

    @Test
    fun `resolve returns correct rtsp url`() {
        val resolver = resolverWith("http://192.168.1.10:8081")
        val endpoints = resolver.resolve(makePi())
        assertNotNull(endpoints)
        assertEquals("rtsp://192.168.1.10:8554/cam", endpoints!!.rtspUrl)
    }

    @Test
    fun `resolve works with tailscale hostname`() {
        val resolver = resolverWith("http://mypi.tail.ts.net:8081")
        val endpoints = resolver.resolve(makePi())
        assertNotNull(endpoints)
        assertEquals("http://mypi.tail.ts.net:8082", endpoints!!.controlBaseUrl)
        assertEquals("rtsp://mypi.tail.ts.net:8554/cam", endpoints!!.rtspUrl)
    }

    @Test
    fun `resolve preserves http scheme`() {
        val resolver = resolverWith("http://192.168.1.10:8081")
        val endpoints = resolver.resolve(makePi())
        assertTrue(endpoints!!.controlBaseUrl.startsWith("http://"))
    }
}
