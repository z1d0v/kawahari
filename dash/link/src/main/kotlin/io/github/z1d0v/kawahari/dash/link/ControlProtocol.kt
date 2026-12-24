package io.github.z1d0v.kawahari.dash.link

import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/**
 * Pure Kotlin state machine for Bosch mySPIN v3 Bluetooth RFCOMM control negotiation
 * between the phone and the Kawasaki H2 SX SE dash.
 *
 * Wire format: one JSON object per line (UTF-8, '\n'):
 *   {"id":"<uuid>","type":"<messageType>","payload":{...}}
 * Responses echo the request's "id". The phone ALWAYS speaks first after RFCOMM accept:
 *   1. phoneDetectRequest (version "3", no payload) -> iviDetectResponse
 *   2. phoneInitRequest -> iviInitResponse (version 3, customerID, P2P + PBC|PIN)
 *   3. phoneWlanStateNotification(READY) + phoneWlanStateRequest -> iviWlanStateResponse(READY)
 *   4. phoneWlanP2P{Pbc|Pin}ConnectionRequest -> iviWlanP2P...Response {deviceName (, pin)}
 *   5. Phone joins Wi-Fi Direct group -> phoneWlanStateNotification(CONNECTED)
 */
class ControlProtocol(
    private val sendLine: (String) -> Unit,
    private val host: Host,
    regionCode: String = Locale.getDefault().country,
) {
    interface Host {
        fun p2pDeviceName(): String
        fun wifiEnabled(): Boolean
        fun joinWifi(peerName: String, pin: String?)
        fun onControlEnded(reason: String)
        fun onWlanAsked(phoneWifiOn: Boolean) {}
        fun log(msg: String)
    }

    enum class Step { DETECT, INIT, WLAN_STATE, WLAN_REQUEST, JOINING, CONNECTED, ENDED }

    private val region: String = regionCode.ifBlank { "DE" }.uppercase(Locale.ROOT)
    var step: Step = Step.DETECT
        private set
    private var pendingId: String? = null
    private var usePin: Boolean = false
    private var peerName: String? = null
    private var phoneWlan: String = WLAN_DISABLED

    val isInitialized: Boolean
        get() = step.ordinal >= Step.WLAN_STATE.ordinal && step != Step.ENDED

    val isEnded: Boolean
        get() = step == Step.ENDED

    /** Call immediately once the dash opens the RFCOMM socket: phone speaks first. */
    fun start() {
        step = Step.DETECT
        val id = newId()
        pendingId = id
        val obj = JSONObject().apply {
            put("version", VERSION.toString())
            put("id", id)
            put("type", "phoneDetectRequest")
        }
        host.log("BT -> phoneDetectRequest (v$VERSION)")
        sendLine(obj.toString())
    }

    fun onLine(line: String?) {
        if (step == Step.ENDED || line.isNullOrBlank()) return
        val obj = runCatching { JSONObject(line) }.getOrElse {
            host.log("BT <- non-JSON: ${line.take(80)}")
            return
        }
        val type = obj.optString("type", "")
        val id = obj.optString("id", "")
        val payload = obj.optJSONObject("payload") ?: JSONObject()
        host.log("BT <- $type")

        when (type) {
            "iviDetectResponse" -> {
                if (id != pendingId || step != Step.DETECT) return
                if (obj.has("version")) {
                    host.log("Dash uses legacy setup v2 (unsupported)")
                    end(ERR_UNSUPPORTED_VERSION, "Dash uses unsupported v2 setup")
                    return
                }
                step = Step.INIT
                val nextId = newId()
                pendingId = nextId
                val initPayload = JSONObject().apply {
                    put("regionCode", region)
                    put("version", VERSION)
                    put("phoneOS", "Android")
                }
                send(nextId, "phoneInitRequest", initPayload)
            }

            "iviInitResponse" -> {
                if (id != pendingId || step != Step.INIT) return
                val v = payload.optInt("version", -1)
                val customer = payload.optString("customerID", "")
                val conn = payload.optString("connectionType", "")
                val auth = payload.optString("authenticationType", "")
                host.log("Dash v$v · customer=$customer · $conn/$auth")
                if (v != VERSION) {
                    end(ERR_UNSUPPORTED_VERSION, "Dash setup version $v")
                    return
                }
                if (customer.isEmpty()) {
                    end(ERR_INIT_FAILED, "Missing customerID")
                    return
                }
                if (conn != "P2P" || (auth != "PBC" && auth != "PIN")) {
                    end(ERR_INIT_FAILED, "Unsupported connection $conn/$auth")
                    return
                }
                usePin = (auth == "PIN")
                askWlanState()
            }

            "iviWlanStateResponse" -> {
                if (id != pendingId) return
                handleDashWlanState(payload.optString("iviWlanState", ""))
            }

            "iviWlanStateNotification" -> {
                handleDashWlanState(payload.optString("iviWlanState", ""))
            }

            "iviWlanStateRequest" -> {
                val reply = JSONObject().apply { put("phoneWlanState", phoneWlan) }
                send(id, "phoneWlanStateResponse", reply)
            }

            "iviWlanP2PPbcConnectionResponse", "iviWlanP2PPinConnectionResponse" -> {
                if (id != pendingId || step != Step.WLAN_REQUEST) return
                val name = payload.optString("deviceName", "")
                val pinValue = if (usePin) payload.optString("pin", "") else null
                if (name.isEmpty() || (usePin && pinValue.isNullOrEmpty())) {
                    sendError(ERR_INTERNAL)
                    askWlanState()
                    return
                }
                peerName = name
                step = Step.JOINING
                host.joinWifi(name, pinValue)
            }

            "iviWlanAPConnectionResponse" -> {
                sendError(ERR_INTERNAL)
            }

            "iviErrorNotification" -> {
                val err = payload.optString("iviError", "UNKNOWN")
                host.log("Dash error: $err")
                if (err == "NOT_CONNECTED") return
                end(ERR_CLOSE, "Dash error $err")
            }

            "iviUnknownTypeNotification" -> {
                host.log("Dash didn't recognize ${payload.optString("unknownType")}")
            }

            else -> {
                val reply = JSONObject().apply { put("unknownType", type) }
                send(newId(), "phoneUnknownTypeNotification", reply)
            }
        }
    }

    fun onWifiJoined() {
        if (step == Step.ENDED) return
        step = Step.CONNECTED
        phoneWlan = WLAN_CONNECTED
        notifyWlan(WLAN_CONNECTED)
    }

    fun onWifiFailed(error: String) {
        if (step == Step.ENDED) return
        sendError(error)
        askWlanState()
    }

    fun onWifiLost() {
        if (step != Step.CONNECTED) return
        sendError(ERR_INTERNAL)
        askWlanState()
    }

    fun onInitTimeout() {
        if (!isInitialized && step != Step.ENDED) {
            end(ERR_INIT_FAILED, "BT setup timed out")
        }
    }

    fun onWlanTimeout() {
        when (step) {
            Step.WLAN_STATE, Step.WLAN_REQUEST -> askWlanState()
            Step.JOINING -> onWifiFailed(ERR_TIMEOUT)
            else -> Unit
        }
    }

    fun close() {
        if (step == Step.ENDED) return
        sendError(ERR_CLOSE)
        step = Step.ENDED
    }

    private fun handleDashWlanState(state: String) {
        if (step == Step.WLAN_STATE && state == WLAN_READY) {
            requestConnection()
        } else {
            host.log("Dash Wi-Fi state: $state")
        }
    }

    private fun askWlanState() {
        val wifiOn = host.wifiEnabled()
        phoneWlan = if (wifiOn) WLAN_READY else WLAN_DISABLED
        notifyWlan(phoneWlan)
        step = Step.WLAN_STATE
        val nextId = newId()
        pendingId = nextId
        send(nextId, "phoneWlanStateRequest", JSONObject())
        host.onWlanAsked(wifiOn)
    }

    private fun requestConnection() {
        step = Step.WLAN_REQUEST
        val nextId = newId()
        pendingId = nextId
        val payload = JSONObject()
        if (usePin) {
            send(nextId, "phoneWlanP2PPinConnectionRequest", payload)
        } else {
            payload.put("deviceName", host.p2pDeviceName())
            send(nextId, "phoneWlanP2PPbcConnectionRequest", payload)
        }
    }

    private fun notifyWlan(state: String) {
        send(newId(), "phoneWlanStateNotification", JSONObject().apply {
            put("phoneWlanState", state)
        })
    }

    private fun sendError(err: String) {
        send(newId(), "phoneErrorNotification", JSONObject().apply {
            put("phoneError", err)
        })
    }

    private fun end(error: String, reason: String) {
        if (step == Step.ENDED) return
        sendError(error)
        if (error != ERR_CLOSE) sendError(ERR_CLOSE)
        step = Step.ENDED
        host.onControlEnded(reason)
    }

    private fun send(id: String, type: String, payload: JSONObject) {
        val obj = JSONObject().apply {
            put("id", id)
            put("type", type)
            put("payload", payload)
        }
        host.log("BT -> $type")
        sendLine(obj.toString())
    }

    private fun newId(): String = UUID.randomUUID().toString()

    companion object {
        const val VERSION = 3
        const val WLAN_DISABLED = "DISABLED"
        const val WLAN_READY = "READY"
        const val WLAN_CONNECTED = "CONNECTED"

        const val ERR_INIT_FAILED = "INIT_FAILED"
        const val ERR_UNSUPPORTED_VERSION = "UNSUPPORTED_VERSION"
        const val ERR_CLOSE = "CLOSE"
        const val ERR_WRONG_WLAN = "WRONG_WLAN"
        const val ERR_UNAUTHORISED = "UNAUTHORISED"
        const val ERR_INTERNAL = "INTERNAL"
        const val ERR_TIMEOUT = "TIMEOUT"
    }
}
