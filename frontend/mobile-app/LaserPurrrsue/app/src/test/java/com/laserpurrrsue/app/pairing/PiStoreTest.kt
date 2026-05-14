package com.laserpurrrsue.app.pairing

import android.content.Context
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PiStoreTest {

    private lateinit var context: Context
    private lateinit var piStore: PiStore

    private val aliceEmail = "alice@example.com"
    private val bobEmail = "bob@example.com"

    private val alicePi = PairedPi(
        piId = "pi-alice-001",
        localHostname = "alice-pi.local",
        tailscaleHostname = null,
        localIp = "192.168.1.10",
        tailscaleIp = null,
        port = 8081,
        androidDeviceId = "device-alice",
        deviceToken = "token-alice"
    )

    private val bobPi = PairedPi(
        piId = "pi-bob-002",
        localHostname = "bob-pi.local",
        tailscaleHostname = null,
        localIp = "192.168.1.20",
        tailscaleIp = null,
        port = 8081,
        androidDeviceId = "device-bob",
        deviceToken = "token-bob"
    )

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("pi_store", Context.MODE_PRIVATE)
            .edit().clear().commit()
        piStore = PiStore(context)
    }

    // ── load ──────────────────────────────────────────────────────────────────

    @Test
    fun `load returns null when nothing saved for user`() {
        assertNull(piStore.load(aliceEmail))
    }

    @Test
    fun `load returns null for unknown user even if another user has a pi`() {
        piStore.save(aliceEmail, alicePi)
        assertNull(piStore.load(bobEmail))
    }

    // ── save and load ─────────────────────────────────────────────────────────

    @Test
    fun `save and load round-trips a PairedPi correctly`() {
        piStore.save(aliceEmail, alicePi)
        val loaded = piStore.load(aliceEmail)

        assertNotNull(loaded)
        assertEquals(alicePi.piId, loaded!!.piId)
        assertEquals(alicePi.localIp, loaded.localIp)
        assertEquals(alicePi.deviceToken, loaded.deviceToken)
        assertEquals(alicePi.port, loaded.port)
    }

    @Test
    fun `each user sees only their own paired pi`() {
        piStore.save(aliceEmail, alicePi)
        piStore.save(bobEmail, bobPi)

        val loadedAlice = piStore.load(aliceEmail)
        val loadedBob = piStore.load(bobEmail)

        assertEquals("pi-alice-001", loadedAlice!!.piId)
        assertEquals("pi-bob-002", loadedBob!!.piId)
    }

    @Test
    fun `email lookup is case-insensitive`() {
        piStore.save("Alice@Example.COM", alicePi)
        val loaded = piStore.load("alice@example.com")
        assertNotNull(loaded)
        assertEquals(alicePi.piId, loaded!!.piId)
    }

    @Test
    fun `saving a new pi overwrites the old one for the same user`() {
        val updatedPi = alicePi.copy(piId = "pi-alice-updated", localIp = "192.168.1.99")

        piStore.save(aliceEmail, alicePi)
        piStore.save(aliceEmail, updatedPi)

        val loaded = piStore.load(aliceEmail)
        assertEquals("pi-alice-updated", loaded!!.piId)
        assertEquals("192.168.1.99", loaded.localIp)
    }

    // ── clear ─────────────────────────────────────────────────────────────────

    @Test
    fun `clear removes the pi for the given user`() {
        piStore.save(aliceEmail, alicePi)
        piStore.clear(aliceEmail)
        assertNull(piStore.load(aliceEmail))
    }

    @Test
    fun `clear only removes the pi for the specified user`() {
        piStore.save(aliceEmail, alicePi)
        piStore.save(bobEmail, bobPi)

        piStore.clear(aliceEmail)

        assertNull(piStore.load(aliceEmail))
        assertNotNull(piStore.load(bobEmail))
    }

    @Test
    fun `clear on empty store does not throw`() {
        // Should be a no-op
        piStore.clear(aliceEmail)
        assertNull(piStore.load(aliceEmail))
    }
}
