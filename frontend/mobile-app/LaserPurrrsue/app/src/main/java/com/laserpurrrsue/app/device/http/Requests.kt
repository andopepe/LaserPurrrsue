package com.laserpurrrsue.app.device.http

data class JoystickRequest(
    val angleDeg: Float,
    val magnitude: Float
)

data class AimRequest(
    val x: Float,
    val y: Float,
    val speed: Float
)

data class PathPoint(
    val x: Float,
    val y: Float
)

data class PathRequest(
    val points: List<PathPoint>,
    val speed: Float
)

data class LaserRequest(
    val on: Boolean
)

data class SimpleOkResponse(
    val ok: Boolean,
    val error: String? = null
)

data class LaserResponse(
    val ok: Boolean,
    val laser_on: Boolean,
    val error: String? = null
)

data class AiModeResponse(
    val ok: Boolean,
    val ai_enabled: Boolean,
    val running: Boolean? = null,
    val vision_ready: Boolean? = null,
    val error: String? = null
)

data class RecordResponse(
    val ok: Boolean,
    val recording: Boolean,
    val error: String? = null
)
