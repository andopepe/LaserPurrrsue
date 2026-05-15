package com.laserpurrrsue.app.nav

import android.content.Context
import com.laserpurrrsue.app.auth.AuthStore
import com.laserpurrrsue.app.pairing.PairedPi
import com.laserpurrrsue.app.pairing.PiStore
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AppNavLogicTest {

    private lateinit var context: Context
    private lateinit var auth: AuthStore
    private lateinit var piStore: PiStore

    private val testEmail = "alice@example.com"
    private val testPassword = "password123"

    private val testPi = PairedPi(
        piId = "pi-001",
        localIp = "192.168.1.10",
        localHostname = "mypi.local",
        tailscaleIp = null,
        tailscaleHostname = null,
        port = 8081,
        androidDeviceId = "device-123",
        deviceToken = "token-abc"
    )

    // Mirrors the start destination logic in AppNav exactly
    private fun determineStartDestination(): String {
        return when {
            !auth.isLoggedIn() -> "login"
            piStore.load(auth.currentEmail()!!) == null -> "pair"
            else -> "home"
        }
    }

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("auth_store", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("pi_store", Context.MODE_PRIVATE).edit().clear().commit()
        auth = AuthStore(context)
        piStore = PiStore(context)
    }

    // ── start destination ─────────────────────────────────────────────────────

    @Test
    fun `start destination is login when not logged in`() {
        assertEquals("login", determineStartDestination())
    }

    @Test
    fun `start destination is pair when logged in but no pi paired`() {
        auth.saveUser(testEmail, testPassword)
        auth.setLoggedIn(testEmail)
        assertEquals("pair", determineStartDestination())
    }

    @Test
    fun `start destination is home when logged in and pi is paired`() {
        auth.saveUser(testEmail, testPassword)
        auth.setLoggedIn(testEmail)
        piStore.save(testEmail, testPi)
        assertEquals("home", determineStartDestination())
    }

    // ── login flow ────────────────────────────────────────────────────────────

    @Test
    fun `after login with no pi destination is pair`() {
        auth.saveUser(testEmail, testPassword)
        val ok = auth.validate(testEmail, testPassword)
        assertTrue(ok)
        auth.setLoggedIn(testEmail)

        val next = if (piStore.load(testEmail) != null) "home" else "pair"
        assertEquals("pair", next)
    }

    @Test
    fun `after login with existing pi destination is home`() {
        auth.saveUser(testEmail, testPassword)
        auth.setLoggedIn(testEmail)
        piStore.save(testEmail, testPi)
        auth.logout()

        // Log back in
        auth.setLoggedIn(testEmail)
        val next = if (piStore.load(testEmail) != null) "home" else "pair"
        assertEquals("home", next)
    }

    @Test
    fun `invalid login does not change session`() {
        auth.saveUser(testEmail, testPassword)
        val ok = auth.validate(testEmail, "wrongpassword")
        assertFalse(ok)
        assertFalse(auth.isLoggedIn())
    }

    // ── logout flow ───────────────────────────────────────────────────────────

    @Test
    fun `after logout start destination is login`() {
        auth.saveUser(testEmail, testPassword)
        auth.setLoggedIn(testEmail)
        piStore.save(testEmail, testPi)

        auth.logout()
        assertEquals("login", determineStartDestination())
    }

    @Test
    fun `logout does not remove paired pi`() {
        auth.saveUser(testEmail, testPassword)
        auth.setLoggedIn(testEmail)
        piStore.save(testEmail, testPi)

        auth.logout()

        // Pi should still be there after logout
        assertNotNull(piStore.load(testEmail))
    }

    // ── multi-account routing ─────────────────────────────────────────────────

    @Test
    fun `different accounts route to different destinations based on their pi`() {
        val bobEmail = "bob@example.com"

        // Alice has a Pi, Bob does not
        auth.saveUser(testEmail, testPassword)
        auth.saveUser(bobEmail, "bobpass123")
        piStore.save(testEmail, testPi)

        // Alice logs in -> should go to home
        auth.setLoggedIn(testEmail)
        assertEquals("home", determineStartDestination())

        // Bob logs in -> should go to pair
        auth.logout()
        auth.setLoggedIn(bobEmail)
        assertEquals("pair", determineStartDestination())
    }

    @Test
    fun `signup flow sets logged in and routes to pair`() {
        // Simulate signup
        auth.saveUser(testEmail, testPassword)
        auth.setLoggedIn(testEmail)

        // After signup, no Pi paired yet
        assertEquals("pair", determineStartDestination())
    }
}
