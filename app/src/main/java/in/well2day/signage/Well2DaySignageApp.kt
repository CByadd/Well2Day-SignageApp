package in.well2day.signage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Fitbit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.OfflineBolt
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.SettingsRemote
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay

@Composable
fun Well2DaySignageApp() {
    val vm: SignageViewModel = viewModel(factory = SignageViewModel.Factory)
    val state by vm.uiState.collectAsStateWithLifecycle()

    Well2DayTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            if (state.device.screenId.isBlank()) {
                SetupRoute(
                    state = state,
                    onServerChanged = vm::updateServerUrl,
                    onScreenChanged = vm::updateScreenId,
                    onDeviceNameChanged = vm::updateDeviceName,
                    onConnect = vm::bootstrapDevice
                )
            } else {
                DashboardRoute(
                    state = state,
                    onRefresh = vm::refreshEverything,
                    onServerChanged = vm::updateServerUrl,
                    onSimulateMeasurement = vm::createMeasurement,
                    onClearSession = vm::clearMeasurement
                )
            }
        }
    }
}

@Composable
private fun SetupRoute(
    state: SignageUiState,
    onServerChanged: (String) -> Unit,
    onScreenChanged: (String) -> Unit,
    onDeviceNameChanged: (String) -> Unit,
    onConnect: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(Color(0xFF07111F), Color(0xFF15344B), Color(0xFFF4B042))))
            .padding(28.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth().align(Alignment.Center),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF09131E).copy(alpha = 0.92f)),
            shape = RoundedCornerShape(28.dp)
        ) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Well2Day Signage Console", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Text(
                    "Register this Android unit against the live backend. The app will then sync assets, logo, flow drawer, and offline-safe player config automatically.",
                    color = Color(0xFFD7E2F0)
                )
                OutlinedTextField(value = state.device.serverUrl, onValueChange = onServerChanged, label = { Text("Server URL") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = state.device.screenId, onValueChange = onScreenChanged, label = { Text("Screen ID") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = state.device.deviceName, onValueChange = onDeviceNameChanged, label = { Text("Device Name") }, modifier = Modifier.fillMaxWidth())
                if (state.isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                state.message?.let { Text(it, color = Color(0xFFFFD085)) }
                Button(onClick = onConnect, modifier = Modifier.fillMaxWidth()) { Text("Connect Device") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DashboardRoute(
    state: SignageUiState,
    onRefresh: () -> Unit,
    onServerChanged: (String) -> Unit,
    onSimulateMeasurement: () -> Unit,
    onClearSession: () -> Unit
) {
    var selectedMode by remember(state.effectiveMode) { mutableStateOf(state.effectiveMode) }
    LaunchedEffect(state.effectiveMode) { selectedMode = state.effectiveMode }

    Scaffold(containerColor = Color(0xFFF3E8D5)) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            HeaderCard(state = state, onRefresh = onRefresh, onServerChanged = onServerChanged)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                items(listOf(PlayerMode.F1, PlayerMode.F2, PlayerMode.PLAYER)) { mode ->
                    FilterChip(selected = selectedMode == mode, onClick = { selectedMode = mode }, label = { Text(mode.label) })
                }
            }
            when (selectedMode) {
                PlayerMode.F1 -> ModePanel(state, onSimulateMeasurement, onClearSession, "F1 Paid BMI Flow", "Paid QR handoff, synchronized resume, and server-controlled signage playback.")
                PlayerMode.F2 -> ModePanel(state, onSimulateMeasurement, onClearSession, "F2 Claim-Only Flow", "Claim-only BMI flow with no payment, but the same cached branding and playback surface.")
                PlayerMode.PLAYER -> PlayerModePanel(state)
            }
        }
    }
}

@Composable
private fun HeaderCard(state: SignageUiState, onRefresh: () -> Unit, onServerChanged: (String) -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF0E1B2A)), shape = RoundedCornerShape(28.dp)) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ModeBadge(state.effectiveMode)
                Spacer(Modifier.width(10.dp))
                Text(state.device.screenId, style = MaterialTheme.typography.headlineSmall, color = Color.White)
            }
            Text(state.player?.deviceName ?: state.device.deviceName.ifBlank { "Unassigned device" }, style = MaterialTheme.typography.titleMedium, color = Color(0xFFB5C7D9))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatusPill(Icons.Outlined.CloudDone, "Server", state.device.serverUrl)
                StatusPill(Icons.Outlined.Link, "Socket", if (state.socketConnected) "Connected" else "Waiting")
                StatusPill(Icons.Outlined.SettingsRemote, "Flow", state.player?.flowType ?: "Player")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AssistChip(
                    onClick = {},
                    label = { Text(if (state.offlineConfig.usingCachedData) "Offline Cache Active" else "Online Sync") },
                    leadingIcon = { androidx.compose.material3.Icon(if (state.offlineConfig.usingCachedData) Icons.Outlined.OfflineBolt else Icons.Outlined.CheckCircle, null) }
                )
                state.offlineConfig.lastSyncEpochMillis?.let {
                    AssistChip(
                        onClick = {},
                        label = { Text("Last sync ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it))}") },
                        leadingIcon = { androidx.compose.material3.Icon(Icons.Outlined.Storage, null) }
                    )
                }
            }
            OutlinedTextField(value = state.device.serverUrl, onValueChange = onServerChanged, label = { Text("Server") }, modifier = Modifier.fillMaxWidth())
            state.message?.let { Text(it, color = Color(0xFFFFD085)) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onRefresh) { Text("Sync now") }
                OutlinedButton(onClick = onRefresh) { Text("Reload cache") }
            }
        }
    }
}

@Composable
private fun ModePanel(
    state: SignageUiState,
    onSimulateMeasurement: () -> Unit,
    onClearSession: () -> Unit,
    title: String,
    subtitle: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        HeroFlowCard(title = title, subtitle = subtitle, accent = listOf(Color(0xFF003B73), Color(0xFF0077B6)))
        ActionRow(onSimulateMeasurement, onClearSession)
        LivePlaybackCard(state)
        MeasurementCard(state)
        RemoteAssetsCard(state)
        FlowDrawerCard(state)
    }
}

@Composable
private fun PlayerModePanel(state: SignageUiState) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        HeroFlowCard(
            title = "Pure Player Mode",
            subtitle = "Signage-only mode with playlist assets, offline playback, cached settings, and server-driven refresh events.",
            accent = listOf(Color(0xFF5C2E00), Color(0xFFF39237))
        )
        LivePlaybackCard(state)
        RemoteAssetsCard(state)
        FlowDrawerCard(state)
        DeviceConfigCard(state)
    }
}

@Composable
private fun HeroFlowCard(title: String, subtitle: String, accent: List<Color>) {
    Card(shape = RoundedCornerShape(24.dp)) {
        Box(modifier = Modifier.fillMaxWidth().background(Brush.horizontalGradient(accent)).padding(20.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, color = Color.White)
                Text(subtitle, color = Color(0xFFFFF2E1))
            }
        }
    }
}

@Composable
private fun ActionRow(onSimulateMeasurement: () -> Unit, onClearSession: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = onSimulateMeasurement) { Text("Create BMI Session") }
        OutlinedButton(onClick = onClearSession) { Text("Clear Local Session") }
    }
}

@Composable
private fun MeasurementCard(state: SignageUiState) {
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TileIcon(Icons.Outlined.Fitbit)
                Spacer(Modifier.width(10.dp))
                Text("BMI Session", style = MaterialTheme.typography.titleLarge)
            }
            Text("Both F1 and F2 still create sessions from `/api/bmi`; the screen keeps its cached playback experience alongside the BMI state.", color = Color(0xFF566779))
            MetricLine("Weight", "${state.measurement.weightKg} kg")
            MetricLine("Height", "${state.measurement.heightCm} cm")
            MetricLine("BMI ID", state.session?.bmiId ?: "Waiting")
            MetricLine("Web URL", state.session?.webUrl ?: "Will be generated from /api/bmi")
            state.session?.latestEvent?.let { MetricLine("Server event", it) }
        }
    }
}

@Composable
private fun LivePlaybackCard(state: SignageUiState) {
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF0D1722))) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TileIcon(Icons.Outlined.PlayCircle)
                Spacer(Modifier.width(10.dp))
                Text("Live Asset Playback", style = MaterialTheme.typography.titleLarge, color = Color.White)
            }
            Text("Assets are loaded from `/api/assets/:screen_id`, downloaded locally, and replayed from cache whenever the device is offline.", color = Color(0xFFB8C8D8))
            if (state.assets.isEmpty()) {
                Text("No active assets available for this screen.", color = Color(0xFFFFD085))
            } else {
                SignagePlaybackSurface(state.assets)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.assets) { asset ->
                        AssistChip(
                            onClick = {},
                            label = { Text("Slot ${asset.slotNumber} • ${asset.durationSeconds}s") },
                            leadingIcon = {
                                androidx.compose.material3.Icon(
                                    when (asset.assetKind) {
                                        AssetKind.IMAGE -> Icons.Outlined.Image
                                        AssetKind.VIDEO -> Icons.Outlined.VideoLibrary
                                        AssetKind.OTHER -> Icons.Outlined.Storage
                                    },
                                    contentDescription = null
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SignagePlaybackSurface(assets: List<PlaybackAsset>) {
    var index by remember(assets) { mutableStateOf(0) }
    val current = assets.getOrNull(index)
    LaunchedEffect(assets, index) {
        if (assets.isEmpty()) return@LaunchedEffect
        val currentDuration = ((current?.durationSeconds ?: 10).coerceAtLeast(3) * 1000).toLong()
        delay(currentDuration)
        index = (index + 1) % assets.size
    }
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth().height(250.dp).clip(RoundedCornerShape(20.dp)).background(Color.Black)
    ) {
        when (current?.assetKind) {
            AssetKind.VIDEO -> LocalVideoPlayer(current.localPath)
            AssetKind.IMAGE, AssetKind.OTHER -> AsyncImage(model = File(current?.localPath.orEmpty()), contentDescription = null, modifier = Modifier.fillMaxSize())
            null -> Unit
        }
    }
}

@Composable
private fun LocalVideoPlayer(path: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember(path) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(File(path).toURI().toString()))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    AndroidView(
        factory = {
            PlayerView(it).apply {
                useController = false
                this.player = player
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
private fun RemoteAssetsCard(state: SignageUiState) {
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFCF7))) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TileIcon(Icons.Outlined.PlayCircle)
                Spacer(Modifier.width(10.dp))
                Text("Asset Management", style = MaterialTheme.typography.titleLarge)
            }
            MetricLine("Playlist ID", state.player?.playlistId ?: "None")
            MetricLine("Cached assets", state.assets.size.toString())
            MetricLine("Payment Amount", state.player?.paymentAmount?.let { "₹$it" } ?: "Not set")
            MetricLine("Screen Active", if (state.player?.isActive == true) "Yes" else "No")
            state.player?.logoUrl?.let {
                Text("Logo")
                AsyncImage(model = it, contentDescription = null, modifier = Modifier.height(84.dp).fillMaxWidth())
            }
        }
    }
}

@Composable
private fun FlowDrawerCard(state: SignageUiState) {
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TileIcon(Icons.Outlined.QrCode2)
                Spacer(Modifier.width(10.dp))
                Text("Flow Drawer Assets", style = MaterialTheme.typography.titleLarge)
            }
            MetricLine("Enabled", if (state.player?.flowDrawerEnabled == true) "Yes" else "No")
            MetricLine("Slots", (state.player?.flowDrawerSlotCount ?: 0).toString())
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.player?.flowDrawerSlots ?: emptyList()) { asset ->
                    Card(
                        modifier = Modifier.size(width = 180.dp, height = 120.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF6E6CF))
                    ) {
                        if (asset.isNullOrBlank()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Empty slot") }
                        } else {
                            AsyncImage(model = asset, contentDescription = null, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceConfigCard(state: SignageUiState) {
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFFCF5EA))) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TileIcon(Icons.Outlined.Devices)
                Spacer(Modifier.width(10.dp))
                Text("Offline Settings & Config", style = MaterialTheme.typography.titleLarge)
            }
            MetricLine("Location", state.player?.location ?: "Not configured")
            MetricLine("Height calibration", state.player?.heightCalibration?.toString() ?: "0")
            MetricLine("Hide screen id", state.player?.hideScreenId?.toString() ?: "false")
            MetricLine("Hide app margin", state.player?.hideAppMargin?.toString() ?: "false")
            MetricLine("SMS", if (state.player?.smsEnabled == true) "Enabled" else "Disabled")
            MetricLine("WhatsApp", if (state.player?.whatsappEnabled == true) "Enabled" else "Disabled")
            Text(
                "The app now treats the player config API as cacheable state. Logo, playlist content, drawer assets, and display toggles remain available from local storage during connectivity loss.",
                color = Color(0xFF5B6471)
            )
        }
    }
}

@Composable
private fun ModeBadge(mode: PlayerMode) {
    Box(modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text(mode.label, color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun StatusPill(icon: ImageVector, label: String, value: String) {
    Row(
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Color.White.copy(alpha = 0.08f)).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.material3.Icon(icon, contentDescription = null, tint = Color(0xFFFFD085), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(label, color = Color(0xFF90A5BA), style = MaterialTheme.typography.labelSmall)
            Text(value, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun TileIcon(icon: ImageVector) {
    Box(modifier = Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF0E1B2A)), contentAlignment = Alignment.Center) {
        androidx.compose.material3.Icon(icon, contentDescription = null, tint = Color(0xFFFFD085))
    }
}

@Composable
private fun MetricLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color(0xFF5B6471))
        Text(value, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 16.dp))
    }
}
