package com.laserpurrrsue.app.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.laserpurrrsue.app.DeviceLink
import kotlin.math.roundToInt

@Composable
fun HomeDashboardScreen(
    rtspUrl: String,
    wsUrl: String,
    deviceLink: DeviceLink,
    onOpenControl: () -> Unit,
    onEditDevice: () -> Unit,
    onLogout: () -> Unit
) {
    val batteryPercent = (deviceLink.battery.coerceIn(0.0, 1.0) * 100.0).roundToInt()
    val isReady = rtspUrl.isNotBlank() && wsUrl.isNotBlank()
    val connectionLabel = if (deviceLink.connected) "Connected" else "Disconnected"

    // auto-connect when arriving to Home
    LaunchedEffect(wsUrl) {
        if (!deviceLink.connected) deviceLink.connect(wsUrl)
    }

    Scaffold { pad ->
        Column(
            modifier = Modifier
                .padding(pad)
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("LaserPurrrsue", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Dashboard",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                TextButton(onClick = onLogout) {
                    Text("Logout")
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Device Status", style = MaterialTheme.typography.titleMedium)

                        Text("Connection: $connectionLabel (${deviceLink.statusText})")
                        Text(
                            "Battery: $batteryPercent% ${if (deviceLink.charging) "• Charging" else ""}"
                        )
                        Text("Cat Detected: ${deviceLink.catDetected}")
                        Text("Eye Risk: ${deviceLink.eyeRisk}")
                    }
                }

                Card {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Connection & Media", style = MaterialTheme.typography.titleMedium)

                        Text("RTSP: ${if (rtspUrl.isBlank()) "-" else rtspUrl}", style = MaterialTheme.typography.bodySmall)
                        Text("WS: ${if (wsUrl.isBlank()) "-" else wsUrl}", style = MaterialTheme.typography.bodySmall)

                        Spacer(Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val reconnectEnabled = !deviceLink.connected && wsUrl.isNotBlank()
                            Button(
                                onClick = { deviceLink.connect(wsUrl) },
                                enabled = reconnectEnabled,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (reconnectEnabled) "Reconnect" else "Connected")
                            }

                            OutlinedButton(
                                onClick = onEditDevice,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Edit Device")
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onOpenControl,
                enabled = isReady,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Open Live Control")
            }
        }
    }
}