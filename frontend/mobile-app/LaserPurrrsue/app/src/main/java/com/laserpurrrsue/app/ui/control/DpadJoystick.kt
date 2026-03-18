package com.laserpurrrsue.app.ui.control

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import kotlin.math.*

/**
 * Tapo-like D-pad joystick:
 * - 4 arrow buttons
 * - drag knob inside circle
 *
 * onMove: x,y in [-1..1] where:
 *   +x = right
 *   +y = up
 */
@Composable
fun DpadJoystick(
    size: Dp = 200.dp,
    deadzone: Float = 0.12f,
    onMove: (x: Float, y: Float) -> Unit
) {
    val density = LocalDensity.current
    val sizePx = with(density) { size.toPx() }

    var knob by remember { mutableStateOf(Offset.Zero) }

    val outer = Color(0xFF2F2F2F)
    val inner = Color(0xFF454545)
    val knobColor = Color(0xFFEAEAEA)
    val arrowColor = Color(0xFF4FA8FF)
    val divider = Color(0xFF1E1E1E)

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(outer)
            .pointerInput(sizePx) {
                detectDragGestures(
                    onDragEnd = {
                        knob = Offset.Zero
                        onMove(0f, 0f)
                    },
                    onDragCancel = {
                        knob = Offset.Zero
                        onMove(0f, 0f)
                    }
                ) { change, dragAmount ->
                    change.consume()

                    val radius = sizePx / 2f
                    val max = radius * 0.55f

                    val next = knob + dragAmount
                    val clamped = clampToCircle(next, max)
                    knob = clamped

                    val rawX = (clamped.x / max).coerceIn(-1f, 1f)
                    val rawY = (clamped.y / max).coerceIn(-1f, 1f)

                    // screen y down -> invert so that dragging up is +y
                    var x = rawX
                    var y = -rawY

                    if (abs(x) < deadzone) x = 0f
                    if (abs(y) < deadzone) y = 0f

                    onMove(x, y)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // inner ring
        Box(
            Modifier
                .fillMaxSize(0.62f)
                .clip(CircleShape)
                .background(inner)
        )

        // cross divider lines (D-pad look)
        Box(
            Modifier
                .fillMaxSize()
                .padding(size * 0.12f)
        ) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(divider)
            )
            Box(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxHeight()
                    .width(2.dp)
                    .background(divider)
            )
        }

// UP
        IconButton(
            onClick = { onMove(0f, 1f) },
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowUp,
                contentDescription = "Up",
                tint = arrowColor
            )
        }

// LEFT
        IconButton(
            onClick = { onMove(-1f, 0f) },
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowLeft,
                contentDescription = "Left",
                tint = arrowColor
            )
        }

// RIGHT
        IconButton(
            onClick = { onMove(1f, 0f) },
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowRight,
                contentDescription = "Right",
                tint = arrowColor
            )
        }

// DOWN
        IconButton(
            onClick = { onMove(0f, -1f) },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = "Down",
                tint = arrowColor
            )
        }

        // knob
        Box(
            modifier = Modifier
                .offset { IntOffset(knob.x.roundToInt(), knob.y.roundToInt()) }
                .size(size * 0.30f)
                .clip(CircleShape)
                .background(knobColor)
        )
    }
}

private fun clampToCircle(p: Offset, radius: Float): Offset {
    val d = sqrt(p.x * p.x + p.y * p.y)
    if (d <= radius || d == 0f) return p
    val s = radius / d
    return Offset(p.x * s, p.y * s)
}