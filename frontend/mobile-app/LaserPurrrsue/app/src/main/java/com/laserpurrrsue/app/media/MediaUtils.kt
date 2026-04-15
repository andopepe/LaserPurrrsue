package com.laserpurrrsue.app.media

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

fun openMediaFile(context: Context, filePath: String) {
    val file = File(filePath)
    if (!file.exists()) return

    val mimeType = if (file.extension.equals("mp4", ignoreCase = true)) {
        "video/mp4"
    } else {
        "image/jpeg"
    }

    // This matches the authority we will set in the Manifest
    val authority = "${context.packageName}.provider"

    val uri: Uri = FileProvider.getUriForFile(context, authority, file)

    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    context.startActivity(Intent.createChooser(intent, "Open with..."))
}
