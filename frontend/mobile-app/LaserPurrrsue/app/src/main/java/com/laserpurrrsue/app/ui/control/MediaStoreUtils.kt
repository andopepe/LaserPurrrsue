package com.laserpurrrsue.app.ui.control

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class MediaType { VIDEO, IMAGE }

data class MediaItem(
    val id: String,
    val uri: Uri,
    val durationLabel: String?,
    val timeLabel: String,
    val type: MediaType,
    val dateAddedMs: Long
)

fun getDeviceMedia(context: Context): List<MediaItem> {
    val mediaList = mutableListOf<MediaItem>()
    val dateFormat = SimpleDateFormat("MMM dd, h:mm a", Locale.getDefault())

    // 1. Fetch Videos
    val videoCollection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    } else MediaStore.Video.Media.EXTERNAL_CONTENT_URI

    val videoProjection = arrayOf(
        MediaStore.Video.Media._ID,
        MediaStore.Video.Media.DURATION,
        MediaStore.Video.Media.DATE_ADDED
    )

    val videoSelection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?"
    } else "${MediaStore.Video.Media.DATA} LIKE ?"

    context.contentResolver.query(
        videoCollection, videoProjection, videoSelection, arrayOf("%LaserPurrrsue%"), null
    )?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
        val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
        val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)

        while (cursor.moveToNext()) {
            val id = cursor.getLong(idCol)
            val durationMs = cursor.getLong(durationCol)
            val dateMs = cursor.getLong(dateCol) * 1000L

            val uri = ContentUris.withAppendedId(videoCollection, id)

            val minutes = TimeUnit.MILLISECONDS.toMinutes(durationMs)
            val seconds = TimeUnit.MILLISECONDS.toSeconds(durationMs) - TimeUnit.MINUTES.toSeconds(minutes)
            val durationLabel = String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)

            mediaList.add(MediaItem(id.toString(), uri, durationLabel, dateFormat.format(Date(dateMs)), MediaType.VIDEO, dateMs))
        }
    }

    // 2. Fetch Images
    val imageCollection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    } else MediaStore.Images.Media.EXTERNAL_CONTENT_URI

    val imageProjection = arrayOf(
        MediaStore.Images.Media._ID,
        MediaStore.Images.Media.DATE_ADDED
    )

    val imageSelection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
    } else "${MediaStore.Images.Media.DATA} LIKE ?"

    context.contentResolver.query(
        imageCollection, imageProjection, imageSelection, arrayOf("%LaserPurrrsue%"), null
    )?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
        val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)

        while (cursor.moveToNext()) {
            val id = cursor.getLong(idCol)
            val dateMs = cursor.getLong(dateCol) * 1000L
            val uri = ContentUris.withAppendedId(imageCollection, id)

            mediaList.add(MediaItem(id.toString(), uri, null, dateFormat.format(Date(dateMs)), MediaType.IMAGE, dateMs))
        }
    }


    return mediaList.sortedByDescending { it.dateAddedMs }
}
