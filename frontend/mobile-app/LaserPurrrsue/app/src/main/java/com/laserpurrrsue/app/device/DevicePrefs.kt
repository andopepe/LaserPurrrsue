package com.laserpurrrsue.app.device

import android.content.Context

class DevicePrefs(context: Context) {
    private val prefs = context.getSharedPreferences("device_prefs", Context.MODE_PRIVATE)

    fun isLinked(): Boolean {
        val rtsp = prefs.getString("rtsp", "") ?: ""
        val ws = prefs.getString("ws", "") ?: ""
        return rtsp.isNotBlank() && ws.isNotBlank()
    }

    fun save(rtspUrl: String, wsUrl: String) {
        prefs.edit()
            .putString("rtsp", rtspUrl.trim())
            .putString("ws", wsUrl.trim())
            .apply()
    }

    fun clear() {
        prefs.edit().remove("rtsp").remove("ws").apply()
    }

    fun rtspUrl(): String = prefs.getString("rtsp", "") ?: ""
    fun wsUrl(): String = prefs.getString("ws", "") ?: ""
}
