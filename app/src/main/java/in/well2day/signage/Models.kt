package `in`.well2day.signage

import kotlinx.serialization.Serializable

enum class PlayerMode(val label: String, val apiValue: String) {
    F1("F1", "f1"),
    F2("F2", "f2"),
    PLAYER("Player", "player");

    companion object {
        fun fromFlowType(flowType: String?): PlayerMode = when (flowType?.trim()?.lowercase()) {
            "f1" -> F1
            "f2" -> F2
            else -> PLAYER
        }
    }
}

/**
 * Device hardware information collected on startup and sent with every registration.
 * Mirrors PlayerApp f3/MainActivity.kt DeviceInfo data class.
 */
data class DeviceInfo(
    val deviceName: String,
    val screenWidth: Int,
    val screenHeight: Int,
    val ipAddress: String?,
    val location: String,
    val osVersion: String,
    val appVersionCode: String?
)

@Serializable
data class RegisterPlayerRequest(
    val screenId: String,
    val appVersion: String,
    val flowType: String? = null,
    val deviceName: String? = null,
    val screenWidth: Int? = null,
    val screenHeight: Int? = null,
    val ipAddress: String? = null,
    val location: String? = null,
    val osVersion: String? = null,
    val appVersionCode: String? = null
)

@Serializable
data class PlayerEnvelope(
    val ok: Boolean = false,
    val player: PlayerDto? = null
)

@Serializable
data class PlayerDto(
    val screenId: String,
    val appVersion: String? = null,
    val flowType: String? = null,
    val deviceName: String? = null,
    val screenWidth: Int? = null,
    val screenHeight: Int? = null,
    val location: String? = null,
    val osVersion: String? = null,
    val appVersionCode: String? = null,
    val heightCalibration: Double? = null,
    val heightCalibrationEnabled: Boolean? = null,
    val paymentAmount: Double? = null,
    val flowDrawerEnabled: Boolean? = null,
    val flowDrawerSlotCount: Int? = null,
    val flowDrawerSlots: List<String?> = emptyList(),
    val hideScreenId: Boolean? = null,
    val hideAppMargin: Boolean? = null,
    val isActive: Boolean? = null,
    val isEnabled: Boolean? = null,
    val playlistId: String? = null,
    val logoUrl: String? = null,
    val smsEnabled: Boolean? = null,
    val smsLimitPerScreen: Int? = null,
    val smsSentCount: Int? = null,
    val whatsappEnabled: Boolean? = null,
    val whatsappLimitPerScreen: Int? = null,
    val whatsappSentCount: Int? = null
)

@Serializable
data class BmiCreateRequest(
    val heightCm: Double,
    val weightKg: Double,
    val screenId: String,
    val appVersion: String,
    val deviceId: String? = null
)

@Serializable
data class BmiCreateResponse(
    val ok: Boolean = false,
    val bmiId: String? = null,
    val webUrl: String? = null
)

@Serializable
data class PlaybackAssetDto(
    val asset_url: String,
    val slot_number: Int = 1,
    val duration: Int = 10,
    val start_date: String? = null,
    val end_date: String? = null
)

@Serializable
data class CachedPlaybackAsset(
    val remoteUrl: String,
    val localPath: String,
    val slotNumber: Int,
    val durationSeconds: Int
)

@Serializable
data class CacheSnapshot(
    val player: PlayerDto? = null,
    val assets: List<CachedPlaybackAsset> = emptyList(),
    val lastSyncEpochMillis: Long = 0L
)

data class DevicePrefs(
    val serverUrl: String = BuildConfig.DEFAULT_SERVER_URL,
    val screenId: String = "",
    val deviceName: String = "Well2Day Android Player"
)

data class MeasurementDraft(
    val weightKg: Double = 72.4,
    val heightCm: Double = 171.0
)

data class SessionState(
    val bmiId: String,
    val webUrl: String,
    val latestEvent: String? = null
)

enum class AssetKind { IMAGE, VIDEO, OTHER }

data class PlaybackAsset(
    val remoteUrl: String,
    val localPath: String,
    val slotNumber: Int,
    val durationSeconds: Int
) {
    val assetKind: AssetKind
        get() = when {
            remoteUrl.endsWith(".mp4", true) || remoteUrl.endsWith(".webm", true) || remoteUrl.endsWith(".mkv", true) -> AssetKind.VIDEO
            remoteUrl.endsWith(".jpg", true) || remoteUrl.endsWith(".jpeg", true) || remoteUrl.endsWith(".png", true) || remoteUrl.endsWith(".webp", true) -> AssetKind.IMAGE
            else -> AssetKind.OTHER
        }
}

data class OfflineConfigState(
    val enabled: Boolean = true,
    val usingCachedData: Boolean = false,
    val lastSyncEpochMillis: Long? = null
)

data class SignageUiState(
    val device: DevicePrefs = DevicePrefs(),
    val player: PlayerDto? = null,
    val assets: List<PlaybackAsset> = emptyList(),
    val measurement: MeasurementDraft = MeasurementDraft(),
    val session: SessionState? = null,
    val offlineConfig: OfflineConfigState = OfflineConfigState(),
    val socketConnected: Boolean = false,
    val isBusy: Boolean = false,
    val message: String? = null
) {
    val effectiveMode: PlayerMode = PlayerMode.fromFlowType(player?.flowType)
}
