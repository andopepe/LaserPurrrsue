package com.laserpurrrsue.app.media

import android.content.Context
import android.os.Environment
import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegSession
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class RtspMediaManager(private val context: Context) {

    var isRecording = false
        private set

    private var currentSession: FFmpegSession? = null

    // Holds our list of local files to display in the UI
    val savedMediaFiles = mutableStateListOf<MediaItem>()

    // Use app-specific external storage to avoid Android 10+ permission hell
    // Files will save to: Android/data/com.laserpurrrsue.app/files/Download
    private val outputDir: File = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        ?: context.filesDir

    init {
        refreshMediaList()
    }

    fun startRecording(rtspUrl: String) {
        if (isRecording) return

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outputFile = File(outputDir, "VID_$timestamp.mp4")

        // Removes "-t 10" so it records indefinitely until stopped.
        // Uses "-c copy" for zero-lag stream dumping.
        val command = "-y -i $rtspUrl -c copy ${outputFile.absolutePath}"

        isRecording = true
        currentSession = FFmpegKit.executeAsync(command) { session ->
            isRecording = false
            currentSession = null

            val returnCode = session.returnCode

            // isValueCancel means you pressed Stop. isValueSuccess means it finished naturally.
            if (returnCode.isValueSuccess || returnCode.isValueCancel) {
                Log.d("FFmpeg", "Recording finished: ${outputFile.name}")
                refreshMediaList()
            } else {
                Log.e("FFmpeg", "Recording failed. Code: $returnCode")
                // Clean up empty/corrupted file if it failed
                if (outputFile.exists() && outputFile.length() == 0L) {
                    outputFile.delete()
                }
            }
        }
    }

    fun stopRecording() {
        if (!isRecording) return

        // Safely unwrap currentSession to avoid concurrency errors
        currentSession?.let { session ->
            FFmpegKit.cancel(session.sessionId)
        }

        isRecording = false
        currentSession = null
    }

    fun takeSnapshot(rtspUrl: String, onComplete: (Boolean) -> Unit) {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outputFile = File(outputDir, "IMG_$timestamp.jpg")

        // -vframes 1 grabs a single frame. -y overwrites if exists.
        val command = "-y -i $rtspUrl -vframes 1 -q:v 2 ${outputFile.absolutePath}"

        FFmpegKit.executeAsync(command) { session ->
            val success = session.returnCode.isValueSuccess
            if (success) {
                Log.d("FFmpeg", "Snapshot saved: ${outputFile.name}")
                refreshMediaList()
            } else {
                Log.e("FFmpeg", "Snapshot failed")
            }
            onComplete(success)
        }
    }

    fun refreshMediaList() {
        savedMediaFiles.clear()
        val files = outputDir.listFiles() ?: return

        // Sort newest first
        val media = files
            .filter { it.extension == "mp4" || it.extension == "jpg" }
            .sortedByDescending { it.lastModified() }
            .map { file ->
                val type = if (file.extension == "mp4") MediaType.VIDEO else MediaType.IMAGE
                MediaItem(
                    file = file,
                    name = file.name,
                    type = type,
                    timestamp = file.lastModified()
                )
            }

        savedMediaFiles.addAll(media)
    }
}

enum class MediaType { VIDEO, IMAGE }

data class MediaItem(
    val file: File,
    val name: String,
    val type: MediaType,
    val timestamp: Long
)
