package com.laserpurrrsue.app.auth

import android.content.Context

class AuthStore(context: Context) {
    private val prefs = context.getSharedPreferences("auth_store", Context.MODE_PRIVATE)

    fun isLoggedIn(): Boolean = prefs.getBoolean("logged_in", false)

    fun setLoggedIn(value: Boolean) {
        prefs.edit().putBoolean("logged_in", value).apply()
    }

    fun saveUser(email: String, password: String) {
        prefs.edit()
            .putString("email", email.trim())
            .putString("password", password)
            .apply()
    }

    fun validate(email: String, password: String): Boolean {
        val savedEmail = prefs.getString("email", null)
        val savedPass = prefs.getString("password", null)
        return email.trim() == savedEmail && password == savedPass
    }

    fun logout() {
        prefs.edit().putBoolean("logged_in", false).apply()
    }
}
