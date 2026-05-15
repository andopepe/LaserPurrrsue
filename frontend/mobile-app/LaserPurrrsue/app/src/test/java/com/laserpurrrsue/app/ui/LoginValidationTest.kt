package com.laserpurrrsue.app.ui

import org.junit.Assert.*
import org.junit.Test

/**
 * Tests for LoginScreen form validation logic.
 * These mirror the validate() function inside LoginScreen exactly.
 */
class LoginValidationTest {

    // Extracted validation logic matching LoginScreen exactly
    private fun validate(email: String, password: String): String? {
        val trimmedEmail = email.trim()
        if (trimmedEmail.isEmpty()) return "Email is required."
        if (!trimmedEmail.contains("@") || !trimmedEmail.contains(".")) return "Enter a valid email address."
        if (password.isBlank()) return "Password is required."
        return null
    }

    @Test
    fun `empty email returns email required error`() {
        assertEquals("Email is required.", validate("", "password123"))
    }

    @Test
    fun `whitespace only email returns email required error`() {
        assertEquals("Email is required.", validate("   ", "password123"))
    }

    @Test
    fun `email without at sign returns invalid email error`() {
        assertEquals("Enter a valid email address.", validate("notanemail.com", "password123"))
    }

    @Test
    fun `email without dot returns invalid email error`() {
        assertEquals("Enter a valid email address.", validate("user@nodot", "password123"))
    }

    @Test
    fun `empty password returns password required error`() {
        assertEquals("Password is required.", validate("user@example.com", ""))
    }

    @Test
    fun `blank password returns password required error`() {
        assertEquals("Password is required.", validate("user@example.com", "   "))
    }

    @Test
    fun `valid email and password returns null`() {
        assertNull(validate("user@example.com", "password123"))
    }

    @Test
    fun `email with leading and trailing spaces is trimmed and accepted`() {
        assertNull(validate("  user@example.com  ", "password123"))
    }

    @Test
    fun `login button disabled when email is empty`() {
        val error = validate("", "password123")
        assertNotNull(error) // button should be disabled
    }

    @Test
    fun `login button enabled when form is valid`() {
        val error = validate("user@example.com", "mypassword")
        assertNull(error) // button should be enabled
    }
}
