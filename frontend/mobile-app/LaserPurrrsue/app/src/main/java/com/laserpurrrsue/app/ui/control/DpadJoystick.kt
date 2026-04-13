package com.laserpurrrsue.app.ui.control

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

/**
 * Updated D-pad joystick:
 * - Outputs Polar Coordinates to onMove(radius, angle)
 * - radius: 0.0 to 1.0
 * - angle: 0 to 360 degrees (0° is Right, 90° is Up)
 */
@Composable
fun DpadJoystick(
    size: Dp = 200.dp,
    deadzone: Float = 0.12f,
    onMove: (radius: Float, angle: Float) -> Unit
) {
    val density = LocalDensity.current
    val sizePx = with(density) { size.toPx() }

    var knob by remember { mutableStateOf(Offset.Zero) }

    // State for the test coordinates display
    var currentRadius by remember { mutableStateOf(0f) }
    var currentAngle by remember { mutableStateOf(0f) }

    val outer = Color(0xFF2F2F2F)
    val inner = Color(0xFF454545)
    val knobColor = Color(0xFFEAEAEA)
    val arrowColor = Color(0xFF4FA8FF)
    val divider = Color(0xFF1E1E1E)

    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        // Main Joystick Body
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(outer)
                .pointerInput(sizePx) {
                    detectDragGestures(
                        onDragEnd = {
                            knob = Offset.Zero
                            currentRadius = 0f
                            currentAngle = 0f
                            onMove(0f, 0f)
                        },
                        onDragCancel = {
                            knob = Offset.Zero
                            currentRadius = 0f
                            currentAngle = 0f
                            onMove(0f, 0f)
                        }
                    ) { change, dragAmount ->
                        change.consume()

                        val radiusLimit = (sizePx / 2f) * 0.55f
                        val next = knob + dragAmount
                        val clamped = clampToCircle(next, radiusLimit)
                        knob = clamped

                        // --- POLAR CALCULATIONS ---
                        val r = (hypot(clamped.x, clamped.y) / radiusLimit).coerceIn(0f, 1f)

                        // Invert Y for atan2 because screen Y increases downwards
                        val angleRad = atan2(-clamped.y, clamped.x)
                        var angleDeg = Math.toDegrees(angleRad.toDouble()).toFloat()
                        if (angleDeg < 0) angleDeg += 360f

                        // Apply Deadzone
                        val finalR = if (r < deadzone) 0f else r

                        currentRadius = finalR
                        currentAngle = angleDeg
                        onMove(finalR, angleDeg)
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

            // cross divider lines
            Box(Modifier.fillMaxSize().padding(size * 0.12f)) {
                Box(Modifier.align(Alignment.Center).fillMaxWidth().height(2.dp).background(divider))
                Box(Modifier.align(Alignment.Center).fillMaxHeight().width(2.dp).background(divider))
            }

            // Arrow Buttons (Mapping buttons to Polar)
            IconButton(
                onClick = { onMove(1f, 90f) }, // UP
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp)
            ) {
                Icon(Icons.Filled.KeyboardArrowUp, "Up", tint = arrowColor)
            }

            IconButton(
                onClick = { onMove(1f, 180f) }, // LEFT
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 10.dp)
            ) {
                Icon(Icons.Filled.KeyboardArrowLeft, "Left", tint = arrowColor)
            }

            IconButton(
                onClick = { onMove(1f, 0f) }, // RIGHT
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 10.dp)
            ) {
                Icon(Icons.Filled.KeyboardArrowRight, "Right", tint = arrowColor)
            }

            IconButton(
                onClick = { onMove(1f, 270f) }, // DOWN
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)
            ) {
                Icon(Icons.Filled.KeyboardArrowDown, "Down", tint = arrowColor)
            }

            // Knob
            Box(
                modifier = Modifier
                    .offset { IntOffset(knob.x.roundToInt(), knob.y.roundToInt()) }
                    .size(size * 0.30f)
                    .clip(CircleShape)
                    .background(knobColor)
            )
        }

        // --- TEST COORDINATES OVERLAY ---
        // Displayed slightly above the joystick
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-40).dp)
                .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "R: ${"%.2f".format(currentRadius)}  θ: ${currentAngle.toInt()}°",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun clampToCircle(p: Offset, radius: Float): Offset {
    val d = sqrt(p.x * p.x + p.y * p.y)
    if (d <= radius || d == 0f) return p
    val s = radius / d
    return Offset(p.x * s, p.y * s)
}
