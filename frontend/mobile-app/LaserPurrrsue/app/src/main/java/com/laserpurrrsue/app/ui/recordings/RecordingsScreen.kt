package com.laserpurrrsue.app.ui.recordings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material3.TabRowDefaults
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
    val context = LocalContext.current
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabs = listOf("Videos", "Snapshots")

    // Filter list based on selected tab
    val filteredList = remember(selectedTabIndex, mediaItems) {
        mediaItems.filter {
            if (selectedTabIndex == 0) it.type == MediaType.VIDEO else it.type == MediaType.IMAGE
        }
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
                            Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
                TabRow(
                    selectedTabIndex = selectedTabIndex,
                    containerColor = Color(0xFF111111),
                    contentColor = Color(0xFF3FA6FF),
                    indicator = { tabPositions ->
                        TabRowDefaults.Indicator(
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredList, key = { it.id }) { item ->
                        MediaRow(
                            item = item,
                            onClick = { openMedia(context, item) }
                        )
                    }
                }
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
        // Thumbnail Box using Coil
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
                    // If it's a video, tell Coil to extract a frame from 1 second in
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

            // Overlay duration if it's a video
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

private fun openMedia(context: Context, item: MediaItem) {
    val mimeType = if (item.type == MediaType.VIDEO) "video/*" else "image/*"

    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(item.uri, mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    // Wrap in a chooser so it doesn't crash if they don't have a default app set
    val chooser = Intent.createChooser(intent, "Open with")
    context.startActivity(chooser)
}
