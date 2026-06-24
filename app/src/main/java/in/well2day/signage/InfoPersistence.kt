package `in`.well2day.signage

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Persistent storage of screen information in info.json file.
 * Mirrors PlayerApp InfoStorage.kt.
 * Stores: screenId, screenName, location, heightCalibration, heightCalibrationEnabled,
 *         playlistId, paymentAmount, flowDrawerEnabled, flowDrawerSlotCount, hideScreenId
 */
object InfoPersistence {
    private const val FILE_NAME = "info.json"

    data class ScreenInfo(
        val screenId: String? = null,
        val screenName: String? = null,
        val location: String? = null,
        val heightCalibration: Float? = null,
        val heightCalibrationEnabled: Boolean? = null,
        val playlistId: String? = null,
        val paymentAmount: Double? = null,
        val flowDrawerEnabled: Boolean? = null,
        val flowDrawerSlotCount: Int? = null,
        val hideScreenId: Boolean? = null
    )

    fun saveInfo(context: Context, info: ScreenInfo) {
        runCatching {
            val json = JSONObject().apply {
                info.screenId?.let { put("screenId", it) }
                info.screenName?.let { put("screenName", it) }
                info.location?.let { put("location", it) }
                info.heightCalibration?.let { put("heightCalibration", it.toDouble()) }
                info.heightCalibrationEnabled?.let { put("heightCalibrationEnabled", it) }
                if (!info.playlistId.isNullOrBlank() && info.playlistId != "null") put("playlistId", info.playlistId)
                info.paymentAmount?.let { put("paymentAmount", it) }
                info.flowDrawerEnabled?.let { put("flowDrawerEnabled", it) }
                info.flowDrawerSlotCount?.let { put("flowDrawerSlotCount", it) }
                info.hideScreenId?.let { put("hideScreenId", it) }
            }
            File(context.filesDir, FILE_NAME).writeText(json.toString(2))
            println("DEBUG: InfoPersistence - Saved info.json: $json")
        }.onFailure { println("DEBUG: InfoPersistence - Error saving info.json: ${it.message}") }
    }

    fun loadInfo(context: Context): ScreenInfo? = runCatching {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return null
        val text = file.readText().takeIf { it.isNotBlank() } ?: return null
        val j = JSONObject(text)
        ScreenInfo(
            screenId = j.optString("screenId", "").takeIf { it.isNotBlank() },
            screenName = j.optString("screenName", "").takeIf { it.isNotBlank() },
            location = j.optString("location", "").takeIf { it.isNotBlank() },
            heightCalibration = if (j.has("heightCalibration") && !j.isNull("heightCalibration"))
                j.optDouble("heightCalibration").toFloat() else null,
            heightCalibrationEnabled = if (j.has("heightCalibrationEnabled") && !j.isNull("heightCalibrationEnabled"))
                j.optBoolean("heightCalibrationEnabled", true) else null,
            playlistId = j.optString("playlistId", "").takeIf { it.isNotBlank() },
            paymentAmount = if (j.has("paymentAmount") && !j.isNull("paymentAmount"))
                j.optDouble("paymentAmount").takeIf { !it.isNaN() } else null,
            flowDrawerEnabled = if (j.has("flowDrawerEnabled") && !j.isNull("flowDrawerEnabled"))
                j.optBoolean("flowDrawerEnabled", true) else null,
            flowDrawerSlotCount = if (j.has("flowDrawerSlotCount") && !j.isNull("flowDrawerSlotCount"))
                j.optInt("flowDrawerSlotCount", 2) else null,
            hideScreenId = if (j.has("hideScreenId") && !j.isNull("hideScreenId"))
                j.optBoolean("hideScreenId", false) else null
        )
    }.getOrNull()

    fun updateInfo(context: Context, info: ScreenInfo) {
        val existing = loadInfo(context) ?: ScreenInfo()
        saveInfo(context, ScreenInfo(
            screenId = info.screenId ?: existing.screenId,
            screenName = info.screenName ?: existing.screenName,
            location = info.location ?: existing.location,
            heightCalibration = info.heightCalibration ?: existing.heightCalibration,
            heightCalibrationEnabled = info.heightCalibrationEnabled ?: existing.heightCalibrationEnabled,
            playlistId = info.playlistId ?: existing.playlistId,
            paymentAmount = info.paymentAmount ?: existing.paymentAmount,
            flowDrawerEnabled = info.flowDrawerEnabled ?: existing.flowDrawerEnabled,
            flowDrawerSlotCount = info.flowDrawerSlotCount ?: existing.flowDrawerSlotCount,
            hideScreenId = info.hideScreenId ?: existing.hideScreenId
        ))
    }

    fun exists(context: Context): Boolean = File(context.filesDir, FILE_NAME).exists()

    fun clear(context: Context) {
        runCatching {
            val file = File(context.filesDir, FILE_NAME)
            if (file.exists()) file.delete()
            println("DEBUG: InfoPersistence - Cleared info.json")
        }
    }

    fun getScreenName(context: Context): String? = loadInfo(context)?.screenName
    fun getLocation(context: Context): String? = loadInfo(context)?.location
    fun getHeightCalibration(context: Context): Float? = loadInfo(context)?.heightCalibration
    fun getPlaylistId(context: Context): String? = loadInfo(context)?.playlistId
    fun getPaymentAmount(context: Context): Double? = loadInfo(context)?.paymentAmount
    fun getScreenId(context: Context): String? = loadInfo(context)?.screenId
    fun getHeightCalibrationEnabled(context: Context): Boolean? = loadInfo(context)?.heightCalibrationEnabled
    fun getFlowDrawerEnabled(context: Context): Boolean? = loadInfo(context)?.flowDrawerEnabled
    fun getFlowDrawerSlotCount(context: Context): Int? = loadInfo(context)?.flowDrawerSlotCount
    fun getHideScreenId(context: Context): Boolean? = loadInfo(context)?.hideScreenId
}
