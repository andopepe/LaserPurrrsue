package com.laserpurrrsue.app.ui.link

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun LinkDeviceScreen(
    defaultRtsp: String,
    defaultWs: String,
    onSave: (rtspUrl: String, wsUrl: String) -> Unit,
    onLogout: () -> Unit
) {
    var rtsp by remember { mutableStateOf(defaultRtsp) }
    var ws by remember { mutableStateOf(defaultWs) }

    Scaffold { pad ->
        Column(
            modifier = Modifier
                .padding(pad)
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            RowHeader(
                title = "Pair with your device",
                onLogout = onLogout
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Provide connection info for live video (RTSP) and real-time control (WebSocket). " +
                            "The app will use these endpoints to connect to the Raspberry Pi backend.",
                        style = MaterialTheme.typography.bodyMedium
                    )

                    OutlinedTextField(
                        value = rtsp,
                        onValueChange = { rtsp = it },
                        label = { Text("RTSP URL") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = ws,
                        onValueChange = { ws = it },
                        label = { Text("WebSocket URL") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = { onSave(rtsp.trim(), ws.trim()) },
                        enabled = rtsp.isNotBlank() && ws.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save & Continue")
                    }
                }
            }
        }
    }
}

@Composable
private fun RowHeader(
    title: String,
    onLogout: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("LaserPurrrsue", style = MaterialTheme.typography.headlineSmall)
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            TextButton(onClick = onLogout) {
                Text("Logout")
            }
        }
    }
}
