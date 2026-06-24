package `in`.well2day.signage

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SignageViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SignageRepository(DeviceStore(application), AssetCacheManager(application), SocketBridge())
    private val _uiState = MutableStateFlow(SignageUiState())
    val uiState: StateFlow<SignageUiState> = _uiState.asStateFlow()

    // Periodic background jobs — mirrors PlayerApp's Handler-based periodic tasks
    private var periodicRegistrationJob: Job? = null
    private var periodicCleanupJob: Job? = null

    init {
        viewModelScope.launch {
            repository.prefs.collect { prefs ->
                _uiState.update { it.copy(device = prefs) }
                if (prefs.screenId.isNotBlank()) {
                    runCatching {
                        bootstrapInternal(prefs)
                    }.onFailure { error ->
                        _uiState.update { state -> state.copy(message = error.message ?: "Bootstrap failed") }
                    }
                }
            }
        }
    }

    fun updateServerUrl(value: String) = _uiState.update { it.copy(device = it.device.copy(serverUrl = value)) }
    fun updateScreenId(value: String) = _uiState.update { it.copy(device = it.device.copy(screenId = value)) }
    fun updateDeviceName(value: String) = _uiState.update { it.copy(device = it.device.copy(deviceName = value)) }

    fun bootstrapDevice() {
        viewModelScope.launch {
            val device = _uiState.value.device
            if (device.serverUrl.isBlank() || device.screenId.isBlank()) {
                _uiState.update { it.copy(message = "Server URL and screen ID are required.") }
                return@launch
            }
            repository.savePrefs(device)
            bootstrapInternal(device)
        }
    }

    fun refreshEverything() {
        viewModelScope.launch {
            val device = _uiState.value.device
            if (device.screenId.isBlank()) return@launch
            syncRemoteContent(device)
        }
    }

    /**
     * Full device registration with all PlayerApp device fields.
     * Called from MainActivity on startup, onResume, and whenever network becomes available.
     * Mirrors PlayerApp's registerAdscapePlayer() call pattern.
     */
    fun registerDevice(deviceInfo: DeviceInfo) {
        val device = _uiState.value.device
        if (device.screenId.isBlank()) {
            println("DEBUG: SignageViewModel.registerDevice - Skipped: no screenId configured")
            return
        }
        viewModelScope.launch {
            println("DEBUG: SignageViewModel.registerDevice - Registering ${device.screenId} with full DeviceInfo")
            repository.registerAdscapePlayer(device, deviceInfo)
                .onSuccess { player ->
                    println("DEBUG: SignageViewModel.registerDevice - ✅ Registration successful for ${player.screenId}")
                    _uiState.update { it.copy(player = player, message = "Device registered.") }
                }
                .onFailure { error ->
                    println("DEBUG: SignageViewModel.registerDevice - ❌ Registration failed: ${error.message}")
                    // Non-fatal: registration failure does not block playback
                }
        }
    }

    /**
     * Starts periodic re-registration every 5 minutes.
     * Mirrors PlayerApp's 5-minute Handler-based registration heartbeat.
     */
    fun startPeriodicRegistration(deviceInfo: DeviceInfo) {
        periodicRegistrationJob?.cancel()
        periodicRegistrationJob = viewModelScope.launch {
            delay(60_000L) // First update 1 minute after initial registration
            registerDevice(deviceInfo)
            while (true) {
                delay(5 * 60_000L) // Every 5 minutes thereafter
                registerDevice(deviceInfo)
                println("DEBUG: SignageViewModel - Periodic registration heartbeat sent")
            }
        }
        println("DEBUG: SignageViewModel - Periodic registration started (every 5 min)")
    }

    /**
     * Starts periodic asset cleanup every 24 hours.
     * Mirrors PlayerApp's daily asset cleanup scheduled via Handler.
     */
    fun startPeriodicAssetCleanup() {
        periodicCleanupJob?.cancel()
        periodicCleanupJob = viewModelScope.launch(Dispatchers.IO) {
            delay(60 * 60_000L) // First cleanup 1 hour after startup
            val (deleted, errors) = repository.cleanupOldAssets(30)
            println("DEBUG: SignageViewModel - Initial asset cleanup: deleted=$deleted errors=$errors")
            while (true) {
                delay(24 * 60 * 60_000L)
                val (d, e) = repository.cleanupOldAssets(30)
                println("DEBUG: SignageViewModel - Daily asset cleanup: deleted=$d errors=$e")
            }
        }
        println("DEBUG: SignageViewModel - Periodic asset cleanup started (every 24 hours)")
    }

    fun createMeasurement() {
        viewModelScope.launch {
            val current = _uiState.value
            val player = current.player ?: return@launch
            _uiState.update { it.copy(isBusy = true, message = "Creating BMI session...") }
            runCatching {
                repository.createMeasurement(current.device, current.measurement, PlayerMode.fromFlowType(player.flowType))
            }.onSuccess { response ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        session = response.bmiId?.let { bmiId ->
                            SessionState(
                                bmiId = bmiId,
                                webUrl = response.webUrl.orEmpty(),
                                latestEvent = "BMI created via /api/bmi"
                            )
                        },
                        message = "BMI session created."
                    )
                }
            }.onFailure { error ->
                _uiState.update { state ->
                    state.copy(isBusy = false, message = error.message ?: "Failed to create BMI session")
                }
            }
        }
    }

    fun clearMeasurement() {
        _uiState.update { it.copy(session = null, message = "Local session cleared.") }
    }

    private suspend fun bootstrapInternal(device: DevicePrefs) {
        _uiState.update { it.copy(isBusy = true, message = "Registering device with server...") }
        repository.registerAndFetch(device)
        repository.connectSocket(device) { event ->
            when (event) {
                SocketEvent.Connected ->
                    _uiState.update { it.copy(socketConnected = true, message = "Socket connected.") }

                SocketEvent.Disconnected ->
                    _uiState.update { it.copy(socketConnected = false, message = "Socket disconnected.") }

                is SocketEvent.FlowTypeChanged -> {
                    _uiState.update { it.copy(message = "Flow changed to ${event.flowType ?: "player"}") }
                    refreshEverything()
                }

                is SocketEvent.Message -> {
                    _uiState.update { it.copy(message = event.text) }
                    refreshEverything()
                }

                is SocketEvent.BmiData -> _uiState.update {
                    it.copy(
                        session = if (!event.bmiId.isNullOrBlank()) {
                            SessionState(event.bmiId, event.webUrl.orEmpty(), "Server pushed bmi-data-received")
                        } else {
                            it.session
                        }
                    )
                }

                // Mirrors PlayerApp SocketManager.setOnAssetsUpdated callback for flow-drawer-images-updated
                SocketEvent.FlowDrawerUpdated -> {
                    println("DEBUG: SignageViewModel - flow-drawer-images-updated → triggering content refresh")
                    refreshEverything()
                }

                // Mirrors PlayerApp SocketManager.setOnPaymentSuccess callback
                is SocketEvent.PaymentSuccess -> {
                    val bmiId = event.data["bmiId"]
                    val userName = (event.data["user"] as? Map<*, *>)?.get("name") as? String ?: "Unknown"
                    println("[PAYMENT_FLOW] ✅ Payment success received — BMI ID: $bmiId, User: $userName")
                    _uiState.update { it.copy(message = "Payment received for BMI $bmiId (User: $userName)") }
                }

                // Mirrors PlayerApp SocketManager.setOnFortuneReady callback
                is SocketEvent.FortuneReady -> {
                    println("[PAYMENT_FLOW] 🔮 Fortune ready event received: ${event.data}")
                    _uiState.update { it.copy(message = "Fortune ready for BMI ${event.data["bmiId"]}") }
                }
            }
        }
        syncRemoteContent(device)
    }

    private suspend fun syncRemoteContent(device: DevicePrefs) {
        _uiState.update { it.copy(isBusy = true, message = "Syncing config, logo, flow drawer, and playback assets...") }
        runCatching {
            repository.syncContent(device)
        }.onSuccess { bundle ->
            _uiState.update {
                it.copy(
                    player = bundle.player,
                    assets = bundle.assets,
                    offlineConfig = it.offlineConfig.copy(
                        usingCachedData = bundle.usedOffline,
                        lastSyncEpochMillis = bundle.lastSyncEpochMillis
                    ),
                    isBusy = false,
                    message = "Online sync complete."
                )
            }
        }.onFailure { error ->
            val offline = repository.loadOfflineBundle()
            if (offline != null) {
                _uiState.update {
                    it.copy(
                        player = offline.player,
                        assets = offline.assets,
                        offlineConfig = it.offlineConfig.copy(
                            usingCachedData = true,
                            lastSyncEpochMillis = offline.lastSyncEpochMillis
                        ),
                        isBusy = false,
                        message = "Using offline cache: ${error.message ?: "network unavailable"}"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        message = error.message ?: "Sync failed and no offline cache is available."
                    )
                }
            }
        }
    }

    override fun onCleared() {
        repository.disconnectSocket()
        periodicRegistrationJob?.cancel()
        periodicCleanupJob?.cancel()
        super.onCleared()
    }

    companion object {
        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>, extras: androidx.lifecycle.viewmodel.CreationExtras): T {
                val application = checkNotNull(extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                return SignageViewModel(application) as T
            }
        }
    }
}
