package `in`.well2day.signage

import io.socket.client.IO
import io.socket.client.Socket
import org.json.JSONObject

/**
 * Socket.IO bridge between the SignageApp and the Well2Day server.
 * Mirrors PlayerApp SocketManager.kt — handles all real-time events:
 *   payment-success, fortune-ready, flow-drawer-images-updated, assets-updated,
 *   screen-config-changed, playlist-content-changed, flow-type-changed, bmi-data-received.
 */
class SocketBridge {
    private var socket: Socket? = null

    fun connect(serverUrl: String, screenId: String, onEvent: (SocketEvent) -> Unit) {
        disconnect()
        val options = IO.Options.builder()
            .setForceNew(true)
            .setReconnection(true)
            .setReconnectionAttempts(10)
            .setReconnectionDelay(1000)
            .setReconnectionDelayMax(5000)
            .setTimeout(20000)
            .build()
        socket = IO.socket(serverUrl, options).apply {
            on(Socket.EVENT_CONNECT) {
                println("[SOCKET] ✅ Connected. Joining room for screen: $screenId")
                onEvent(SocketEvent.Connected)
                emit("player-join", JSONObject().put("screenId", screenId))
            }

            on("room-joined") { args ->
                val payload = args.firstOrNull() as? JSONObject
                println("[SOCKET] ✅ Room joined confirmed. Room: ${payload?.optString("roomName")}")
                onEvent(SocketEvent.Message("Joined screen room"))
            }

            on("flow-type-changed") { args ->
                val payload = args.firstOrNull() as? JSONObject
                val flowType = payload?.optString("flowType")
                println("[SOCKET] Flow type changed: $flowType")
                onEvent(SocketEvent.FlowTypeChanged(flowType))
            }

            on("screen-config-changed") { args ->
                println("[SOCKET] screen-config-changed received")
                onEvent(SocketEvent.Message("Screen config changed"))
            }

            on("playlist-content-changed") { args ->
                println("[SOCKET] playlist-content-changed received")
                onEvent(SocketEvent.Message("Playlist content changed"))
            }

            on("assets-updated") { args ->
                println("[SOCKET] assets-updated received")
                onEvent(SocketEvent.Message("Assets updated"))
            }

            // Mirrors PlayerApp SocketManager — flow-drawer-images-updated triggers content refresh
            on("flow-drawer-images-updated") { args ->
                println("[SOCKET] 🔔 flow-drawer-images-updated received")
                onEvent(SocketEvent.FlowDrawerUpdated)
            }

            on("bmi-data-received") { args ->
                val payload = args.firstOrNull() as? JSONObject
                println("[SOCKET] bmi-data-received: bmiId=${payload?.optString("bmiId")}")
                onEvent(SocketEvent.BmiData(payload?.optString("bmiId"), payload?.optString("webUrl")))
            }

            // Mirrors PlayerApp SocketManager — payment-success triggers fortune flow
            on("payment-success") { args ->
                runCatching {
                    val payload = args.firstOrNull() as? JSONObject
                    println("[SOCKET] 🔔 payment-success received: $payload")
                    if (payload != null) onEvent(SocketEvent.PaymentSuccess(jsonToMap(payload)))
                }.onFailure {
                    println("[SOCKET] ❌ Error processing payment-success: ${it.message}")
                }
            }

            // Mirrors PlayerApp SocketManager — fortune-ready carries fortune result
            on("fortune-ready") { args ->
                runCatching {
                    val payload = args.firstOrNull() as? JSONObject
                    println("[SOCKET] 🔮 fortune-ready received: $payload")
                    if (payload != null) onEvent(SocketEvent.FortuneReady(jsonToMap(payload)))
                }.onFailure {
                    println("[SOCKET] ❌ Error processing fortune-ready: ${it.message}")
                }
            }

            on(Socket.EVENT_DISCONNECT) {
                println("[SOCKET] Disconnected")
                onEvent(SocketEvent.Disconnected)
            }

            on(Socket.EVENT_CONNECT_ERROR) { args ->
                val error = args.getOrNull(0)?.toString() ?: "unknown"
                println("[SOCKET] ❌ Connection error: $error")
            }

            connect()
        }
    }

    fun disconnect() {
        socket?.disconnect()
        socket?.off()
        socket = null
    }

    private fun jsonToMap(json: JSONObject): Map<String, Any> {
        val map = mutableMapOf<String, Any>()
        json.keys().forEach { key ->
            val value = json.get(key)
            map[key] = when (value) {
                is JSONObject -> jsonToMap(value)
                null -> ""
                else -> value
            }
        }
        return map
    }
}

sealed interface SocketEvent {
    data object Connected : SocketEvent
    data object Disconnected : SocketEvent
    /** Mirrors PlayerApp flow-drawer-images-updated event */
    data object FlowDrawerUpdated : SocketEvent
    data class FlowTypeChanged(val flowType: String?) : SocketEvent
    data class Message(val text: String) : SocketEvent
    data class BmiData(val bmiId: String?, val webUrl: String?) : SocketEvent
    /** Mirrors PlayerApp payment-success socket event */
    data class PaymentSuccess(val data: Map<String, Any>) : SocketEvent
    /** Mirrors PlayerApp fortune-ready socket event */
    data class FortuneReady(val data: Map<String, Any>) : SocketEvent
}
