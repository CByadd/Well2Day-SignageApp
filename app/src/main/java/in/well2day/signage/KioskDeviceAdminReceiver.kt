package `in`.well2day.signage

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/**
 * Device Admin receiver for kiosk (Device Owner) provisioning.
 * Mirrors PlayerApp KioskDeviceAdminReceiver.kt.
 */
class KioskDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        println("DEBUG: KioskDeviceAdminReceiver - Device Admin enabled")
    }

    override fun onDisabled(context: Context, intent: Intent) {
        println("DEBUG: KioskDeviceAdminReceiver - Device Admin disabled")
    }
}
