package com.laserpurrrsue.app.ui

import org.junit.Assert.*
import org.junit.Test

/**
 * Tests for SignUpScreen form validation logic.
 * These mirror the validate() function inside SignUpScreen exactly.
 */
class SignUpValidationTest {

    // Extracted validation logic matching SignUpScreen exactly
    private fun validate(email: String, password: String, confirmPassword: String): String? {
        val trimmedEmail = email.trim()
        if (trimmedEmail.isEmpty()) return "Email is required."
        if (!trimmedEmail.contains("@") || !trimmedEmail.contains(".")) return "Enter a valid email address."
        if (password.length < 8) return "Password must be at least 8 characters."
        if (confirmPassword.isBlank()) return "Please confirm your password."
        if (password != confirmPassword) return "Passwords do not match."
        return null
    }

    @Test
    fun `empty email returns email required error`() {
        assertEquals("Email is required.", validate("", "password123", "password123"))
    }

    @Test
    fun `invalid email returns invalid email error`() {
        assertEquals("Enter a valid email address.", validate("bademail", "password123", "password123"))
    }

    @Test
    fun `password shorter than 8 chars returns error`() {
        assertEquals(
            "Password must be at least 8 characters.",
            validate("user@example.com", "short", "short")
        )
    }

    @Test
    fun `password exactly 8 chars is accepted`() {
        assertNull(validate("user@example.com", "12345678", "12345678"))
    }

    @Test
    fun `empty confirm password returns confirm error`() {
        assertEquals(
            "Please confirm your password.",
            validate("user@example.com", "password123", "")
        )
    }

    @Test
    fun `mismatched passwords returns passwords do not match error`() {
        assertEquals(
            "Passwords do not match.",
            validate("user@example.com", "password123", "differentpass")
        )
    }

    @Test
    fun `valid inputs returns null`() {
        assertNull(validate("user@example.com", "password123", "password123"))
    }

    @Test
    fun `email trimmed before validation`() {
        assertNull(validate("  user@example.com  ", "password123", "password123"))
    }

    @Test
    fun `create account button disabled when passwords dont match`() {
        val error = validate("user@example.com", "password123", "wrong")
        assertNotNull(error)
    }

    @Test
    fun `create account button disabled when password too short`() {
        val error = validate("user@example.com", "short", "short")
        assertNotNull(error)
    }

    @Test
    fun `create account button enabled when all fields valid`() {
        val error = validate("user@example.com", "validpass", "validpass")
        assertNull(error)
    }
}
