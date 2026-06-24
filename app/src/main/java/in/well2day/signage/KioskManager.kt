package `in`.well2day.signage

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context

/**
 * Kiosk mode manager — mirrors PlayerApp KioskPolicyManager.kt.
 * All methods are graceful no-ops if the device is not provisioned as Device Owner.
 */
object KioskManager {
    fun ensureLockTaskAllowlisted(activity: Activity) {
        runCatching {
            val dpm = activity.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return
            val admin = ComponentName(activity, KioskDeviceAdminReceiver::class.java)
            if (dpm.isDeviceOwnerApp(activity.packageName)) {
                dpm.setLockTaskPackages(admin, arrayOf(activity.packageName))
                println("DEBUG: KioskManager - LockTask allowlisted for ${activity.packageName}")
            }
        }.onFailure { println("DEBUG: KioskManager - ensureLockTaskAllowlisted error: ${it.message}") }
    }

    fun enterLockTask(activity: Activity) {
        runCatching {
            val dpm = activity.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return
            if (dpm.isDeviceOwnerApp(activity.packageName)) {
                activity.startLockTask()
                println("DEBUG: KioskManager - LockTask started")
            }
        }.onFailure { println("DEBUG: KioskManager - enterLockTask error: ${it.message}") }
    }
}
