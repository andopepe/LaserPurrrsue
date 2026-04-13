package com.laserpurrrsue.app.pairing

import android.content.Context
import com.google.gson.Gson

class PiStore(context: Context) {
    private val prefs = context.getSharedPreferences("pi_store", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun save(pi: PairedPi) {
        prefs.edit()
            .putString(KEY_PAIRED_PI, gson.toJson(pi))
            .apply()
    }

    fun load(): PairedPi? {
        val json = prefs.getString(KEY_PAIRED_PI, null) ?: return null
        return runCatching { gson.fromJson(json, PairedPi::class.java) }.getOrNull()
    }

    fun clear() {
        prefs.edit().remove(KEY_PAIRED_PI).apply()
    }

    companion object {
        private const val KEY_PAIRED_PI = "paired_pi"
    }
}
