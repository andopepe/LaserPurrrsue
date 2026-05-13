package com.laserpurrrsue.app.auth

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * Multi-user AuthStore.
 *
 * Users are stored as a JSON map of { email -> password } under the key "users_map".
 * The currently-logged-in email is tracked separately under "current_email" so that
 * switching accounts (or logging out) never leaks one user's data to another.
 */
class AuthStore(context: Context) {
    private val prefs = context.getSharedPreferences("auth_store", Context.MODE_PRIVATE)
    private val gson = Gson()

    // ── private helpers ───────────────────────────────────────────────────────

    private fun loadUsersMap(): MutableMap<String, String> {
        val json = prefs.getString("users_map", null) ?: return mutableMapOf()
        val type = object : TypeToken<MutableMap<String, String>>() {}.type
        return runCatching { gson.fromJson<MutableMap<String, String>>(json, type) }
            .getOrDefault(mutableMapOf())
    }

    private fun saveUsersMap(map: Map<String, String>) {
        prefs.edit().putString("users_map", gson.toJson(map)).apply()
    }

    // ── public API ────────────────────────────────────────────────────────────

    /** Returns the email of the currently logged-in user, or null if nobody is logged in. */
    fun currentEmail(): String? = prefs.getString("current_email", null)

    /** True when any user is logged in. */
    fun isLoggedIn(): Boolean = currentEmail() != null

    /**
     * Persist a new (or updated) user account.
     * Does NOT start a session — call [setLoggedIn] separately after saving.
     */
    fun saveUser(email: String, password: String) {
        val map = loadUsersMap()
        map[email.trim()] = password
        saveUsersMap(map)
    }

    /**
     * Returns true when [email] + [password] match a stored account.
     */
    fun validate(email: String, password: String): Boolean {
        val map = loadUsersMap()
        return map[email.trim()] == password
    }

    /** Record [email] as the active session. */
    fun setLoggedIn(email: String) {
        prefs.edit().putString("current_email", email.trim()).apply()
    }

    /** End the current session without deleting the account. */
    fun logout() {
        prefs.edit().remove("current_email").apply()
    }
}
