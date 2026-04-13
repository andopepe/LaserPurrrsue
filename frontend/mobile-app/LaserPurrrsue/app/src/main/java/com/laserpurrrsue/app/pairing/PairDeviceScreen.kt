package com.laserpurrrsue.app.pairing

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun PairDeviceScreen(
    modifier: Modifier = Modifier,
    onPaired: (PairedPi) -> Unit = {}
) {
    val context = LocalContext.current
    val store = remember { PiStore(context) }
    val api = remember { PairingApi() }

    var piAddress by rememberSaveable { mutableStateOf("http://192.168.68.84:8081") }
    var pairToken by rememberSaveable { mutableStateOf("") }
    var isPairing by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Enter the Pi address and pairing token.") }

    LaunchedEffect(Unit) {
        val saved = store.load()
        if (saved != null) {
            statusText = "A paired Pi is already saved."
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Pair Device",
            style = MaterialTheme.typography.headlineMedium
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Use the Pi address and one-time pairing token from the Raspberry Pi.",
            style = MaterialTheme.typography.bodyMedium
        )

        Spacer(modifier = Modifier.height(20.dp))

        OutlinedTextField(
            value = piAddress,
            onValueChange = { piAddress = it },
            label = { Text("Pi address") },
            placeholder = { Text("http://192.168.68.84:8081") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = pairToken,
            onValueChange = { pairToken = it },
            label = { Text("Pairing token") },
            placeholder = { Text("Paste token from the Pi") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                if (isPairing) return@Button
                isPairing = true
            },
            enabled = !isPairing && piAddress.isNotBlank() && pairToken.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isPairing) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    modifier = Modifier.height(18.dp)
                )
            } else {
                Text("Pair")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        TextButton(
            onClick = {
                piAddress = "http://192.168.68.84:8081"
                pairToken = ""
                statusText = "Fields reset."
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Clear")
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = statusText,
            style = MaterialTheme.typography.bodyMedium
        )
    }

    if (isPairing) {
        LaunchedEffect(piAddress, pairToken, isPairing) {
            val androidDeviceId = DeviceId.get(context)
            val androidName = "${Build.MANUFACTURER} ${Build.MODEL}".trim()

            val result = runCatching {
                withContext(Dispatchers.IO) {
                    api.pairWithPi(
                        baseUrl = normalizeBaseUrl(piAddress),
                        pairToken = pairToken.trim(),
                        androidDeviceId = androidDeviceId,
                        androidName = androidName.ifBlank { "Android" }
                    )
                }
            }

            result.onSuccess { response ->
                val pairedPi = PairedPi(
                    piId = response.pi_id,
                    localHostname = response.local_hostname,
                    tailscaleHostname = response.tailscale_hostname,
                    localIp = response.local_ip,
                    tailscaleIp = response.tailscale_ip,
                    port = response.port,
                    androidDeviceId = androidDeviceId,
                    deviceToken = response.device_token
                )

                store.save(pairedPi)
                statusText = "Paired successfully with ${response.pi_id}"
                isPairing = false
                onPaired(pairedPi)
            }.onFailure { error ->
                statusText = error.message ?: "Pairing failed"
                isPairing = false
            }
        }
    }
}

private fun normalizeBaseUrl(input: String): String {
    val trimmed = input.trim().removeSuffix("/")
    return when {
        trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
        else -> "http://$trimmed"
    }
}
