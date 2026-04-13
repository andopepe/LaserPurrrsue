package com.laserpurrrsue.app.ui.control

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.laserpurrrsue.app.device.DeviceEndpoints
import com.laserpurrrsue.app.device.PiEndpointResolver
import com.laserpurrrsue.app.device.http.AimRequest
import com.laserpurrrsue.app.device.http.JoystickRequest
import com.laserpurrrsue.app.device.http.PiHttpClient
import com.laserpurrrsue.app.pairing.PairedPi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlScreen(
    pairedPi: PairedPi?,
    onBack: () -> Unit,
    onEndSession: (totalMoves: Int, safetyStops: Int) -> Unit,
    onOpenRecordings: () -> Unit
) {
    var speed by remember { mutableStateOf(0.6f) }
    var dragMode by remember { mutableStateOf(false) }
    var isRecording by remember { mutableStateOf(false) }
    var laserOn by remember { mutableStateOf(false) }

    val orientation = LocalConfiguration.current.orientation
    val isLandscape = orientation == Configuration.ORIENTATION_LANDSCAPE
    val context = LocalContext.current

    val resolver = remember { PiEndpointResolver() }
    val http = remember { PiHttpClient() }
    val rtspRecorder = remember { RtspRecorder(context) }

    var endpoints by remember { mutableStateOf<DeviceEndpoints?>(null) }
    var resolveError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pairedPi) {
        resolveError = null
        endpoints = null

        if (pairedPi == null) {
            resolveError = "No paired device"
            return@LaunchedEffect
        }

        val resolved = withContext(Dispatchers.IO) {
            resolver.resolve(pairedPi)
        }

        if (resolved == null) {
            resolveError = "Could not reach paired Pi"
        } else {
            endpoints = resolved
        }
    }

    if (pairedPi == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No paired device")
        }
        return
    }

    val currentEndpoints = endpoints
    if (currentEndpoints == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(resolveError ?: "Resolving Pi connection…")
        }
        return
    }

    if (isLandscape) {
        LandscapeControlView(
            pairedPi = pairedPi,
            endpoints = currentEndpoints,
            http = http,
            rtspRecorder = rtspRecorder,
            isRecording = isRecording,
            onRecordingChange = { isRecording = it },
            laserOn = laserOn,
            onLaserChange = { laserOn = it },
            speed = speed,
            dragMode = dragMode,
            onDragModeChange = { dragMode = it }
        )
    } else {
        PortraitTapoStyleView(
            pairedPi = pairedPi,
            endpoints = currentEndpoints,
            http = http,
            rtspRecorder = rtspRecorder,
            isRecording = isRecording,
            onRecordingChange = { isRecording = it },
            laserOn = laserOn,
            onLaserChange = { laserOn = it },
            speed = speed,
            dragMode = dragMode,
            onDragModeChange = { dragMode = it },
            onSpeedChange = { speed = it },
            onBack = onBack,
            onOpenRecordings = onOpenRecordings
        )
    }
}

@Composable
private fun LandscapeControlView(
    pairedPi: PairedPi,
    endpoints: DeviceEndpoints,
    http: PiHttpClient,
    rtspRecorder: RtspRecorder,
    isRecording: Boolean,
    onRecordingChange: (Boolean) -> Unit,
    laserOn: Boolean,
    onLaserChange: (Boolean) -> Unit,
    speed: Float,
    dragMode: Boolean,
    onDragModeChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var lastDirectionLabel by remember { mutableStateOf("Center") }
    var lastJoystickSendMs by remember { mutableStateOf(0L) }
    var lastDragSendMs by remember { mutableStateOf(0L) }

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
            LiveRtspPlayer(
                rtspUrl = endpoints.rtspUrl,
                modifier = Modifier.fillMaxSize()
            )

            DragControlOverlay(
                enabled = dragMode,
                onPoint = { x, y ->
                    val now = System.currentTimeMillis()
                    if (now - lastDragSendMs < 50L) return@DragControlOverlay
                    lastDragSendMs = now

                    val dir = directionLabelFromNormalized(x, y)
                    if (dir != "Center" && dir != lastDirectionLabel) {
                        lastDirectionLabel = dir
                        scope.launch { snackbarHostState.showSnackbar("Drag: $dir") }
                    }

                    scope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                http.aim(
                                    endpoints.controlBaseUrl,
                                    pairedPi,
                                    AimRequest(x = x, y = y, speed = speed)
                                )
                            }
                        }
                    }
                },
                onPathComplete = { _ ->
                    // no-op for normal drag mode for now
                }
            )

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
                    scope.launch {
                        runCatching {
                            val bytes = withContext(Dispatchers.IO) {
                                http.snapshot(endpoints.controlBaseUrl, pairedPi)
                            }
                            saveSnapshotToGallery(context, bytes)
                        }.onSuccess {
                            snackbarHostState.showSnackbar("Snapshot saved to phone")
                        }.onFailure {
                            snackbarHostState.showSnackbar("Snapshot failed")
                        }
                    }
                }) {
                    Icon(
                        Icons.Filled.CameraAlt,
                        contentDescription = "Snapshot",
                        tint = Color.White
                    )
                }

                Spacer(Modifier.height(18.dp))

                Button(
                    onClick = {
                        scope.launch {
                            runCatching {
                                withContext(Dispatchers.IO) {
                                    http.laser(endpoints.controlBaseUrl, pairedPi, !laserOn)
                                }
                            }.onSuccess { response ->
                                onLaserChange(response.laser_on)
                                snackbarHostState.showSnackbar(
                                    if (response.laser_on) "Laser ON" else "Laser OFF"
                                )
                            }.onFailure {
                                snackbarHostState.showSnackbar("Laser request failed")
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (laserOn) Color.Red else Color.DarkGray
                    ),
                    modifier = Modifier.width(56.dp)
                ) {
                    Text("L", color = Color.White)
                }

                Spacer(Modifier.height(18.dp))

                IconButton(onClick = {
                    scope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                if (isRecording) {
                                    rtspRecorder.stopRecording()
                                } else {
                                    rtspRecorder.startRecording(endpoints.rtspUrl)
                                }
                            }
                        }.onSuccess {
                            val newState = !isRecording
                            onRecordingChange(newState)
                            snackbarHostState.showSnackbar(
                                if (newState) "Recording started"
                                else "Recording saved to phone"
                            )
                        }.onFailure {
                            snackbarHostState.showSnackbar("Recording request failed")
                        }
                    }
                }) {
                    val tint = if (isRecording) Color(0xFFFF5252) else Color.White
                    Icon(
                        Icons.Filled.Videocam,
                        contentDescription = "Record",
                        tint = tint
                    )
                }

                Spacer(Modifier.height(18.dp))

                TextButton(onClick = { onDragModeChange(!dragMode) }) {
                    Text(
                        if (dragMode) "Drag ON" else "Drag OFF",
                        color = if (dragMode) Color(0xFF3FA6FF) else Color.White
                    )
                }
            }

            if (!dragMode) {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 90.dp)
                ) {
                    DpadJoystick(size = 260.dp) { magnitude, angleDeg ->
                        val now = System.currentTimeMillis()
                        if (now - lastJoystickSendMs < 50L) return@DpadJoystick
                        lastJoystickSendMs = now

                        val dir = directionLabelFromPolar(magnitude, angleDeg)
                        if (dir != "Center" && dir != lastDirectionLabel) {
                            lastDirectionLabel = dir
                            scope.launch { snackbarHostState.showSnackbar("Joystick: $dir") }
                        }

                        scope.launch {
                            runCatching {
                                withContext(Dispatchers.IO) {
                                    http.joystick(
                                        endpoints.controlBaseUrl,
                                        pairedPi,
                                        JoystickRequest(
                                            angleDeg = angleDeg,
                                            magnitude = magnitude
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PortraitTapoStyleView(
    pairedPi: PairedPi,
    endpoints: DeviceEndpoints,
    http: PiHttpClient,
    rtspRecorder: RtspRecorder,
    isRecording: Boolean,
    onRecordingChange: (Boolean) -> Unit,
    laserOn: Boolean,
    onLaserChange: (Boolean) -> Unit,
    speed: Float,
    dragMode: Boolean,
    onDragModeChange: (Boolean) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onBack: () -> Unit,
    onOpenRecordings: () -> Unit
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var lastDirectionLabel by remember { mutableStateOf("Center") }
    var lastJoystickSendMs by remember { mutableLongStateOf(0L) }
    var lastDragSendMs by remember { mutableLongStateOf(0L) }

    var recordingsList by remember { mutableStateOf<List<RecordingClip>>(emptyList()) }

    val bg = Color(0xFF111111)
    val panel = Color(0xFF1E1E1E)
    val panel2 = Color(0xFF151515)
    val text = Color(0xFFECECEC)
    val blue = Color(0xFF3FA6FF)

    var activePanel by remember { mutableStateOf<String?>(null) }

    // Setup the permission requester
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        // If any storage permission was granted, load the videos!
        if (permissions.values.any { it }) {
            scope.launch(Dispatchers.IO) {
                recordingsList = getLocalRecordings(context)
            }
        } else {
            scope.launch { snackbarHostState.showSnackbar("Storage permission denied") }
        }
    }

    // When the screen opens, ask for permissions immediately
    LaunchedEffect(Unit) {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android 13+
            arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_IMAGES)
        } else {
            // Android 12 and below
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
        permissionLauncher.launch(perms)
    }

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
                title = { Text("Laser Control", fontWeight = FontWeight.SemiBold) }
            )
        }
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .background(bg)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color.Black)
            ) {
                LiveRtspPlayer(
                    rtspUrl = endpoints.rtspUrl,
                    modifier = Modifier.fillMaxSize()
                )

                DragControlOverlay(
                    enabled = dragMode,
                    onPoint = { x, y ->
                        val now = System.currentTimeMillis()
                        if (now - lastDragSendMs < 50L) return@DragControlOverlay
                        lastDragSendMs = now

                        val dir = directionLabelFromNormalized(x, y)
                        if (dir != "Center" && dir != lastDirectionLabel) {
                            lastDirectionLabel = dir
                            scope.launch { snackbarHostState.showSnackbar("Drag: $dir") }
                        }

                        scope.launch {
                            runCatching {
                                withContext(Dispatchers.IO) {
                                    http.aim(
                                        endpoints.controlBaseUrl,
                                        pairedPi,
                                        AimRequest(x = x, y = y, speed = speed)
                                    )
                                }
                            }
                        }
                    },
                    onPathComplete = { _ ->
                        // no-op for normal drag mode for now
                    }
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(panel2)
                    .padding(horizontal = 28.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    scope.launch {
                        snackbarHostState.showSnackbar("Capturing frame...")

                        val success = takeRtspSnapshot(context, endpoints.rtspUrl)

                        if (success) {
                            snackbarHostState.showSnackbar("Snapshot saved to gallery")
                        } else {
                            snackbarHostState.showSnackbar("Failed to grab video frame")
                        }
                    }
                }) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = "Snapshot", tint = text)
                }

                IconButton(onClick = {
                    scope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                http.laser(endpoints.controlBaseUrl, pairedPi, !laserOn)
                            }
                        }.onSuccess { response ->
                            onLaserChange(response.laser_on)
                            snackbarHostState.showSnackbar(
                                if (response.laser_on) "Laser ON" else "Laser OFF"
                            )
                        }.onFailure {
                            snackbarHostState.showSnackbar("Laser request failed")
                        }
                    }
                }) {
                    Text(
                        "L",
                        color = if (laserOn) Color.Red else text,
                        fontWeight = FontWeight.Bold
                    )
                }

                IconButton(onClick = {
                    scope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                if (isRecording) {
                                    rtspRecorder.stopRecording()
                                } else {
                                    rtspRecorder.startRecording(endpoints.rtspUrl)
                                }
                            }
                        }.onSuccess {
                            val newState = !isRecording
                            onRecordingChange(newState)

                            if (!newState) {
                                scope.launch(Dispatchers.IO) {
                                    kotlinx.coroutines.delay(500) // Buffer for MediaStore insertion
                                    recordingsList = getLocalRecordings(context)
                                }
                            }

                            snackbarHostState.showSnackbar(
                                if (newState) "Recording started" else "Recording saved to phone"
                            )
                        }.onFailure {
                            snackbarHostState.showSnackbar("Recording request failed")
                        }
                    }
                }) {
                    val tint = if (isRecording) Color(0xFFFF5252) else text
                    Icon(Icons.Filled.Videocam, contentDescription = "Record", tint = tint)
                }
            }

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
                        ) {
                            Text("X")
                        }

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
                        PlaybackAndDownloadSection(
                            clips = recordingsList,
                            onOpenFullList = onOpenRecordings
                        )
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
                            DpadJoystick(size = 230.dp) { magnitude, angleDeg ->
                                val now = System.currentTimeMillis()
                                if (now - lastJoystickSendMs < 50L) return@DpadJoystick
                                lastJoystickSendMs = now

                                val dir = directionLabelFromPolar(magnitude, angleDeg)
                                if (dir != "Center" && dir != lastDirectionLabel) {
                                    lastDirectionLabel = dir
                                    scope.launch { snackbarHostState.showSnackbar("Joystick: $dir") }
                                }

                                scope.launch {
                                    runCatching {
                                        withContext(Dispatchers.IO) {
                                            http.joystick(
                                                endpoints.controlBaseUrl,
                                                pairedPi,
                                                JoystickRequest(
                                                    angleDeg = angleDeg,
                                                    magnitude = magnitude
                                                )
                                            )
                                        }
                                    }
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
                            "HTTP Control Ready",
                            color = Color(0xFF62D26F),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaybackAndDownloadSection(
    clips: List<RecordingClip> = emptyList(),
    onOpenFullList: () -> Unit = {}
) {
    Column(modifier = Modifier.fillMaxWidth()) {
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
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(clips) { clip ->
                    Column(modifier = Modifier.width(140.dp)) {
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

private fun directionLabelFromPolar(magnitude: Float, angleDeg: Float): String {
    if (magnitude < 0.1f) return "Center"

    return when {
        angleDeg >= 337.5f || angleDeg < 22.5f -> "Right"
        angleDeg < 67.5f -> "Up-Right"
        angleDeg < 112.5f -> "Up"
        angleDeg < 157.5f -> "Up-Left"
        angleDeg < 202.5f -> "Left"
        angleDeg < 247.5f -> "Down-Left"
        angleDeg < 292.5f -> "Down"
        else -> "Down-Right"
    }
}

private fun directionLabelFromNormalized(x: Float, y: Float): String {
    val dx = when {
        x > 0.65f -> "Right"
        x < 0.35f -> "Left"
        else -> ""
    }
    val dy = when {
        y > 0.65f -> "Up"
        y < 0.35f -> "Down"
        else -> ""
    }

    return when {
        dx.isNotEmpty() && dy.isNotEmpty() -> "$dy-$dx"
        dx.isNotEmpty() -> dx
        dy.isNotEmpty() -> dy
        else -> "Center"
    }
}



