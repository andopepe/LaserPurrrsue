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
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * PairDeviceScreen no longer owns the PiStore directly.
 * It performs the pairing network handshake and returns the resulting [PairedPi]
 * via [onPaired]. The caller (AppNav) is responsible for saving it under the
 * correct user email.
 *
 * [existingPi] is passed in by AppNav so the screen can show a "already paired"
 * hint without touching storage itself.
 */
@Composable
fun PairDeviceScreen(
    modifier: Modifier = Modifier,
    existingPi: PairedPi? = null,
    onPaired: (PairedPi) -> Unit = {}
) {
    val context = LocalContext.current
    val api = remember { PairingApi() }

    var piAddress by rememberSaveable { mutableStateOf("100.91.162.42:8081") }
    var isPairing by remember { mutableStateOf(false) }
    var statusText by remember {
        mutableStateOf(
            if (existingPi != null)
                "A paired Pi is already saved (${existingPi.piId}). You can re-pair below."
            else
                "Enter the Pi address. The app will fetch pairing info automatically."
        )
    }

    Scaffold { pad ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(pad)
                .padding(20.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Pair Device",
                style = MaterialTheme.typography.headlineMedium
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Enter the Pi address. The app will fetch the pairing token automatically.",
                style = MaterialTheme.typography.bodyMedium
            )

            Spacer(modifier = Modifier.height(20.dp))

            OutlinedTextField(
                value = piAddress,
                onValueChange = { piAddress = it },
                label = { Text("Pi address") },
                placeholder = { Text("100.91.162.42:8081") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    if (!isPairing) isPairing = true
                },
                enabled = !isPairing && piAddress.isNotBlank(),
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
                    piAddress = ""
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
    }

    if (isPairing) {
        LaunchedEffect(piAddress, isPairing) {
            val androidDeviceId = DeviceId.get(context)
            val androidName = "${Build.MANUFACTURER} ${Build.MODEL}".trim()

            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val baseUrl = normalizeBaseUrl(piAddress)

                    statusText = "Fetching pairing info..."
                    val pairInfo = api.getPairInfo(baseUrl)

                    statusText = "Pairing with ${pairInfo.pi_id}..."
                    api.pairWithPi(
                        baseUrl = baseUrl,
                        pairToken = pairInfo.pair_token,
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

                // Do NOT save here — the caller (AppNav) saves under the right user email.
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
