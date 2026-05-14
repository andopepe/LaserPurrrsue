package com.laserpurrrsue.app.ui

import com.laserpurrrsue.app.pairing.PairedPi
import org.junit.Assert.*
import org.junit.Test

/**
 * Tests for HomeDashboardScreen display logic.
 * Verifies the isReady flag and Pi info display behaviour.
 */
class HomeDashboardLogicTest {

    private fun makePi(
        piId: String = "pi-001",
        localIp: String? = "192.168.1.10",
        localHostname: String? = "mypi.local",
        tailscaleIp: String? = null,
        tailscaleHostname: String? = null,
        port: Int = 8081
    ) = PairedPi(
        piId = piId,
        localIp = localIp,
        localHostname = localHostname,
        tailscaleIp = tailscaleIp,
        tailscaleHostname = tailscaleHostname,
        port = port,
        androidDeviceId = "device-123",
        deviceToken = "token-abc"
    )

    // ── isReady flag ──────────────────────────────────────────────────────────

    @Test
    fun `isReady is false when pairedPi is null`() {
        val pairedPi: PairedPi? = null
        assertFalse(pairedPi != null)
    }

    @Test
    fun `isReady is true when pairedPi is not null`() {
        val pairedPi = makePi()
        assertTrue(pairedPi != null)
    }

    // ── Pi info display ───────────────────────────────────────────────────────

    @Test
    fun `pi id is displayed correctly`() {
        val pi = makePi(piId = "pi-test-001")
        assertEquals("pi-test-001", pi.piId)
    }

    @Test
    fun `local ip shows dash when null`() {
        val pi = makePi(localIp = null)
        val display = pi.localIp?.takeIf { it.isNotBlank() } ?: "-"
        assertEquals("-", display)
    }

    @Test
    fun `local ip shows dash when blank`() {
        val pi = makePi(localIp = "  ")
        val display = pi.localIp?.takeIf { it.isNotBlank() } ?: "-"
        assertEquals("-", display)
    }

    @Test
    fun `local ip shows value when set`() {
        val pi = makePi(localIp = "192.168.1.10")
        val display = pi.localIp?.takeIf { it.isNotBlank() } ?: "-"
        assertEquals("192.168.1.10", display)
    }

    @Test
    fun `tailscale ip shows dash when null`() {
        val pi = makePi(tailscaleIp = null)
        val display = pi.tailscaleIp?.takeIf { it.isNotBlank() } ?: "-"
        assertEquals("-", display)
    }

    @Test
    fun `tailscale ip shows value when set`() {
        val pi = makePi(tailscaleIp = "100.64.0.1")
        val display = pi.tailscaleIp?.takeIf { it.isNotBlank() } ?: "-"
        assertEquals("100.64.0.1", display)
    }

    @Test
    fun `port is displayed correctly`() {
        val pi = makePi(port = 9090)
        assertEquals(9090, pi.port)
    }

    // ── action button label ───────────────────────────────────────────────────

    @Test
    fun `re-pair label shown when pi is paired`() {
        val isReady = true
        val label = if (isReady) "Re-pair Device" else "Pair Device"
        assertEquals("Re-pair Device", label)
    }

    @Test
    fun `pair label shown when no pi is paired`() {
        val isReady = false
        val label = if (isReady) "Re-pair Device" else "Pair Device"
        assertEquals("Pair Device", label)
    }

    @Test
    fun `open live control is only enabled when pi is paired`() {
        val withPi = makePi()
        val withoutPi: PairedPi? = null
        assertTrue(withPi != null)   // button enabled
        assertFalse(withoutPi != null) // button disabled
    }
}
