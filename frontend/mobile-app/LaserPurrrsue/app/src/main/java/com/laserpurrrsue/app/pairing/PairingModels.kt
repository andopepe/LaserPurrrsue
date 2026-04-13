package com.laserpurrrsue.app.pairing

data class PairInfoResponse(
    val pi_id: String,
    val local_hostname: String?,
    val tailscale_hostname: String?,
    val local_ip: String?,
    val tailscale_ip: String?,
    val pair_port: Int,
    val pair_token: String,
    val expires_at: String?
)

data class PairRequest(
    val pair_token: String,
    val android_device_id: String,
    val android_name: String
)

data class PairResponse(
    val ok: Boolean,
    val message: String?,
    val pi_id: String,
    val local_hostname: String?,
    val tailscale_hostname: String?,
    val local_ip: String?,
    val tailscale_ip: String?,
    val port: Int,
    val device_token: String
)

data class TrustedResponse(
    val ok: Boolean,
    val trusted: Boolean? = null,
    val pi_id: String? = null,
    val error: String? = null
)

data class PairedPi(
    val piId: String,
    val localHostname: String?,
    val tailscaleHostname: String?,
    val localIp: String?,
    val tailscaleIp: String?,
    val port: Int,
    val androidDeviceId: String,
    val deviceToken: String
)
