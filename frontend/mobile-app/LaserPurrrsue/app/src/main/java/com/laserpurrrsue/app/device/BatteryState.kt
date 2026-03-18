package com.laserpurrrsue.app.device

data class BatteryState(
    val percent: Int? = null,       // null means unknown
    val charging: Boolean? = null   // null means unknown
)
