package com.laserpurrrsue.app.auth

import android.content.Context
import android.content.Context.MODE_PRIVATE

class AuthStore(context: Context) {
    private val prefs = context.getSharedPreferences("auth_prefs", MODE_PRIVATE)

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

    fun hasUser(): Boolean = prefs.contains("email")
}
