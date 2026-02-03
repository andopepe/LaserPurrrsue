package com.laserpurrrsue.app

import android.util.Log
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.ui.graphics.Color

private const val TAG = "LiveScreen"

@Composable
fun LiveScreen(
    rtspUrl: String,
    autoplay: Boolean = true,
    useController: Boolean = false
) {
    val context = LocalContext.current
    var stateText by remember { mutableStateOf("IDLE") }

    val exoPlayer = remember(rtspUrl, autoplay) {
        ExoPlayer.Builder(context).build().apply {
            val item = MediaItem.Builder()
                .setUri(rtspUrl)
                .setMimeType(MimeTypes.APPLICATION_RTSP) // hints the type; autodetect also works
                .build()
            setMediaItem(item)
            prepare()
            playWhenReady = autoplay

            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    stateText = when (playbackState) {
                        Player.STATE_IDLE -> "IDLE"
                        Player.STATE_BUFFERING -> "BUFFERING"
                        Player.STATE_READY -> "READY"
                        Player.STATE_ENDED -> "ENDED"
                        else -> "state:$playbackState"
                    }
                    Log.d(TAG, "state=$stateText")
                }

                override fun onPlayerError(error: PlaybackException) {
                    stateText = "ERROR: ${error.errorCodeName}"
                    Log.e(TAG, "Player error: ${error.message}", error)
                }
            })
        }
    }

    DisposableEffect(Unit) {
        onDispose { exoPlayer.release() }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    this.useController = useController
                    keepScreenOn = true
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { it.player = exoPlayer }
        )

        Text(
            text = stateText,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .background(Color(0xAA000000))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            color = Color.White
        )
    }
}
