package in.well2day.signage

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SignageViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SignageRepository(DeviceStore(application), AssetCacheManager(application), SocketBridge())
    private val _uiState = MutableStateFlow(SignageUiState())
    val uiState: StateFlow<SignageUiState> = _uiState.asStateFlow()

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
                SocketEvent.Connected -> _uiState.update { it.copy(socketConnected = true, message = "Socket connected.") }
                SocketEvent.Disconnected -> _uiState.update { it.copy(socketConnected = false, message = "Socket disconnected.") }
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
