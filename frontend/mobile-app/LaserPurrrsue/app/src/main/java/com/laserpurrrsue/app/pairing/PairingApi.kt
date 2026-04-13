package com.laserpurrrsue.app.pairing

import com.google.gson.Gson
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class PairingApi(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .build(),
    private val gson: Gson = Gson()
) {
    fun getPairInfo(baseUrl: String): PairInfoResponse {
        val normalizedBaseUrl = baseUrl.trim().trimEnd('/')

        val request = Request.Builder()
            .url("$normalizedBaseUrl/pair-info")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()

            if (!response.isSuccessful) {
                error("Pair info failed: HTTP ${response.code} ${response.message} $body")
            }

            return gson.fromJson(body, PairInfoResponse::class.java)
                ?: error("Failed to parse pair info response")
        }
    }

    fun pairWithPi(
        baseUrl: String,
        pairToken: String,
        androidDeviceId: String,
        androidName: String
    ): PairResponse {
        val normalizedBaseUrl = baseUrl.trim().trimEnd('/')

        val requestBody = gson.toJson(
            PairRequest(
                pair_token = pairToken,
                android_device_id = androidDeviceId,
                android_name = androidName
            )
        ).toRequestBody("application/json".toMediaType())

        val request = Request.Builder()
            .url("$normalizedBaseUrl/pair")
            .post(requestBody)
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()

            if (!response.isSuccessful) {
                error("Pairing failed: HTTP ${response.code} ${response.message} $body")
            }

            return gson.fromJson(body, PairResponse::class.java)
                ?: error("Failed to parse pairing response")
        }
    }

    fun checkTrusted(baseUrl: String, pi: PairedPi): TrustedResponse {
        val normalizedBaseUrl = baseUrl.trim().trimEnd('/')

        val request = Request.Builder()
            .url("$normalizedBaseUrl/trusted")
            .get()
            .header("X-Device-Id", pi.androidDeviceId)
            .header("X-Device-Token", pi.deviceToken)
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()

            if (body.isBlank()) {
                return TrustedResponse(
                    ok = false,
                    error = "empty_response"
                )
            }

            return runCatching {
                gson.fromJson(body, TrustedResponse::class.java)
            }.getOrElse {
                TrustedResponse(
                    ok = false,
                    error = "invalid_response"
                )
            }
        }
    }
}
