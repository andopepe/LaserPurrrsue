package com.laserpurrrsue.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.laserpurrrsue.app.pairing.PairedPi

@Composable
fun HomeDashboardScreen(
    pairedPi: PairedPi?,
    onOpenControl: () -> Unit,
    onEditDevice: () -> Unit,
    onLogout: () -> Unit
) {
    val isReady = pairedPi != null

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
                    Text("Dashboard", style = MaterialTheme.typography.titleMedium)
                }

                TextButton(onClick = onLogout) {
                    Text("Logout")
                }
            }

            Card {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Paired Device", style = MaterialTheme.typography.titleMedium)

                    if (pairedPi == null) {
                        Text("No Pi is currently paired.")
                    } else {
                        Text("Pi ID: ${pairedPi.piId}")
                        Text(
                            "Local IP: ${pairedPi.localIp?.takeIf { it.isNotBlank() } ?: "-"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "Local Hostname: ${pairedPi.localHostname?.takeIf { it.isNotBlank() } ?: "-"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "Tailscale IP: ${pairedPi.tailscaleIp?.takeIf { it.isNotBlank() } ?: "-"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "Tailscale Hostname: ${pairedPi.tailscaleHostname?.takeIf { it.isNotBlank() } ?: "-"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "Port: ${pairedPi.port}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            Card {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Actions", style = MaterialTheme.typography.titleMedium)

                    Text(
                        if (isReady) {
                            "This phone is paired and ready to try connecting."
                        } else {
                            "Pair a Raspberry Pi before opening live control."
                        }
                    )

                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onEditDevice,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isReady) "Re-pair Device" else "Pair Device")
                        }

                        Button(
                            onClick = onOpenControl,
                            enabled = isReady,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Open Live Control")
                        }
                    }
                }
            }
        }
    }
}
