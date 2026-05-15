package com.laserpurrrsue.app.auth

import android.content.Context
import android.content.SharedPreferences
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AuthStoreTest {

    private lateinit var context: Context
    private lateinit var authStore: AuthStore

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        // Clear shared prefs before each test so tests don't bleed into each other
        context.getSharedPreferences("auth_store", Context.MODE_PRIVATE)
            .edit().clear().commit()
        authStore = AuthStore(context)
    }

    // ── isLoggedIn / currentEmail ─────────────────────────────────────────────

    @Test
    fun `isLoggedIn returns false when no session exists`() {
        assertFalse(authStore.isLoggedIn())
    }

    @Test
    fun `currentEmail returns null when no session exists`() {
        assertNull(authStore.currentEmail())
    }

    @Test
    fun `isLoggedIn returns true after setLoggedIn`() {
        authStore.setLoggedIn("alice@example.com")
        assertTrue(authStore.isLoggedIn())
    }

    @Test
    fun `currentEmail returns the email passed to setLoggedIn`() {
        authStore.setLoggedIn("alice@example.com")
        assertEquals("alice@example.com", authStore.currentEmail())
    }

    @Test
    fun `currentEmail trims whitespace from email`() {
        authStore.setLoggedIn("  alice@example.com  ")
        assertEquals("alice@example.com", authStore.currentEmail())
    }

    // ── saveUser / validate ───────────────────────────────────────────────────

    @Test
    fun `validate returns false when no users saved`() {
        assertFalse(authStore.validate("alice@example.com", "password123"))
    }

    @Test
    fun `validate returns true for correct credentials`() {
        authStore.saveUser("alice@example.com", "password123")
        assertTrue(authStore.validate("alice@example.com", "password123"))
    }

    @Test
    fun `validate returns false for wrong password`() {
        authStore.saveUser("alice@example.com", "password123")
        assertFalse(authStore.validate("alice@example.com", "wrongpassword"))
    }

    @Test
    fun `validate returns false for wrong email`() {
        authStore.saveUser("alice@example.com", "password123")
        assertFalse(authStore.validate("bob@example.com", "password123"))
    }

    @Test
    fun `validate trims email whitespace`() {
        authStore.saveUser("alice@example.com", "password123")
        assertTrue(authStore.validate("  alice@example.com  ", "password123"))
    }

    // ── multi-user isolation ──────────────────────────────────────────────────

    @Test
    fun `multiple users can be saved and validated independently`() {
        authStore.saveUser("alice@example.com", "alicePass")
        authStore.saveUser("bob@example.com", "bobPass")

        assertTrue(authStore.validate("alice@example.com", "alicePass"))
        assertTrue(authStore.validate("bob@example.com", "bobPass"))
        // Cross-check: Alice's password doesn't work for Bob
        assertFalse(authStore.validate("alice@example.com", "bobPass"))
        assertFalse(authStore.validate("bob@example.com", "alicePass"))
    }

    @Test
    fun `saving a user does not log them in`() {
        authStore.saveUser("alice@example.com", "password123")
        assertFalse(authStore.isLoggedIn())
        assertNull(authStore.currentEmail())
    }

    @Test
    fun `setLoggedIn switches between accounts correctly`() {
        authStore.saveUser("alice@example.com", "alicePass")
        authStore.saveUser("bob@example.com", "bobPass")

        authStore.setLoggedIn("alice@example.com")
        assertEquals("alice@example.com", authStore.currentEmail())

        authStore.setLoggedIn("bob@example.com")
        assertEquals("bob@example.com", authStore.currentEmail())
    }

    @Test
    fun `updating a user password overwrites the old one`() {
        authStore.saveUser("alice@example.com", "oldPassword")
        authStore.saveUser("alice@example.com", "newPassword")

        assertFalse(authStore.validate("alice@example.com", "oldPassword"))
        assertTrue(authStore.validate("alice@example.com", "newPassword"))
    }

    // ── logout ────────────────────────────────────────────────────────────────

    @Test
    fun `logout clears the session`() {
        authStore.saveUser("alice@example.com", "password123")
        authStore.setLoggedIn("alice@example.com")

        authStore.logout()

        assertFalse(authStore.isLoggedIn())
        assertNull(authStore.currentEmail())
    }

    @Test
    fun `logout does not delete the user account`() {
        authStore.saveUser("alice@example.com", "password123")
        authStore.setLoggedIn("alice@example.com")
        authStore.logout()

        // Can still validate after logout — account still exists
        assertTrue(authStore.validate("alice@example.com", "password123"))
    }

    @Test
    fun `can log back in after logout`() {
        authStore.saveUser("alice@example.com", "password123")
        authStore.setLoggedIn("alice@example.com")
        authStore.logout()

        authStore.setLoggedIn("alice@example.com")
        assertTrue(authStore.isLoggedIn())
        assertEquals("alice@example.com", authStore.currentEmail())
    }
}
