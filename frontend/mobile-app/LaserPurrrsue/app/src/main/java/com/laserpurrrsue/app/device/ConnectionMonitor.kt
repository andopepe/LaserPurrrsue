package com.laserpurrrsue.app.device

import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

data class WsStatus(
    val connected: Boolean,
    val message: String
)

/**
 * Converts OkHttp WebSocket callbacks into a Flow safely.
 */
fun wsStatusFlow(wsUrl: String): Flow<WsStatus> = callbackFlow {
    if (wsUrl.isBlank()) {
        trySend(WsStatus(false, "WS URL not set"))
        close()
        return@callbackFlow
    }

    trySend(WsStatus(false, "Connecting..."))

    val client = OkHttpClient()
    val request = Request.Builder().url(wsUrl).build()

    val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            trySend(WsStatus(true, "Connected"))
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            trySend(WsStatus(false, "Disconnected"))
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            trySend(WsStatus(false, "Closed"))
        }
    }

    val socket = client.newWebSocket(request, listener)

    awaitClose {
        // close socket when screen leaves
        socket.close(1000, "leaving")
        client.dispatcher.executorService.shutdown()
    }
}
