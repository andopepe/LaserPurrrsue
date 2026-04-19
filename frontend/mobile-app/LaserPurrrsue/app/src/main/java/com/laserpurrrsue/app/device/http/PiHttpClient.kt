package com.laserpurrrsue.app.device.http

import com.google.gson.Gson
import com.laserpurrrsue.app.pairing.PairedPi
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class PiHttpClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build(),
    private val gson: Gson = Gson()
) {
    fun joystick(baseUrl: String, pi: PairedPi, request: JoystickRequest): SimpleOkResponse {
        return postJson(
            url = "${baseUrl.trimEnd('/')}/control/joystick",
            pi = pi,
            payload = request,
            responseClass = SimpleOkResponse::class.java
        )
    }

    fun aim(baseUrl: String, pi: PairedPi, request: AimRequest): SimpleOkResponse {
        return postJson(
            url = "${baseUrl.trimEnd('/')}/control/aim",
            pi = pi,
            payload = request,
            responseClass = SimpleOkResponse::class.java
        )
    }

    fun path(baseUrl: String, pi: PairedPi, request: PathRequest): SimpleOkResponse {
        return postJson(
            url = "${baseUrl.trimEnd('/')}/control/path",
            pi = pi,
            payload = request,
            responseClass = SimpleOkResponse::class.java
        )
    }

    fun laser(baseUrl: String, pi: PairedPi, on: Boolean): LaserResponse {
        return postJson(
            url = "${baseUrl.trimEnd('/')}/control/laser",
            pi = pi,
            payload = LaserRequest(on),
            responseClass = LaserResponse::class.java
        )
    }

    fun getLaserStatus(baseUrl: String, pi: PairedPi): LaserResponse {
        return getJson(
            url = "${baseUrl.trimEnd('/')}/control/laser",
            pi = pi,
            responseClass = LaserResponse::class.java
        )
    }

    fun setAiMode(baseUrl: String, pi: PairedPi, enabled: Boolean): AiModeResponse {
        return postJson(
            url = "${baseUrl.trimEnd('/')}/control/ai/enabled",
            pi = pi,
            payload = mapOf("enabled" to enabled),
            responseClass = AiModeResponse::class.java
        )
    }

    fun getAiModeStatus(baseUrl: String, pi: PairedPi): AiModeResponse {
        return getJson(
            url = "${baseUrl.trimEnd('/')}/control/ai/status",
            pi = pi,
            responseClass = AiModeResponse::class.java
        )
    }

    fun startRecording(baseUrl: String, pi: PairedPi): RecordResponse {
        return postJson(
            url = "${baseUrl.trimEnd('/')}/control/record/start",
            pi = pi,
            payload = emptyMap<String, String>(),
            responseClass = RecordResponse::class.java
        )
    }

    fun stopRecording(baseUrl: String, pi: PairedPi): RecordResponse {
        return postJson(
            url = "${baseUrl.trimEnd('/')}/control/record/stop",
            pi = pi,
            payload = emptyMap<String, String>(),
            responseClass = RecordResponse::class.java
        )
    }

    fun snapshot(baseUrl: String, pi: PairedPi): ByteArray {
        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/control/snapshot")
            .post(ByteArray(0).toRequestBody(null))
            .header("X-Device-Id", pi.androidDeviceId)
            .header("X-Device-Token", pi.deviceToken)
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("Snapshot failed: HTTP ${response.code} ${response.message}")
            }
            return response.body?.bytes() ?: error("Empty snapshot response")
        }
    }

    private fun <T> postJson(
        url: String,
        pi: PairedPi,
        payload: Any,
        responseClass: Class<T>
    ): T {
        val body = gson.toJson(payload)
            .toRequestBody("application/json".toMediaType())

        val request = Request.Builder()
            .url(url)
            .post(body)
            .header("X-Device-Id", pi.androidDeviceId)
            .header("X-Device-Token", pi.deviceToken)
            .build()

        client.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()

            if (!response.isSuccessful) {
                error("Request failed: HTTP ${response.code} ${response.message} $responseBody")
            }

            return gson.fromJson(responseBody, responseClass)
                ?: error("Failed to parse response from $url")
        }
    }

    private fun <T> getJson(
        url: String,
        pi: PairedPi,
        responseClass: Class<T>
    ): T {
        val request = Request.Builder()
            .url(url)
            .get()
            .header("X-Device-Id", pi.androidDeviceId)
            .header("X-Device-Token", pi.deviceToken)
            .build()

        client.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()

            if (!response.isSuccessful) {
                error("Request failed: HTTP ${response.code} ${response.message} $responseBody")
            }

            return gson.fromJson(responseBody, responseClass)
                ?: error("Failed to parse response from $url")
        }
    }
}
