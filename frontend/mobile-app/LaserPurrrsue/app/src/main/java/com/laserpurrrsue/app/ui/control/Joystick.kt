package com.laserpurrrsue.app.ui.control

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.*

/**
 * Simple analog joystick:
 * - outputs normalized x,y in range [-1..1]
 * - (0,0) when released
 */
@Composable
fun Joystick(
    size: Dp = 140.dp,
    knobSizeRatio: Float = 0.42f,
    onMove: (x: Float, y: Float) -> Unit
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .size(size)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { /* no-op */ },
                    onDragEnd = {
                        knobOffset = Offset.Zero
                        onMove(0f, 0f)
                    },
                    onDragCancel = {
                        knobOffset = Offset.Zero
                        onMove(0f, 0f)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()

                        val newOffset = knobOffset + Offset(dragAmount.x, dragAmount.y)

                        // radius = max distance knob can move
                        val radius = (size.toPx() / 2f) * 0.95f
                        val dist = hypot(newOffset.x, newOffset.y)

                        knobOffset = if (dist <= radius) {
                            newOffset
                        } else {
                            val scale = radius / dist
                            Offset(newOffset.x * scale, newOffset.y * scale)
                        }

                        // Normalize [-1..1]
                        val nx = (knobOffset.x / radius).coerceIn(-1f, 1f)
                        val ny = (knobOffset.y / radius).coerceIn(-1f, 1f)

                        // Invert Y so up is + (like many joystick conventions)
                        onMove(nx, -ny)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val center = Offset(size.toPx() / 2f, size.toPx() / 2f)
            val baseR = size.toPx() / 2f

            // Base circle (semi-transparent)
            drawCircle(
                color = androidx.compose.ui.graphics.Color(0x55FFFFFF),
                radius = baseR,
                center = center
            )

            // Inner ring
            drawCircle(
                color = androidx.compose.ui.graphics.Color(0x33FFFFFF),
                radius = baseR * 0.65f,
                center = center
            )

            // Knob
            val knobR = baseR * knobSizeRatio
            drawCircle(
                color = androidx.compose.ui.graphics.Color(0xCCFFFFFF),
                radius = knobR,
                center = center + knobOffset
            )
        }
    }
}
