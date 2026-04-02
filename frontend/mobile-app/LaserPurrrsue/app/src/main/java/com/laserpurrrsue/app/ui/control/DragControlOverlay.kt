package com.laserpurrrsue.app.ui.control

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs

@Composable
fun DragControlOverlay(
    enabled: Boolean,
    onMove: (x: Float, y: Float) -> Unit
) {
    var touchPoint by remember { mutableStateOf<Offset?>(null) }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(enabled) {
                detectDragGestures(
                    onDragStart = { offset ->
                        if (!enabled) return@detectDragGestures
                        touchPoint = offset

                        val w = size.width
                        val h = size.height

                        val nx = ((offset.x / w) * 2f - 1f).coerceIn(-1f, 1f)
                        val ny = (1f - (offset.y / h) * 2f).coerceIn(-1f, 1f)

                        onMove(nx, ny)
                    },
                    onDrag = { change, _ ->
                        if (!enabled) return@detectDragGestures
                        change.consume()
                        touchPoint = change.position

                        val w = size.width
                        val h = size.height

                        val nx = ((change.position.x / w) * 2f - 1f).coerceIn(-1f, 1f)
                        val ny = (1f - (change.position.y / h) * 2f).coerceIn(-1f, 1f)

                        val x = if (abs(nx) < 0.05f) 0f else nx
                        val y = if (abs(ny) < 0.05f) 0f else ny

                        onMove(x, y)
                    },
                    onDragEnd = {
                        touchPoint = null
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
            drawCircle(
                color = Color.White.copy(alpha = 0.22f),
                radius = 50f,
                center = point
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.8f),
                radius = 16f,
                center = point
            )
        }
    }
}