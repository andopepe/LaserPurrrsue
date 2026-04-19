package com.laserpurrrsue.app.ui.control

import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Composable
fun DpadJoystick(
    size: Dp = 200.dp,
    deadzone: Float = 0.12f,
    showDebugOverlay: Boolean = false,
    onMove: (magnitude: Float, angleDeg: Float) -> Unit
) {
    val density = LocalDensity.current
    val sizePx = with(density) { size.toPx() }

    var knob by remember { mutableStateOf(Offset.Zero) }
    var currentMagnitude by remember { mutableFloatStateOf(0f) }
    var currentAngleDeg by remember { mutableFloatStateOf(0f) }

    val outer = Color(0xFF2F2F2F)
    val inner = Color(0xFF454545)
    val knobColor = Color(0xFFEAEAEA)
    val arrowColor = Color(0xFF4FA8FF)
    val divider = Color(0xFF1E1E1E)


    Box(
        modifier = Modifier
            .size(size)
            .aspectRatio(1f),
        contentAlignment = Alignment.Center
    ) {


        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(outer)
                .pointerInput(sizePx, deadzone) {
                    detectDragGestures(
                        onDragEnd = {
                            knob = Offset.Zero
                            currentMagnitude = 0f
                            currentAngleDeg = 0f
                            onMove(0f, 0f)
                        },
                        onDragCancel = {
                            knob = Offset.Zero
                            currentMagnitude = 0f
                            currentAngleDeg = 0f
                            onMove(0f, 0f)
                        }
                    ) { change, dragAmount ->
                        change.consume()

                        val radiusLimit = (sizePx / 2f) * 0.55f
                        val next = knob + dragAmount
                        val clamped = clampToCircle(next, radiusLimit)
                        knob = clamped

                        val rawMagnitude =
                            (hypot(clamped.x, clamped.y) / radiusLimit).coerceIn(0f, 1f)

                        val angleRad = atan2(clamped.y, clamped.x)
                        var angleDeg = Math.toDegrees(angleRad.toDouble()).toFloat()
                        if (angleDeg < 0f) angleDeg += 360f

                        val finalMagnitude = if (rawMagnitude < deadzone) 0f else rawMagnitude

                        currentMagnitude = finalMagnitude
                        currentAngleDeg = angleDeg
                        onMove(finalMagnitude, angleDeg)
                    }
                },
            contentAlignment = Alignment.Center
        ) {

            Box(
                modifier = Modifier
                    .fillMaxSize(0.62f)
                    .clip(CircleShape)
                    .background(inner)
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(size * 0.12f)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .size(height = 1.dp, width = Dp.Unspecified)
                        .background(divider)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxHeight()
                        .size(width = 1.dp, height = Dp.Unspecified)
                        .background(divider)
                )
            }

            IconButton(
                onClick = {
                    currentMagnitude = 1f
                    currentAngleDeg = 90f
                    onMove(1f, 90f)
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
            ) {
                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Up", tint = arrowColor)
            }

            IconButton(
                onClick = {
                    currentMagnitude = 1f
                    currentAngleDeg = 180f
                    onMove(1f, 180f)
                },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Left", tint = arrowColor)
            }

            IconButton(
                onClick = {
                    currentMagnitude = 1f
                    currentAngleDeg = 0f
                    onMove(1f, 0f)
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Right", tint = arrowColor)
            }

            IconButton(
                onClick = {
                    currentMagnitude = 1f
                    currentAngleDeg = 270f
                    onMove(1f, 270f)
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
            ) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Down", tint = arrowColor)
            }

            Box(
                modifier = Modifier
                    .offset { IntOffset(knob.x.roundToInt(), knob.y.roundToInt()) }
                    .size(size * 0.30f)
                    .clip(CircleShape)
                    .background(knobColor)
            )
        }

        // if (showDebugOverlay) {
        //     Column(
        //         modifier = Modifier
        //             .align(Alignment.TopCenter)
        //             .offset(y = (-40).dp)
        //             .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
        //             .padding(horizontal = 12.dp, vertical = 4.dp),
        //         horizontalAlignment = Alignment.CenterHorizontally
        //     ) {
        //         Text(
        //             text = "M: ${"%.2f".format(currentMagnitude)}  θ: ${currentAngleDeg.toInt()}°",
        //             color = Color.White,
        //             fontSize = 14.sp,
        //             fontWeight = FontWeight.Bold
        //         )
        //     }
        // }
    }
}

private fun clampToCircle(point: Offset, radius: Float): Offset {
    val distance = sqrt(point.x * point.x + point.y * point.y)
    if (distance <= radius || distance == 0f) return point
    val scale = radius / distance
    return Offset(point.x * scale, point.y * scale)
}
