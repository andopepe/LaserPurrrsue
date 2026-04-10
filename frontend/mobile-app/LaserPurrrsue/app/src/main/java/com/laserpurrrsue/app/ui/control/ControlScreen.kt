package com.laserpurrrsue.app.ui.control

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.laserpurrrsue.app.DeviceLink
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlScreen(
    rtspUrl: String,
    wsUrl: String,
    deviceLink: DeviceLink,
    onBack: () -> Unit,
    onEndSession: (totalMoves: Int, safetyStops: Int) -> Unit,
    onOpenRecordings: () -> Unit
) {
    var speed by remember { mutableStateOf(0.6f) }
    var dragMode by remember { mutableStateOf(false) }

    val orientation = LocalConfiguration.current.orientation
    val isLandscape = orientation == Configuration.ORIENTATION_LANDSCAPE

    LaunchedEffect(wsUrl) {
        if (!deviceLink.connected) deviceLink.connect(wsUrl)
    }

    if (isLandscape) {
        LandscapeControlView(
            rtspUrl = "rtsp://"+rtspUrl+":8554/cam",
            wsUrl = wsUrl,
            deviceLink = deviceLink,
            speed = speed,
            dragMode = dragMode,
            onDragModeChange = { dragMode = it }
        )
    } else {
        PortraitTapoStyleView(
            rtspUrl = "rtsp://"+rtspUrl+":8554/cam",
            wsUrl = wsUrl,
            deviceLink = deviceLink,
            speed = speed,
            dragMode = dragMode,
            onDragModeChange = { dragMode = it },
            onSpeedChange = { speed = it },
            onBack = onBack,
            onOpenRecordings = onOpenRecordings
        )
    }
}

/* -------------------- LANDSCAPE: video + joystick/drag overlay -------------------- */

@Composable
private fun LandscapeControlView(
    rtspUrl: String,
    wsUrl: String,
    deviceLink: DeviceLink,
    speed: Float,
    dragMode: Boolean,
    onDragModeChange: (Boolean) -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var lastDir by remember { mutableStateOf("Center") }

    LaunchedEffect(wsUrl) {
        if (!deviceLink.connected) deviceLink.connect(wsUrl)
    }

    Scaffold(
        containerColor = Color.Black,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { pad ->
        Box(
            modifier = Modifier
                .padding(pad)
                .fillMaxSize()
                .background(Color.Black)
        ) {
            if (rtspUrl.isNotBlank()) {
                LiveRtspPlayer(rtspUrl = rtspUrl, modifier = Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("RTSP URL not set", color = Color.White)
                }
            }

            // Drag overlay over video
            DragControlOverlay(
                enabled = dragMode,
                onMove = { x, y ->
                    deviceLink.sendJoystick(x, y, speed)

                    val dir = directionLabel(x, y)
                    if (dir != "Center" && dir != lastDir) {
                        lastDir = dir
                        val msg =
                            if (deviceLink.connected) "Drag: $dir (sent)"
                            else "Drag: $dir (WS disconnected)"
                        scope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                }
            )

            // Right sidebar
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp)
                    .width(72.dp)
                    .background(Color(0x99000000))
                    .padding(vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                IconButton(onClick = {
                    deviceLink.snapshot()
                    scope.launch { snackbarHostState.showSnackbar("Snapshot requested") }
                }) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = "Snapshot", tint = Color.White)
                }

                Spacer(Modifier.height(18.dp))

                IconButton(onClick = { deviceLink.toggleRecording() }) {
                    val tint = if (deviceLink.recording) Color(0xFFFF5252) else Color.White
                    Icon(Icons.Filled.Videocam, contentDescription = "Record", tint = tint)
                }

                Spacer(Modifier.height(18.dp))

                IconButton(onClick = {
                    deviceLink.toggleMute()
                    val msg = if (deviceLink.muted) "Muted" else "Unmuted"
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }) {
                    val tint = if (deviceLink.muted) Color(0xFFFFC107) else Color.White
                    Icon(Icons.Filled.MicOff, contentDescription = "Mute", tint = tint)
                }

                Spacer(Modifier.height(18.dp))

                IconButton(onClick = {
                    deviceLink.toggleCall()
                    val msg = if (deviceLink.inCall) "Call started" else "Call ended"
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }) {
                    val tint = if (deviceLink.inCall) Color(0xFF4CAF50) else Color.White
                    Icon(Icons.Filled.Call, contentDescription = "Call", tint = tint)
                }

                Spacer(Modifier.height(18.dp))

                TextButton(onClick = { onDragModeChange(!dragMode) }) {
                    Text(
                        if (dragMode) "Drag ON" else "Drag OFF",
                        color = if (dragMode) Color(0xFF3FA6FF) else Color.White
                    )
                }
            }

            // Joystick only if drag mode OFF
            if (!dragMode) {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 90.dp)
                ) {
                    DpadJoystick(size = 260.dp) { x, y ->
                        deviceLink.sendJoystick(x, y, speed)

                        val dir = directionLabel(x, y)
                        if (dir != "Center" && dir != lastDir) {
                            lastDir = dir
                            val msg =
                                if (deviceLink.connected) "Joystick: $dir (sent)"
                                else "Joystick: $dir (WS disconnected)"
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    }
                }
            }
        }
    }
}

/* -------------------- PORTRAIT: Tapo-like layout -------------------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PortraitTapoStyleView(
    rtspUrl: String,
    wsUrl: String,
    deviceLink: DeviceLink,
    speed: Float,
    dragMode: Boolean,
    onDragModeChange: (Boolean) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onBack: () -> Unit,
    onOpenRecordings: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var lastDir by remember { mutableStateOf("Center") }

    val bg = Color(0xFF111111)
    val panel = Color(0xFF1E1E1E)
    val panel2 = Color(0xFF151515)
    val text = Color(0xFFECECEC)
    val blue = Color(0xFF3FA6FF)

    var activePanel by remember { mutableStateOf<String?>(null) }

    Scaffold(
        containerColor = bg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = bg,
                    titleContentColor = text,
                    navigationIconContentColor = text,
                    actionIconContentColor = text
                ),
                title = { Text("Porch Cam", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { }) {
                        Icon(Icons.Filled.Tune, contentDescription = "Settings")
                    }
                }
            )
        }
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .background(bg)
        ) {
            // VIDEO
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color.Black)
            ) {
                if (rtspUrl.isNotBlank()) {
                    LiveRtspPlayer(rtspUrl = rtspUrl, modifier = Modifier.fillMaxSize())
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("RTSP URL not set", color = Color.White)
                    }
                }

                // Drag overlay on top of video
                DragControlOverlay(
                    enabled = dragMode,
                    onMove = { x, y ->
                        deviceLink.sendJoystick(x, y, speed)

                        val dir = directionLabel(x, y)
                        if (dir != "Center" && dir != lastDir) {
                            lastDir = dir
                            val msg =
                                if (deviceLink.connected) "Drag: $dir (sent)"
                                else "Drag: $dir (WS disconnected)"
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    }
                )
            }

            // ICON ROW
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(panel2)
                    .padding(horizontal = 28.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    deviceLink.snapshot()
                    scope.launch { snackbarHostState.showSnackbar("Snapshot requested") }
                }) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = "Snapshot", tint = text)
                }
                IconButton(onClick = { deviceLink.toggleRecording() }) {
                    val tint = if (deviceLink.recording) Color(0xFFFF5252) else text
                    Icon(Icons.Filled.Videocam, contentDescription = "Record", tint = tint)
                }
                IconButton(onClick = {
                    deviceLink.toggleMute()
                    val msg = if (deviceLink.muted) "Muted" else "Unmuted"
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }) {
                    val tint = if (deviceLink.muted) Color(0xFFFFC107) else text
                    Icon(Icons.Filled.MicOff, contentDescription = "Mute", tint = tint)
                }
                IconButton(onClick = {
                    deviceLink.toggleCall()
                    val msg = if (deviceLink.inCall) "Call started" else "Call ended"
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }) {
                    val tint = if (deviceLink.inCall) Color(0xFF4CAF50) else text
                    Icon(Icons.Filled.Call, contentDescription = "Call", tint = tint)
                }
            }

            // MODE ROW
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(panel2)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("Pan & Tilt", "Playback & Download").forEach { label ->
                    val selected = activePanel == label
                    TextButton(
                        onClick = { activePanel = label },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = if (selected) blue else Color.Gray
                        )
                    ) {
                        Text(label)
                    }
                }
            }

            // BOTTOM PANEL
            activePanel?.let { panelName ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp)
                        .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                        .background(panel)
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { activePanel = null },
                            colors = ButtonDefaults.textButtonColors(contentColor = Color.Gray)
                        ) { Text("X") }

                        Spacer(Modifier.weight(1f))

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(panelName, color = blue, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))
                            Box(
                                Modifier
                                    .width(80.dp)
                                    .height(4.dp)
                                    .background(blue, RoundedCornerShape(99.dp))
                            )
                        }

                        Spacer(Modifier.weight(1f))

                        IconButton(onClick = { }) {
                            Icon(Icons.Filled.Tune, contentDescription = "Tune", tint = Color.Gray)
                        }
                    }

                    Spacer(Modifier.height(22.dp))

                    if (panelName == "Playback & Download") {
                        PlaybackAndDownloadSection(onOpenFullList = onOpenRecordings)
                    } else if (panelName == "Pan & Tilt") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AssistChip(
                                onClick = { onDragModeChange(false) },
                                label = { Text("Joystick") },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = if (!dragMode) blue else Color.DarkGray,
                                    labelColor = Color.White
                                )
                            )
                            AssistChip(
                                onClick = { onDragModeChange(true) },
                                label = { Text("Drag") },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = if (dragMode) blue else Color.DarkGray,
                                    labelColor = Color.White
                                )
                            )
                        }

                        Spacer(Modifier.height(16.dp))

                        if (!dragMode) {
                            DpadJoystick(size = 230.dp) { x, y ->
                                deviceLink.sendJoystick(x, y, speed)

                                val dir = directionLabel(x, y)
                                if (dir != "Center" && dir != lastDir) {
                                    lastDir = dir
                                    val msg =
                                        if (deviceLink.connected) "Joystick: $dir (sent)"
                                        else "Joystick: $dir (WS disconnected)"
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF2A2A2A)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Use video area above for drag control", color = Color.LightGray)
                            }
                        }

                        Spacer(Modifier.height(18.dp))

                        Text("Speed", color = Color.Gray)
                        Slider(
                            value = speed,
                            onValueChange = onSpeedChange,
                            valueRange = 0.1f..1.0f
                        )

                        Text(
                            "WS: ${deviceLink.statusText}",
                            color = if (deviceLink.connected) Color(0xFF62D26F) else Color(0xFFFF6B6B),
                            style = MaterialTheme.typography.bodySmall
                        )

                        if (!deviceLink.connected) {
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = { deviceLink.connect(wsUrl) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Reconnect")
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class RecordingClip(
    val id: String,
    val durationLabel: String,
    val timeLabel: String
)

@Composable
private fun PlaybackAndDownloadSection(
    clips: List<RecordingClip> = emptyList(),
    onOpenFullList: () -> Unit = {}
) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Playback & Download",
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onOpenFullList) {
                Text(">", color = Color.Gray)
            }
        }

        Spacer(Modifier.height(8.dp))

        if (clips.isEmpty()) {
            Text(
                text = "No recordings yet.",
                color = Color.Gray,
                style = MaterialTheme.typography.bodySmall
            )
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(clips) { clip ->
                    Column(
                        modifier = Modifier.width(140.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .height(80.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.DarkGray),
                            contentAlignment = Alignment.BottomStart
                        ) {
                            Text(
                                text = clip.durationLabel,
                                color = Color.White,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .background(Color(0x99000000), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = clip.timeLabel,
                            color = Color.Gray,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

private fun directionLabel(x: Float, y: Float): String {
    val dx = when {
        x > 0.35f -> "Right"
        x < -0.35f -> "Left"
        else -> ""
    }
    val dy = when {
        y > 0.35f -> "Up"
        y < -0.35f -> "Down"
        else -> ""
    }

    return when {
        dx.isNotEmpty() && dy.isNotEmpty() -> "$dy-$dx"
        dx.isNotEmpty() -> dx
        dy.isNotEmpty() -> dy
        else -> "Center"
    }
}
