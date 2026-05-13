package com.laserpurrrsue.app.pairing

import android.content.Context
import com.google.gson.Gson

/**
 * Per-user PiStore.
 *
 * Each account's paired Pi is stored under a key that includes the user's email,
 * so logging in with a different account shows that account's paired device — not
 * whatever was paired most recently.
 */
class PiStore(context: Context) {
    private val prefs = context.getSharedPreferences("pi_store", Context.MODE_PRIVATE)
    private val gson = Gson()

    // Build a prefs key that is scoped to this specific user.
    private fun key(email: String) = "paired_pi:${email.trim().lowercase()}"

    fun save(email: String, pi: PairedPi) {
        prefs.edit().putString(key(email), gson.toJson(pi)).apply()
    }

    fun load(email: String): PairedPi? {
        val json = prefs.getString(key(email), null) ?: return null
        return runCatching { gson.fromJson(json, PairedPi::class.java) }.getOrNull()
    }

    fun clear(email: String) {
        prefs.edit().remove(key(email)).apply()
    }
}
