package com.laserpurrrsue.app.ui.control

import android.util.Log
import android.view.ViewGroup
import androidx.annotation.OptIn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.ui.PlayerView

private const val TAG = "LiveRtspPlayer"

@OptIn(UnstableApi::class)
@Composable
fun LiveRtspPlayer(
    rtspUrl: String,
    modifier: Modifier = Modifier,
    playWhenReady: Boolean = true,
    useController: Boolean = false,
    showStatus: Boolean = true
) {
    val context = LocalContext.current
    var stateText by remember { mutableStateOf("IDLE") }

    val player = remember(rtspUrl, playWhenReady) {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                250,   // minBufferMs
                1000,  // maxBufferMs
                100,   // bufferForPlaybackMs
                250    // bufferForPlaybackAfterRebufferMs
            )
            .build()

        val mediaItem = MediaItem.Builder()
            .setUri(rtspUrl)
            .build()

        val mediaSource = RtspMediaSource.Factory()
            .setForceUseRtpTcp(true)
            .setTimeoutMs(4000)
            .createMediaSource(mediaItem)

        ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .build()
            .apply {
                setMediaSource(mediaSource)
                prepare()
                this.playWhenReady = playWhenReady

                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        stateText = when (playbackState) {
                            Player.STATE_IDLE -> "IDLE"
                            Player.STATE_BUFFERING -> "BUFFERING"
                            Player.STATE_READY -> "READY"
                            Player.STATE_ENDED -> "ENDED"
                            else -> "STATE:$playbackState"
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

    DisposableEffect(player) {
        onDispose {
            player.release()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    this.useController = useController
                    keepScreenOn = true
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view ->
                view.player = player
            }
        )

        if (showStatus) {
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
}
