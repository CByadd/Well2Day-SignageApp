package `in`.well2day.signage

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class SignageRepository(
    private val store: DeviceStore,
    private val assetCacheManager: AssetCacheManager,
    private val socketBridge: SocketBridge
) {
    val prefs: Flow<DevicePrefs> = store.prefs

    suspend fun savePrefs(prefs: DevicePrefs) = store.save(prefs)

    /**
     * Full registration with all PlayerApp device fields.
     * Mirrors PlayerApp Repository.registerScreen() + full DeviceInfo payload.
     * Called from SignageViewModel.registerDevice() on startup, onResume, and every 5 minutes.
     */
    suspend fun registerAdscapePlayer(
        devicePrefs: DevicePrefs,
        deviceInfo: DeviceInfo
    ): Result<PlayerDto> = runCatching {
        val api = ApiFactory.create(devicePrefs.serverUrl)
        api.register(
            RegisterPlayerRequest(
                screenId = devicePrefs.screenId,
                appVersion = "android-signage",
                flowType = null,
                deviceName = deviceInfo.deviceName.takeIf { it.isNotBlank() } ?: devicePrefs.deviceName,
                screenWidth = deviceInfo.screenWidth,
                screenHeight = deviceInfo.screenHeight,
                ipAddress = deviceInfo.ipAddress,
                location = deviceInfo.location.takeIf { it.isNotBlank() },
                osVersion = deviceInfo.osVersion,
                appVersionCode = deviceInfo.appVersionCode
            )
        )
        requireNotNull(api.getPlayer(devicePrefs.screenId).player)
    }

    suspend fun registerAndFetch(devicePrefs: DevicePrefs): PlayerDto {
        val api = ApiFactory.create(devicePrefs.serverUrl)
        api.register(
            RegisterPlayerRequest(
                screenId = devicePrefs.screenId,
                appVersion = "android-signage",
                flowType = null,
                deviceName = devicePrefs.deviceName,
                appVersionCode = BuildConfig.VERSION_NAME
            )
        )
        return requireNotNull(api.getPlayer(devicePrefs.screenId).player)
    }

    suspend fun syncContent(devicePrefs: DevicePrefs): ContentBundle = withContext(Dispatchers.IO) {
        val api = ApiFactory.create(devicePrefs.serverUrl)
        val player = requireNotNull(api.getPlayer(devicePrefs.screenId).player)
        val assets = api.getAssets(devicePrefs.screenId)
            .map { dto ->
                PlaybackAsset(
                    remoteUrl = dto.asset_url,
                    localPath = assetCacheManager.cacheAsset(dto.asset_url),
                    slotNumber = dto.slot_number,
                    durationSeconds = dto.duration
                )
            }
            .sortedBy { it.slotNumber }

        val now = System.currentTimeMillis()
        assetCacheManager.saveSnapshot(
            CacheSnapshot(
                player = player,
                assets = assets.map {
                    CachedPlaybackAsset(
                        remoteUrl = it.remoteUrl,
                        localPath = it.localPath,
                        slotNumber = it.slotNumber,
                        durationSeconds = it.durationSeconds
                    )
                },
                lastSyncEpochMillis = now
            )
        )
        ContentBundle(player, assets, usedOffline = false, lastSyncEpochMillis = now)
    }

    fun loadOfflineBundle(): ContentBundle? {
        val snapshot = assetCacheManager.loadSnapshot() ?: return null
        return ContentBundle(
            player = snapshot.player,
            assets = snapshot.assets.map {
                PlaybackAsset(
                    remoteUrl = it.remoteUrl,
                    localPath = it.localPath,
                    slotNumber = it.slotNumber,
                    durationSeconds = it.durationSeconds
                )
            },
            usedOffline = true,
            lastSyncEpochMillis = snapshot.lastSyncEpochMillis
        )
    }

    suspend fun createMeasurement(devicePrefs: DevicePrefs, measurement: MeasurementDraft, mode: PlayerMode): BmiCreateResponse {
        val api = ApiFactory.create(devicePrefs.serverUrl)
        return api.createBmi(
            BmiCreateRequest(
                heightCm = measurement.heightCm,
                weightKg = measurement.weightKg,
                screenId = devicePrefs.screenId,
                appVersion = mode.apiValue,
                deviceId = devicePrefs.screenId
            )
        )
    }

    fun connectSocket(devicePrefs: DevicePrefs, onEvent: (SocketEvent) -> Unit) {
        socketBridge.connect(devicePrefs.serverUrl, devicePrefs.screenId, onEvent)
    }

    fun disconnectSocket() = socketBridge.disconnect()

    /**
     * Triggers periodic asset cleanup in AssetCacheManager.
     * Mirrors PlayerApp Repository.cleanupOldAssets().
     */
    fun cleanupOldAssets(retentionDays: Int = 30): Pair<Int, Int> =
        assetCacheManager.cleanupOldAssets(retentionDays)
}

data class ContentBundle(
    val player: PlayerDto?,
    val assets: List<PlaybackAsset>,
    val usedOffline: Boolean,
    val lastSyncEpochMillis: Long
)
