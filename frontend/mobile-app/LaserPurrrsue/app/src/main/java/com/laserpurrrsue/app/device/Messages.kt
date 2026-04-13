package com.laserpurrrsue.app.device.model

import kotlinx.serialization.Serializable

@Serializable
data class Angles(
    val yaw: Double = 0.0,
    val pitch: Double = 0.0,
    val roll: Double = 0.0
)

@Serializable
data class TelemetryMsg(
    val type: String = "telemetry",
    val battery: Double = 1.0,
    val charging: Boolean = false,
    val catDetected: Boolean = false,
    val eyeRisk: Boolean = false,
    val angles: Angles? = null
)

@Serializable
data class LimitsMsg(
    val type: String = "limits",
    val yaw: List<Double> = listOf(-120.0, 120.0),
    val pitch: List<Double> = listOf(-30.0, 45.0),
    val roll: List<Double> = listOf(-15.0, 15.0)
)
