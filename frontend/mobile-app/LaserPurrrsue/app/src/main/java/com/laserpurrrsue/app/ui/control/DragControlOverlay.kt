package com.laserpurrrsue.app.ui.control

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun DragControlOverlay(
    enabled: Boolean,
    onMove: (x: Float, y: Float) -> Unit
) {
    // Stores the raw pixel position for drawing the UI circle
    var touchPoint by remember { mutableStateOf<Offset?>(null) }

    // Stores the calculated 0-100 coordinates for the test display
    var displayCoords by remember { mutableStateOf(Pair(0f, 0f)) }

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectDragGestures(
                        onDragStart = { offset ->
                            touchPoint = offset
                            val coords = calculateCoordinates(offset, size.width.toFloat(), size.height.toFloat())
                            displayCoords = coords
                            onMove(coords.first, coords.second)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            touchPoint = change.position
                            val coords = calculateCoordinates(change.position, size.width.toFloat(), size.height.toFloat())
                            displayCoords = coords
                            onMove(coords.first, coords.second)
                        },
                        onDragEnd = {
                            touchPoint = null
                            // Optional: Reset to 0,0 or keep last position?
                            // Usually for lasers, 0,0 at bottom-left is a corner.
                            onMove(0f, 0f)
                        },
                        onDragCancel = {
                            touchPoint = null
                            onMove(0f, 0f)
                        }
                    )
                }
        ) {
            val point = touchPoint
            if (enabled && point != null) {
                // Visual feedback for the user's finger
                drawCircle(
                    color = Color.White.copy(alpha = 0.22f),
                    radius = 50f,
                    center = point
                )
                drawCircle(
                    color = Color.Red.copy(alpha = 0.8f), // Changed to Red for "Laser" feel
                    radius = 16f,
                    center = point
                )
            }
        }

        // --- TEST OVERLAY ---
        if (enabled && touchPoint != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp)
                    .background(Color.Black.copy(alpha = 0.5f))
                    .padding(8.dp)
            ) {
                Text(
                    text = "X: ${"%.1f".format(displayCoords.first)}",
                    color = Color.Green,
                    fontSize = 18.sp
                )
                Text(
                    text = "Y: ${"%.1f".format(displayCoords.second)}",
                    color = Color.Green,
                    fontSize = 18.sp
                )
            }
        }
    }
}

/**
 * Maps raw screen pixels to a 0-100 scale
 * Origin (0,0) is Bottom-Left
 */
private fun calculateCoordinates(offset: Offset, width: Float, height: Float): Pair<Float, Float> {
    val nx = (offset.x / width * 100f).coerceIn(0f, 100f)
    // Flip Y: (Total Height - Current Y) / Total Height
    val ny = ((height - offset.y) / height * 100f).coerceIn(0f, 100f)

    return Pair(nx, ny)
}
