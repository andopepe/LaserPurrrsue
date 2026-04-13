package com.laserpurrrsue.app.ui.control

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegSession
import com.arthenica.ffmpegkit.ReturnCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

// 1. Data Class for Playback UI
data class RecordingClip(
    val id: String,
    val durationLabel: String,
    val timeLabel: String
)

// 2. Snapshot Utility
fun saveSnapshotToGallery(context: Context, bytes: ByteArray) {
    if (bytes.isEmpty()) return // Safety check

    val filename = "laser_snapshot_${System.currentTimeMillis()}.jpg"

    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, filename)
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        // Use DCIM so it groups with Videos into one Album
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/LaserPurrrsue")
        }
    }

    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return

    resolver.openOutputStream(uri)?.use { stream ->
        stream.write(bytes)
        stream.flush()
    }
}
// 3. Playback Fetcher Utility
fun getLocalRecordings(context: Context): List<RecordingClip> {
    val clips = mutableListOf<RecordingClip>()

    val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    } else {
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    }

    val projection = arrayOf(
        MediaStore.Video.Media._ID,
        MediaStore.Video.Media.DURATION,
        MediaStore.Video.Media.DATE_ADDED
    )

    val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?"
    } else {
        "${MediaStore.Video.Media.DATA} LIKE ?"
    }

    // Catch files whether they are in Movies/ or DCIM/
    val selectionArgs = arrayOf("%LaserPurrrsue%")
    val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

    context.contentResolver.query(
        collection, projection, selection, selectionArgs, sortOrder
    )?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
        val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
        val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)

        val dateFormat = SimpleDateFormat("MMM dd, h:mm a", Locale.getDefault())

        while (cursor.moveToNext()) {
            val id = cursor.getLong(idCol).toString()

            // Safety check: Sometimes MediaStore duration is null if the file just saved
            val durationMs = cursor.getLong(durationCol)
            val dateMs = cursor.getLong(dateCol) * 1000L

            val minutes = TimeUnit.MILLISECONDS.toMinutes(durationMs)
            val seconds = TimeUnit.MILLISECONDS.toSeconds(durationMs) - TimeUnit.MINUTES.toSeconds(minutes)
            val durationLabel = String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
            val timeLabel = dateFormat.format(Date(dateMs))

            clips.add(RecordingClip(id, durationLabel, timeLabel))
        }
    }

    return clips
}

// 4. RTSP Recorder Class
class RtspRecorder(private val context: Context) {
    private var currentSession: FFmpegSession? = null
    private var currentOutputFile: File? = null

    suspend fun startRecording(rtspUrl: String): Boolean = withContext(Dispatchers.IO) {
        if (currentSession != null) return@withContext false

        // Record to cache first, as FFmpeg requires a direct file path
        // (MediaStore uses URIs which FFmpeg cannot write to directly)
        val fileName = "laser_recording_${System.currentTimeMillis()}.mp4"
        val outputFile = File(context.cacheDir, fileName)
        currentOutputFile = outputFile

        // -rtsp_transport tcp: Ensures a stable connection
        // -i: The input RTSP stream
        // -c copy: Copies the stream without re-encoding (saves battery and CPU)
        val command = "-rtsp_transport tcp -i $rtspUrl -c copy ${outputFile.absolutePath}"

        // Execute async so we don't block the thread
        currentSession = FFmpegKit.executeAsync(command) { session ->
            val returnCode = session.returnCode
            if (ReturnCode.isSuccess(returnCode) || ReturnCode.isCancel(returnCode)) {
                // When canceled (stopped) or successfully ended, save to gallery
                saveVideoToGallery(context, outputFile)
            } else {
                Log.e("RtspRecorder", "Recording failed with state ${session.state} and return code $returnCode")
                outputFile.delete() // Clean up failed file
            }
        }
        return@withContext true
    }

    suspend fun stopRecording(): Boolean = withContext(Dispatchers.IO) {
        currentSession?.let { session ->
            // Canceling the session cleanly finalizes the MP4 file
            FFmpegKit.cancel(session.sessionId)
            currentSession = null
            return@withContext true
        }
        return@withContext false
    }

    private fun saveVideoToGallery(context: Context, file: File) {
        if (!file.exists() || file.length() == 0L) return

        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            // Use DCIM so it groups with Images into one Album
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "DCIM/LaserPurrrsue")
            }
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return

        try {
            resolver.openOutputStream(uri)?.use { outputStream ->
                file.inputStream().use { inputStream ->
                    inputStream.copyTo(outputStream)
                }
            }
        } catch (e: Exception) {
            Log.e("RtspRecorder", "Failed to copy video to MediaStore", e)
        } finally {
            file.delete()
        }
    }
}

suspend fun takeRtspSnapshot(context: Context, rtspUrl: String): Boolean = withContext(Dispatchers.IO) {
    // Create a temporary file to hold the snapshot
    val fileName = "laser_snapshot_temp_${System.currentTimeMillis()}.jpg"
    val outputFile = File(context.cacheDir, fileName)

    // FFmpeg command to grab exactly ONE frame (-vframes 1) from the RTSP stream
    val command = "-rtsp_transport tcp -y -i $rtspUrl -vframes 1 -q:v 2 ${outputFile.absolutePath}"

    // Run synchronously because we are already inside Dispatchers.IO
    val session = FFmpegKit.execute(command)

    if (ReturnCode.isSuccess(session.returnCode)) {
        try {
            // Read the bytes from the temp file and pass to your existing gallery saver
            val bytes = outputFile.readBytes()
            saveSnapshotToGallery(context, bytes)
            return@withContext true
        } catch (e: Exception) {
            Log.e("RtspSnapshot", "Failed to read temp snapshot file", e)
        } finally {
            outputFile.delete() // Always clean up
        }
    } else {
        Log.e("RtspSnapshot", "FFmpeg failed to grab frame: ${session.failStackTrace}")
    }

    return@withContext false
}
