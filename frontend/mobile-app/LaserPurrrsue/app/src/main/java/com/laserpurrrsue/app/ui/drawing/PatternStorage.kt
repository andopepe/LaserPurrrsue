package com.laserpurrrsue.app.ui.drawing // or .ui.drawing

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.laserpurrrsue.app.device.http.PathPoint
import java.util.UUID

data class SavedPattern(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val points: List<PathPoint>
)

class PatternStorage(context: Context) {
    private val prefs = context.getSharedPreferences("laser_patterns", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun savePattern(pattern: SavedPattern) {
        val currentPatterns = getPatterns().toMutableList()
        currentPatterns.add(pattern)
        prefs.edit().putString("saved_patterns", gson.toJson(currentPatterns)).apply()
    }

    fun getPatterns(): List<SavedPattern> {
        val json = prefs.getString("saved_patterns", null) ?: return emptyList()
        val type = object : TypeToken<List<SavedPattern>>() {}.type
        return gson.fromJson(json, type)
    }

    fun deletePattern(id: String) {
        val currentPatterns = getPatterns().toMutableList()
        currentPatterns.removeAll { it.id == id }
        prefs.edit().putString("saved_patterns", gson.toJson(currentPatterns)).apply()
    }
}
