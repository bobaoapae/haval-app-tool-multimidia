package br.com.redesurftank.havalshisuku.services

import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import java.util.concurrent.ConcurrentHashMap

/**
 * Durable trace of Android Auto's main-screen (D0) link and video focus, read from the
 * LinkCallback [AndroidAutoNavigationMonitor] already registers for navigation.
 *
 * Field 2026-12-04: the D0 map was lost a few times on a trip and nothing durable said why
 * (logcat rolls in minutes, no AA crash in dropbox). These callbacks are rare (link state and
 * focus changes), so each change goes to cluster-diagnostics; a repeat of the same value is
 * skipped.
 */
internal object AndroidAutoLinkTrace {
    // DeviceMirrorConst$DeviceMirrorStatus and $LinkErrorCode, sent as ordinals by the vendor
    // Service (AndroidAutoService$1.onStatusChanged → LinkCallback.onStatusChanged(device, I, I)).
    private val STATUS = arrayOf(
        "INIT", "AVAILABLE", "ACTIVATING", "ACTIVATED", "DEACTIVATING", "DEACTIVATED",
        "CONNECT_FAILED", "SHOW_VIDEO", "AAP_FRX", "AAP_USERSWITCH", "CONNECT_ERROR"
    )
    private val ERROR = arrayOf(
        "NO_ERROR", "UNRECOVERABLE_ERROR", "VIDEO_DATA_TIMEOUT", "USER_SELECT_DISCONNECT",
        "AUTH_CERT_NOT_YET_VALID", "WIFI_START_FAILED", "WIFI_CONNECT_STATUS", "WIFI_DISCONNECT",
        "PING_TIMEOUT", "TCP_CONNECTION_FAILURE", "NOT_SUPPORTED"
    )

    private val lastByEvent = ConcurrentHashMap<String, String>()

    fun statusName(ordinal: Int): String = STATUS.getOrNull(ordinal) ?: "UNKNOWN_$ordinal"

    fun errorName(ordinal: Int): String = ERROR.getOrNull(ordinal) ?: "UNKNOWN_$ordinal"

    /** True when [signature] differs from the last one logged for [event]; remembers it. */
    fun isChange(event: String, signature: String): Boolean =
        lastByEvent.put(event, signature) != signature

    fun linkStatus(status: Int, error: Int, deviceMode: Int?, deviceStatus: Int?) {
        val signature = "$status/$error/$deviceMode/$deviceStatus"
        if (!isChange("aa_link_status", signature)) return
        ClusterPersistentEventLogger.log(
            "aa_link_status",
            mapOf(
                "status" to statusName(status),
                "error" to errorName(error),
                "deviceMode" to deviceMode,
                "deviceStatus" to deviceStatus
            )
        )
    }

    fun value(event: String, key: String, value: Any?) {
        if (!isChange(event, value.toString())) return
        ClusterPersistentEventLogger.log(event, mapOf(key to value))
    }

    /** Binding state of the LinkCallback itself; always logged and resets the dedupe. */
    fun binding(state: String) {
        lastByEvent.clear()
        ClusterPersistentEventLogger.log("aa_link_callback", mapOf("state" to state))
    }
}
