package in.well2day.signage

import io.socket.client.IO
import io.socket.client.Socket
import org.json.JSONObject

class SocketBridge {
    private var socket: Socket? = null

    fun connect(serverUrl: String, screenId: String, onEvent: (SocketEvent) -> Unit) {
        disconnect()
        val options = IO.Options.builder()
            .setForceNew(true)
            .setReconnection(true)
            .build()
        socket = IO.socket(serverUrl, options).apply {
            on(Socket.EVENT_CONNECT) {
                onEvent(SocketEvent.Connected)
                emit("player-join", JSONObject().put("screenId", screenId))
            }
            on("room-joined") {
                onEvent(SocketEvent.Message("Joined screen room"))
            }
            on("flow-type-changed") { args ->
                val payload = args.firstOrNull() as? JSONObject
                onEvent(SocketEvent.FlowTypeChanged(payload?.optString("flowType")))
            }
            on("screen-config-changed") {
                onEvent(SocketEvent.Message("Screen config changed"))
            }
            on("playlist-content-changed") {
                onEvent(SocketEvent.Message("Playlist content changed"))
            }
            on("assets-updated") {
                onEvent(SocketEvent.Message("Assets updated"))
            }
            on("bmi-data-received") { args ->
                val payload = args.firstOrNull() as? JSONObject
                onEvent(SocketEvent.BmiData(payload?.optString("bmiId"), payload?.optString("webUrl")))
            }
            on(Socket.EVENT_DISCONNECT) {
                onEvent(SocketEvent.Disconnected)
            }
            connect()
        }
    }

    fun disconnect() {
        socket?.disconnect()
        socket?.off()
        socket = null
    }
}

sealed interface SocketEvent {
    data object Connected : SocketEvent
    data object Disconnected : SocketEvent
    data class FlowTypeChanged(val flowType: String?) : SocketEvent
    data class Message(val text: String) : SocketEvent
    data class BmiData(val bmiId: String?, val webUrl: String?) : SocketEvent
}
