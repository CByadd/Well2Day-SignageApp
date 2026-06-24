package `in`.well2day.signage

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.Collections

/**
 * Main entry-point activity.
 * Mirrors PlayerApp F3 MainActivity.kt lifecycle pattern:
 *   - FLAG_KEEP_SCREEN_ON (screen never turns off)
 *   - Kiosk LockTask (no-op if not Device Owner)
 *   - Machine ID resolved at startup
 *   - Full DeviceInfo registration with periodic 5-minute heartbeat
 *   - 24-hour periodic asset cleanup
 *   - Network connectivity listener (re-registers on network restore)
 *   - hideSystemUI (immersive fullscreen) on create, resume, and focus change
 *   - Crash auto-restart (via CrashRestartHandler installed in SignageApplication)
 */
class MainActivity : ComponentActivity() {
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private lateinit var machineId: String
    private lateinit var signageViewModel: SignageViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // ── Screen always on ──────────────────────────────────────────────
        // Mirrors PlayerApp: window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        println("DEBUG: MainActivity - FLAG_KEEP_SCREEN_ON added")

        // ── Kiosk mode allowlisting ───────────────────────────────────────
        // No-op unless device is provisioned as Device Owner
        KioskManager.ensureLockTaskAllowlisted(this)

        // ── Persistent machine ID ─────────────────────────────────────────
        // Mirrors PlayerApp IdUtils.getOrCreateMachineId()
        machineId = getOrCreateMachineId(this)
        println("DEBUG: MainActivity - Machine ID: $machineId")

        // ── Collect device info for registration ──────────────────────────
        val deviceInfo = buildDeviceInfo()
        println("DEBUG: MainActivity - Device: ${deviceInfo.deviceName} ${deviceInfo.screenWidth}x${deviceInfo.screenHeight} IP=${deviceInfo.ipAddress} OS=${deviceInfo.osVersion}")

        // ── ViewModel (before setContent so periodic tasks start immediately) ─
        // Mirrors PlayerApp: ViewModel created before UI is attached
        signageViewModel = ViewModelProvider(this, SignageViewModel.Factory)[SignageViewModel::class.java]

        // ── Immediate registration + start periodic tasks ─────────────────
        // Mirrors PlayerApp startup: registerAdscapePlayer() called immediately,
        // then 5-minute heartbeat + 24-hour cleanup scheduled.
        signageViewModel.registerDevice(deviceInfo)
        signageViewModel.startPeriodicRegistration(deviceInfo)
        signageViewModel.startPeriodicAssetCleanup()

        // ── Compose UI ────────────────────────────────────────────────────
        setContent {
            Well2DaySignageApp(vm = signageViewModel)
        }

        // ── Hide system UI after layout pass ─────────────────────────────
        window.decorView.post { hideSystemUI() }

        // ── Network listener (re-register when network restores) ──────────
        // Mirrors PlayerApp ConnectivityManager.NetworkCallback usage
        setupNetworkConnectivityListener(deviceInfo)
    }

    override fun onResume() {
        super.onResume()
        // Re-hide system UI and re-enter kiosk on every resume — mirrors PlayerApp
        hideSystemUI()
        KioskManager.enterLockTask(this)
        // Re-register heartbeat on resume — mirrors PlayerApp onResume registration
        if (::signageViewModel.isInitialized) {
            signageViewModel.registerDevice(buildDeviceInfo())
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            // Re-hide system bars whenever window gains focus — mirrors PlayerApp
            hideSystemUI()
            KioskManager.enterLockTask(this)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        networkCallback?.let { callback ->
            runCatching {
                val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                cm.unregisterNetworkCallback(callback)
                println("DEBUG: MainActivity - Network callback unregistered")
            }
        }
    }

    // ── Private helpers ───────────────────────────────────────────────────

    private fun setupNetworkConnectivityListener(deviceInfo: DeviceInfo) {
        runCatching {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val networkRequest = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            networkCallback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    println("DEBUG: MainActivity - Network available → re-registering device")
                    if (::signageViewModel.isInitialized) {
                        signageViewModel.registerDevice(deviceInfo)
                    }
                }
                override fun onLost(network: android.net.Network) {
                    println("DEBUG: MainActivity - Network lost")
                }
            }
            cm.registerNetworkCallback(networkRequest, networkCallback!!)
            println("DEBUG: MainActivity - Network connectivity listener registered")
        }.onFailure {
            println("DEBUG: MainActivity - Network listener setup error: ${it.message}")
        }
    }

    /**
     * Mirrors PlayerApp's device info collection from Build constants and DisplayMetrics.
     */
    private fun buildDeviceInfo(): DeviceInfo {
        val dm = resources.displayMetrics
        val packageInfo = runCatching { packageManager.getPackageInfo(packageName, 0) }.getOrNull()
        val appVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo?.longVersionCode?.toString()
        } else {
            @Suppress("DEPRECATION")
            packageInfo?.versionCode?.toString()
        }
        return DeviceInfo(
            deviceName = Build.MODEL,
            screenWidth = dm.widthPixels,
            screenHeight = dm.heightPixels,
            ipAddress = getLocalIpAddress(),
            location = "Unknown",
            osVersion = "Android ${Build.VERSION.RELEASE}",
            appVersionCode = appVersionCode
        )
    }

    /**
     * Returns the device's primary non-loopback IPv4 address.
     * Mirrors PlayerApp's IP address collection.
     */
    private fun getLocalIpAddress(): String? = runCatching {
        Collections.list(NetworkInterface.getNetworkInterfaces())
            .flatMap { Collections.list(it.inetAddresses) }
            .firstOrNull { address ->
                !address.isLoopbackAddress &&
                    address is InetAddress &&
                    !address.hostAddress.isNullOrBlank() &&
                    !address.hostAddress!!.contains(":")
            }?.hostAddress
    }.getOrNull()

    /**
     * Enables immersive sticky fullscreen — hides status bar and navigation bar.
     * Mirrors PlayerApp hideSystemUI() implementation for both API 30+ and older.
     */
    private fun hideSystemUI() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            window.insetsController?.let { controller ->
                controller.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            )
        }
    }
}
