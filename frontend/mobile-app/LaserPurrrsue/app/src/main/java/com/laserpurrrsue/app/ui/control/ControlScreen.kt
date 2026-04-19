package com.laserpurrrsue.app.ui.control

import android.content.res.Configuration
import android.util.Log
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Gesture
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
import com.laserpurrrsue.app.device.http.JoystickRequest
import com.laserpurrrsue.app.device.http.PathPoint
import com.laserpurrrsue.app.device.http.PathRequest
import com.laserpurrrsue.app.device.http.PiHttpClient
import com.laserpurrrsue.app.pairing.PairedPi
import com.laserpurrrsue.app.ui.drawing.PatternStorage
import com.laserpurrrsue.app.ui.drawing.SavedPattern
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlScreen(
    pairedPi: PairedPi?,
    queueIds: List<String>? = null,
    queueLoop: Boolean = false,
    queueShuffle: Boolean = false,
    onBack: () -> Unit,
    onOpenRecordings: () -> Unit,
    onOpenSavedPatterns: () -> Unit
) {
    var speed by remember { mutableFloatStateOf(0.6f) }
    var dragMode by remember { mutableStateOf(false) }
    var aiMode by remember { mutableStateOf(false) }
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

    LaunchedEffect(pairedPi, currentEndpoints) {
        while (isActive) {
            runCatching {
                withContext(Dispatchers.IO) {
                    http.getLaserStatus(currentEndpoints.controlBaseUrl, pairedPi)
                }
            }.onSuccess { response ->
                if (laserOn != response.laser_on) {
                    laserOn = response.laser_on
                }
            }.onFailure { error ->
                Log.e("LaserSync", "Polling failed: ${error.message}")
            }

            runCatching {
                withContext(Dispatchers.IO) {
                    http.getAiModeStatus(currentEndpoints.controlBaseUrl, pairedPi)
                }
            }.onSuccess { response ->
                if (aiMode != response.ai_enabled) {
                    aiMode = response.ai_enabled
                }
            }.onFailure { error ->
                Log.e("AiModeSync", "Polling failed: ${error.message}")
            }

            delay(2000L)
        }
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
            onDragModeChange = { dragMode = it },
            aiMode = aiMode,
            onAiModeChange = { aiMode = it },
            queueIds = queueIds,
            queueLoop = queueLoop,
            queueShuffle = queueShuffle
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
            aiMode = aiMode,
            onAiModeChange = { aiMode = it },
            onSpeedChange = { speed = it },
            onBack = onBack,
            onOpenRecordings = onOpenRecordings,
            onOpenSavedPatterns = onOpenSavedPatterns,
            queueIds = queueIds,
            queueLoop = queueLoop,
            queueShuffle = queueShuffle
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
    onDragModeChange: (Boolean) -> Unit,
    aiMode: Boolean,
    onAiModeChange: (Boolean) -> Unit,
    queueIds: List<String>?,
    queueLoop: Boolean,
    queueShuffle: Boolean
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val patternStorage = remember { PatternStorage(context) }

    var lastJoystickSendMs by remember { mutableLongStateOf(0L) }
    var replayJob by remember { mutableStateOf<Job?>(null) }

    var showSaveDialog by remember { mutableStateOf(false) }
    var pendingPoints by remember { mutableStateOf<List<PathPoint>>(emptyList()) }
    var patternName by remember { mutableStateOf("") }

    // Toggle for deciding if a drawn pattern should prompt a save
    var isRecordingPath by remember { mutableStateOf(false) }

    // Playback State Overlay Variables
    var isPlayingQueue by remember { mutableStateOf(false) }
    var currentPatternIndex by remember { mutableIntStateOf(0) }
    var totalPatterns by remember { mutableIntStateOf(0) }
    var isLoopingActive by remember { mutableStateOf(false) }

    var isSnapshotFlashing by remember { mutableStateOf(false) }
    val snapshotTint by animateColorAsState(
        targetValue = if (isSnapshotFlashing) Color.Red else Color.White,
        label = "SnapshotFlashLandscape"
    )

    val laserTint by animateColorAsState(
        targetValue = if (laserOn) Color.Red else Color.DarkGray,
        label = "LaserTintLandscape"
    )

    fun stopReplay() {
        replayJob?.cancel()
        replayJob = null
        isPlayingQueue = false // Hides the overlay
    }

    fun setAiMode(enabled: Boolean) {
        if (enabled) {
            stopReplay()
            onDragModeChange(false)
        }

        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    http.setAiMode(
                        endpoints.controlBaseUrl,
                        pairedPi,
                        enabled
                    )
                }
            }.onSuccess { response ->
                onAiModeChange(response.ai_enabled)
            }.onFailure { error ->
                Log.e("AiMode", "AI mode request failed: ${error.message}")
            }
        }
    }

    fun startReplay(queue: List<List<PathPoint>>, loop: Boolean, shuffle: Boolean) {
        stopReplay()
        if (queue.isEmpty()) return

        if (aiMode) {
            setAiMode(false) // Safely turn off AI mode if user hits play
        }

        totalPatterns = queue.size
        isLoopingActive = loop
        isPlayingQueue = true

        replayJob = scope.launch {
            var activeQueue = queue
            if (shuffle) {
                activeQueue = activeQueue.shuffled()
            }

            try {
                do {
                    for ((index, points) in activeQueue.withIndex()) {
                        if (!isActive) break
                        currentPatternIndex = index + 1 // Update Overlay State

                        runCatching {
                            withContext(Dispatchers.IO) {
                                http.path(
                                    endpoints.controlBaseUrl,
                                    pairedPi,
                                    PathRequest(points = points, speed = speed)
                                )
                            }
                        }.onFailure { error ->
                            Log.e("DragPath", "Path playback failed: ${error.message}")
                        }
                        delay(1000L)
                    }
                } while (loop && isActive)
            } finally {
                // Ensure overlay hides if it naturally finishes playing
                isPlayingQueue = false
            }
        }
    }

    fun startManualDragMode() {
        stopReplay()
        if (aiMode) setAiMode(false)
        onDragModeChange(true)
    }

    fun startJoystickMode() {
        stopReplay()
        if (aiMode) setAiMode(false)
        onDragModeChange(false)
    }

    LaunchedEffect(queueIds) {
        if (!queueIds.isNullOrEmpty()) {
            val loadedPatterns = queueIds.mapNotNull { id ->
                patternStorage.getPatterns().find { it.id == id }?.points
            }.filter { it.size >= 2 }

            if (loadedPatterns.isNotEmpty()) {
                if (dragMode) onDragModeChange(false)
                startReplay(loadedPatterns, loop = queueLoop, shuffle = queueShuffle)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { stopReplay() }
    }

    Scaffold(containerColor = Color.Black) { pad ->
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

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp)
            )

            DragControlOverlay(
                enabled = dragMode,
                onPoint = { _, _ -> },
                onPathComplete = { points ->
                    // Set loop = false so manual drawing only plays once
                    startReplay(listOf(points), loop = false, shuffle = false)

                    // Only pop up the save dialog if the toggle is ON
                    if (isRecordingPath) {
                        pendingPoints = points
                        showSaveDialog = true
                    }
                }
            )

            // PLAYBACK OVERLAY UI
            if (isPlayingQueue) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp)
                        .background(Color(0xAA000000), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isLoopingActive) "Looping: $currentPatternIndex / $totalPatterns" else "Playing: $currentPatternIndex / $totalPatterns",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x55FFFFFF))
                            .clickable { stopReplay() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Stop Playback",
                            tint = Color(0xFFFF5252),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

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
                        isSnapshotFlashing = true
                        delay(150L)
                        isSnapshotFlashing = false
                        takeRtspSnapshot(context, endpoints.rtspUrl)
                    }
                }) {
                    Icon(
                        Icons.Filled.CameraAlt,
                        contentDescription = "Snapshot",
                        tint = snapshotTint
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
                            }.onFailure { error ->
                                Log.e("LaserControl", "Laser request failed: ${error.message}")
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = laserTint),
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
                            onRecordingChange(!isRecording)
                        }.onFailure { error ->
                            Log.e("Recording", "Recording request failed: ${error.message}")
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

                TextButton(onClick = {
                    val newMode = !dragMode
                    if (newMode) {
                        startManualDragMode()
                    } else {
                        stopReplay()
                        onDragModeChange(false)
                    }
                }) {
                    Text(
                        if (dragMode) "Drag ON" else "Drag OFF",
                        color = if (dragMode) Color(0xFF3FA6FF) else Color.White
                    )
                }

                // Add Save toggle to landscape sidebar when drag is active
                if (dragMode) {
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = { isRecordingPath = !isRecordingPath }) {
                        Text(
                            if (isRecordingPath) "Save ON" else "Save OFF",
                            color = if (isRecordingPath) Color(0xFF62D26F) else Color.Gray
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                TextButton(onClick = {
                    setAiMode(!aiMode)
                }) {
                    Text(
                        if (aiMode) "AI ON" else "AI OFF",
                        color = if (aiMode) Color(0xFF62D26F) else Color.White
                    )
                }
            }

            if (!dragMode && !aiMode) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 90.dp, bottom = 25.dp)
                ) {
                    DpadJoystick(size = 115.dp) { magnitude, angleDeg ->
                        val now = System.currentTimeMillis()
                        if (now - lastJoystickSendMs < 50L) return@DpadJoystick
                        lastJoystickSendMs = now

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

            if (showSaveDialog) {
                AlertDialog(
                    onDismissRequest = { showSaveDialog = false },
                    title = { Text("Save Pattern?") },
                    text = {
                        OutlinedTextField(
                            value = patternName,
                            onValueChange = { patternName = it },
                            label = { Text("Pattern Name (e.g. Figure 8)") },
                            singleLine = true
                        )
                    },
                    confirmButton = {
                        Button(onClick = {
                            if (patternName.isNotBlank() && pendingPoints.isNotEmpty()) {
                                patternStorage.savePattern(
                                    SavedPattern(name = patternName, points = pendingPoints)
                                )
                            }

                            showSaveDialog = false
                            patternName = ""
                            pendingPoints = emptyList()
                        }) {
                            Text("Save")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            showSaveDialog = false
                            patternName = ""
                            pendingPoints = emptyList()
                        }) {
                            Text("Don't Save")
                        }
                    }
                )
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
    aiMode: Boolean,
    onAiModeChange: (Boolean) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onBack: () -> Unit,
    onOpenRecordings: () -> Unit,
    onOpenSavedPatterns: () -> Unit,
    queueIds: List<String>?,
    queueLoop: Boolean,
    queueShuffle: Boolean
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val patternStorage = remember { PatternStorage(context) }

    var lastJoystickSendMs by remember { mutableLongStateOf(0L) }
    var replayJob by remember { mutableStateOf<Job?>(null) }

    // Playback State Overlay Variables
    var isPlayingQueue by remember { mutableStateOf(false) }
    var currentPatternIndex by remember { mutableIntStateOf(0) }
    var totalPatterns by remember { mutableIntStateOf(0) }
    var isLoopingActive by remember { mutableStateOf(false) }

    var showSaveDialog by remember { mutableStateOf(false) }
    var pendingPoints by remember { mutableStateOf<List<PathPoint>>(emptyList()) }
    var patternName by remember { mutableStateOf("") }

    // Toggle for deciding if a drawn pattern should prompt a save
    var isRecordingPath by remember { mutableStateOf(false) }

    val bg = Color(0xFF111111)
    val panel = Color(0xFF1E1E1E)
    val panel2 = Color(0xFF151515)
    val text = Color(0xFFECECEC)
    val blue = Color(0xFF3FA6FF)
    val green = Color(0xFF62D26F)

    var activePanel by remember { mutableStateOf<String?>(null) }

    var isSnapshotFlashing by remember { mutableStateOf(false) }
    val snapshotTint by animateColorAsState(
        targetValue = if (isSnapshotFlashing) Color.Red else text,
        label = "SnapshotFlashPortrait"
    )

    val laserTint by animateColorAsState(
        targetValue = if (laserOn) Color.Red else text,
        label = "LaserTintPortrait"
    )

    fun stopReplay() {
        replayJob?.cancel()
        replayJob = null
        isPlayingQueue = false // Hides the overlay
    }

    fun setAiMode(enabled: Boolean) {
        if (enabled) {
            stopReplay()
            onDragModeChange(false)
        }

        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    http.setAiMode(
                        endpoints.controlBaseUrl,
                        pairedPi,
                        enabled
                    )
                }
            }.onSuccess { response ->
                onAiModeChange(response.ai_enabled)
            }.onFailure { error ->
                Log.e("AiMode", "AI mode request failed: ${error.message}")
            }
        }
    }

    fun startReplay(queue: List<List<PathPoint>>, loop: Boolean, shuffle: Boolean) {
        stopReplay()
        if (queue.isEmpty()) return

        if (aiMode) {
            setAiMode(false) // Safely turn off AI mode if user hits play
        }

        totalPatterns = queue.size
        isLoopingActive = loop
        isPlayingQueue = true

        replayJob = scope.launch {
            var activeQueue = queue
            if (shuffle) {
                activeQueue = activeQueue.shuffled()
            }

            try {
                do {
                    for ((index, points) in activeQueue.withIndex()) {
                        if (!isActive) break
                        currentPatternIndex = index + 1 // Update Overlay State

                        runCatching {
                            withContext(Dispatchers.IO) {
                                http.path(
                                    endpoints.controlBaseUrl,
                                    pairedPi,
                                    PathRequest(points = points, speed = speed)
                                )
                            }
                        }.onFailure { error ->
                            Log.e("DragPath", "Path playback failed: ${error.message}")
                        }
                        delay(1000L)
                    }
                } while (loop && isActive)
            } finally {
                // Ensure overlay hides if it naturally finishes playing
                isPlayingQueue = false
            }
        }
    }

    fun startManualDragMode() {
        stopReplay()
        if (aiMode) setAiMode(false)
        onDragModeChange(true)
    }

    fun startJoystickMode() {
        stopReplay()
        if (aiMode) setAiMode(false)
        onDragModeChange(false)
    }

    LaunchedEffect(queueIds) {
        if (!queueIds.isNullOrEmpty()) {
            val loadedPatterns = queueIds.mapNotNull { id ->
                patternStorage.getPatterns().find { it.id == id }?.points
            }.filter { it.size >= 2 }

            if (loadedPatterns.isNotEmpty()) {
                if (dragMode) onDragModeChange(false)
                startReplay(loadedPatterns, loop = queueLoop, shuffle = queueShuffle)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { stopReplay() }
    }

    Scaffold(
        containerColor = bg,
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

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 16.dp)
                )

                DragControlOverlay(
                    enabled = dragMode,
                    onPoint = { _, _ -> },
                    onPathComplete = { points ->
                        // Set loop = false so manual drawing only plays once
                        startReplay(listOf(points), loop = false, shuffle = false)

                        // Only pop up the save dialog if the toggle is ON
                        if (isRecordingPath) {
                            pendingPoints = points
                            showSaveDialog = true
                        }
                    }
                )

                // PLAYBACK OVERLAY UI
                if (isPlayingQueue) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(16.dp)
                            .background(Color(0xAA000000), RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isLoopingActive) "Looping: $currentPatternIndex / $totalPatterns" else "Playing: $currentPatternIndex / $totalPatterns",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(0x55FFFFFF))
                                .clickable { stopReplay() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Stop Playback",
                                tint = Color(0xFFFF5252),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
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
                        isSnapshotFlashing = true
                        delay(150L)
                        isSnapshotFlashing = false
                        takeRtspSnapshot(context, endpoints.rtspUrl)
                    }
                }) {
                    Icon(
                        Icons.Filled.CameraAlt,
                        contentDescription = "Snapshot",
                        tint = snapshotTint
                    )
                }

                IconButton(onClick = {
                    scope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                http.laser(endpoints.controlBaseUrl, pairedPi, !laserOn)
                            }
                        }.onSuccess { response ->
                            onLaserChange(response.laser_on)
                        }.onFailure { error ->
                            Log.e("LaserControl", "Laser request failed: ${error.message}")
                        }
                    }
                }) {
                    Text("L", color = laserTint, fontWeight = FontWeight.Bold)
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
                            onRecordingChange(!isRecording)
                        }.onFailure { error ->
                            Log.e("Recording", "Recording request failed: ${error.message}")
                        }
                    }
                }) {
                    val tint = if (isRecording) Color(0xFFFF5252) else text
                    Icon(
                        Icons.Filled.Videocam,
                        contentDescription = "Record",
                        tint = tint
                    )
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
                TextButton(
                    onClick = {
                        activePanel = if (activePanel == "Pan & Tilt") null else "Pan & Tilt"
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = if (activePanel == "Pan & Tilt") blue else Color.Gray
                    )
                ) {
                    Text("Pan & Tilt")
                }

                TextButton(
                    onClick = onOpenRecordings,
                    colors = ButtonDefaults.textButtonColors(contentColor = Color.Gray)
                ) {
                    Text("Playback & Download")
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

                        IconButton(onClick = {
                            onOpenSavedPatterns()
                        }) {
                            Icon(Icons.Filled.Gesture, contentDescription = "Saved Patterns", tint = Color.Gray)
                        }
                    }

                    Spacer(Modifier.height(22.dp))

                    if (panelName == "Pan & Tilt") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AssistChip(
                                onClick = { startJoystickMode() },
                                label = { Text("Joystick") },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = if (!dragMode && !aiMode) blue else Color.DarkGray,
                                    labelColor = Color.White
                                )
                            )

                            AssistChip(
                                onClick = { startManualDragMode() },
                                label = { Text("Drag") },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = if (dragMode) blue else Color.DarkGray,
                                    labelColor = Color.White
                                )
                            )

                            AssistChip(
                                onClick = { setAiMode(!aiMode) },
                                label = { Text("AI") },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = if (aiMode) green else Color.DarkGray,
                                    labelColor = Color.White
                                )
                            )
                        }

                        Spacer(Modifier.height(16.dp))

                        if (!dragMode && !aiMode) {
                            DpadJoystick(size = 195.dp) { magnitude, angleDeg ->
                                val now = System.currentTimeMillis()
                                if (now - lastJoystickSendMs < 50L) return@DpadJoystick
                                lastJoystickSendMs = now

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
                        } else if (dragMode) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(105.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color(0xFF2A2A2A)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Use video area above for drag control", color = Color.LightGray)
                                }
                                Spacer(Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.clickable { isRecordingPath = !isRecordingPath },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isRecordingPath,
                                        onCheckedChange = { isRecordingPath = it },
                                        colors = CheckboxDefaults.colors(checkedColor = blue)
                                    )
                                    Text(
                                        "Prompt to save drawn patterns",
                                        color = Color.White,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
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
                                Text("AI Cat Mode active", color = green)
                            }
                        }

                        Spacer(Modifier.height(18.dp))

                        Text(
                            if (aiMode) "AI Control Active" else "HTTP Control Ready",
                            color = if (aiMode) green else Color(0xFF62D26F),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        if (showSaveDialog) {
            AlertDialog(
                onDismissRequest = { showSaveDialog = false },
                title = { Text("Save Pattern?") },
                text = {
                    OutlinedTextField(
                        value = patternName,
                        onValueChange = { patternName = it },
                        label = { Text("Pattern Name (e.g. Figure 8)") },
                        singleLine = true
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        if (patternName.isNotBlank() && pendingPoints.isNotEmpty()) {
                            patternStorage.savePattern(
                                SavedPattern(name = patternName, points = pendingPoints)
                            )
                        }

                        showSaveDialog = false
                        patternName = ""
                        pendingPoints = emptyList()
                    }) {
                        Text("Save")
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showSaveDialog = false
                        patternName = ""
                        pendingPoints = emptyList()
                    }) {
                        Text("Don't Save")
                    }
                }
            )
        }
    }
}
