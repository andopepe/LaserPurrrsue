package com.laserpurrrsue.app.ui.control

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.laserpurrrsue.app.device.http.PathPoint
import kotlin.math.abs

@Composable
fun DragControlOverlay(
    enabled: Boolean,
    onPoint: (x: Float, y: Float) -> Unit,
    onPathComplete: (points: List<PathPoint>) -> Unit,
    minPointDelta: Float = 0.01f
) {
    var touchPoint by remember { mutableStateOf<Offset?>(null) }
    var displayCoords by remember { mutableStateOf(PathPoint(0f, 0f)) }
    val pathPoints = remember { mutableStateListOf<PathPoint>() }

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput

                    detectDragGestures(
                        onDragStart = { offset ->
                            touchPoint = offset
                            pathPoints.clear()

                            val point = normalizePointBottomLeft(
                                offset,
                                size.width.toFloat(),
                                size.height.toFloat()
                            )

                            displayCoords = point
                            pathPoints.add(point)

                            // Do NOT move live on touch start.
                            // We only record points now.
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            touchPoint = change.position

                            val point = normalizePointBottomLeft(
                                change.position,
                                size.width.toFloat(),
                                size.height.toFloat()
                            )

                            displayCoords = point

                            val last = pathPoints.lastOrNull()
                            if (last == null || shouldAddPoint(last, point, minPointDelta)) {
                                pathPoints.add(point)
                            }

                            // Do NOT call onPoint() during drag.
                            // Movement should happen only after release,
                            // using the completed path.
                        },
                        onDragEnd = {
                            touchPoint = null

                            if (pathPoints.isNotEmpty()) {
                                onPathComplete(pathPoints.toList())
                            }
                        },
                        onDragCancel = {
                            touchPoint = null
                        }
                    )
                }
        ) {
            val point = touchPoint
            if (enabled && point != null) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.22f),
                    radius = 50f,
                    center = point
                )
                drawCircle(
                    color = Color.Red.copy(alpha = 0.8f),
                    radius = 16f,
                    center = point
                )
            }
        }

        // Debug overlay
        // if (enabled && touchPoint != null) {
        //     Column(
        //         modifier = Modifier
        //             .align(Alignment.TopStart)
        //             .padding(16.dp)
        //             .background(Color.Black.copy(alpha = 0.5f))
        //             .padding(8.dp)
        //     ) {
        //         Text(
        //             text = "X: ${"%.3f".format(displayCoords.x)}",
        //             color = Color.Green,
        //             fontSize = 18.sp
        //         )
        //         Text(
        //             text = "Y: ${"%.3f".format(displayCoords.y)}",
        //             color = Color.Green,
        //             fontSize = 18.sp
        //         )
        //         Text(
        //             text = "Points: ${pathPoints.size}",
        //             color = Color.Cyan,
        //             fontSize = 16.sp
        //         )
        //     }
        // }
    }
}

/**
 * Bottom-left origin normalization:
 * (0,0) = bottom-left
 * (1,1) = top-right
 */
private fun normalizePointBottomLeft(
    offset: Offset,
    width: Float,
    height: Float
): PathPoint {
    val x = (offset.x / width).coerceIn(0f, 1f)
    val y = ((height - offset.y) / height).coerceIn(0f, 1f)
    return PathPoint(x = x, y = y)
}

private fun shouldAddPoint(
    last: PathPoint,
    current: PathPoint,
    minDelta: Float
): Boolean {
    return abs(current.x - last.x) >= minDelta ||
        abs(current.y - last.y) >= minDelta
}
