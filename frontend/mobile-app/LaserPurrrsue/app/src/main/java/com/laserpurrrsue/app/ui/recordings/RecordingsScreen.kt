package com.laserpurrrsue.app.ui.recordings

import android.net.Uri
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.ui.R as Media3R
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.decode.VideoFrameDecoder
import coil.request.videoFrameMillis
import com.laserpurrrsue.app.ui.control.MediaItem
import com.laserpurrrsue.app.ui.control.MediaType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordingsScreen(
    mediaItems: List<MediaItem>,
    onBack: () -> Unit
) {
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabs = listOf("Videos", "Snapshots")

    var selectedMedia by remember { mutableStateOf<MediaItem?>(null) }

    val filteredList = remember(selectedTabIndex, mediaItems) {
        mediaItems.filter {
            if (selectedTabIndex == 0) it.type == MediaType.VIDEO else it.type == MediaType.IMAGE
        }
    }

    LaunchedEffect(selectedTabIndex) {
        selectedMedia = null
    }

    Scaffold(
        containerColor = Color(0xFF111111),
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xFF111111),
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White
                    ),
                    title = { Text("Gallery", fontWeight = FontWeight.SemiBold) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
                TabRow(
                    selectedTabIndex = selectedTabIndex,
                    containerColor = Color(0xFF111111),
                    contentColor = Color(0xFF3FA6FF),
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                            color = Color(0xFF3FA6FF)
                        )
                    }
                ) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTabIndex == index,
                            onClick = { selectedTabIndex = index },
                            text = {
                                Text(
                                    title,
                                    color = if (selectedTabIndex == index) Color(0xFF3FA6FF) else Color.Gray
                                )
                            }
                        )
                    }
                }
            }
        }
    ) { pad ->
        Column(
            modifier = Modifier
                .padding(pad)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (selectedMedia == null) {
                    Text("Select an item below to view", color = Color.Gray)
                } else {
                    if (selectedMedia!!.type == MediaType.VIDEO) {
                        VideoPlayerView(uri = selectedMedia!!.uri)
                    } else {
                        AsyncImage(
                            model = selectedMedia!!.uri,
                            contentDescription = "Snapshot Viewer",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            if (filteredList.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    val emptyText = if (selectedTabIndex == 0) "No recordings yet." else "No snapshots yet."
                    Text(emptyText, color = Color.Gray)
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(filteredList, key = { it.id }) { item ->
                        MediaRow(
                            item = item,
                            onClick = { selectedMedia = item }
                        )
                    }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun VideoPlayerView(uri: Uri) {
    val context = LocalContext.current

    var skipSpeedSeconds by remember { mutableLongStateOf(5L) }
    var showSpeedMenu by remember { mutableStateOf(false) }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build()
    }

    val customPlayer = remember(exoPlayer, skipSpeedSeconds) {
        object : ForwardingPlayer(exoPlayer) {
            override fun getSeekForwardIncrement(): Long = skipSpeedSeconds * 1000L
            override fun getSeekBackIncrement(): Long = skipSpeedSeconds * 1000L

            override fun seekForward() {
                seekTo(currentPosition + getSeekForwardIncrement())
            }

            override fun seekBack() {
                seekTo(currentPosition - getSeekBackIncrement())
            }
        }
    }

    LaunchedEffect(uri) {
        exoPlayer.setMediaItem(ExoMediaItem.fromUri(uri))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    DisposableEffect(Unit) {
        onDispose {
            exoPlayer.release()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = true

                    setShowNextButton(false)
                    setShowPreviousButton(false)

                    val controlView = findViewById<View>(Media3R.id.exo_controller)
                    controlView?.setBackgroundColor(android.graphics.Color.TRANSPARENT)

                    // Hide the native ExoPlayer settings gear
                    val nativeSettingsView = findViewById<View>(Media3R.id.exo_settings)
                    nativeSettingsView?.visibility = View.GONE

                    layoutParams = android.view.ViewGroup.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { playerView ->
                playerView.player = customPlayer
            },
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
        ) {
            IconButton(
                onClick = { showSpeedMenu = true },
                modifier = Modifier.background(
                    Color(0x66000000),
                    shape = MaterialTheme.shapes.small
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Player Settings",
                    tint = Color.White
                )
            }

            DropdownMenu(
                expanded = showSpeedMenu,
                onDismissRequest = { showSpeedMenu = false }
            ) {
                // --- Skip Duration Section ---
                Text(
                    text = "Skip Duration",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Gray,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
                DropdownMenuItem(
                    text = { Text("3 Seconds") },
                    onClick = {
                        skipSpeedSeconds = 3L
                        showSpeedMenu = false
                    }
                )
                DropdownMenuItem(
                    text = { Text("5 Seconds") },
                    onClick = {
                        skipSpeedSeconds = 5L
                        showSpeedMenu = false
                    }
                )
                DropdownMenuItem(
                    text = { Text("10 Seconds") },
                    onClick = {
                        skipSpeedSeconds = 10L
                        showSpeedMenu = false
                    }
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                // --- Playback Speed Section ---
                Text(
                    text = "Playback Speed",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Gray,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
                DropdownMenuItem(
                    text = { Text("0.5x") },
                    onClick = {
                        exoPlayer.setPlaybackSpeed(0.5f)
                        showSpeedMenu = false
                    }
                )
                DropdownMenuItem(
                    text = { Text("1.0x (Normal)") },
                    onClick = {
                        exoPlayer.setPlaybackSpeed(1.0f)
                        showSpeedMenu = false
                    }
                )
                DropdownMenuItem(
                    text = { Text("1.5x") },
                    onClick = {
                        exoPlayer.setPlaybackSpeed(1.5f)
                        showSpeedMenu = false
                    }
                )
                DropdownMenuItem(
                    text = { Text("2.0x") },
                    onClick = {
                        exoPlayer.setPlaybackSpeed(2.0f)
                        showSpeedMenu = false
                    }
                )
            }
        }
    }
}

@Composable
private fun MediaRow(
    item: MediaItem,
    onClick: () -> Unit
) {
    val context = LocalContext.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF1E1E1E))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(width = 90.dp, height = 60.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.DarkGray),
            contentAlignment = Alignment.BottomStart
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(item.uri)
                    .crossfade(true)
                    .apply {
                        if (item.type == MediaType.VIDEO) {
                            decoderFactory(VideoFrameDecoder.Factory())
                            videoFrameMillis(1000)
                        }
                    }
                    .build(),
                contentDescription = "Thumbnail",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            if (item.type == MediaType.VIDEO && item.durationLabel != null) {
                Text(
                    text = item.durationLabel,
                    color = Color.White,
                    modifier = Modifier
                        .padding(4.dp)
                        .background(Color(0x99000000), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (item.type == MediaType.VIDEO) Icons.Filled.Videocam else Icons.Filled.Image,
                    contentDescription = null,
                    tint = Color.Gray,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (item.type == MediaType.VIDEO) "Video Recording" else "Snapshot",
                    color = Color.White,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(text = item.timeLabel, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
        }

        TextButton(onClick = onClick) {
            Text(if (item.type == MediaType.VIDEO) "Play" else "View", color = Color(0xFF3FA6FF))
        }
    }
}
