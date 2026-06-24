package `in`.well2day.signage

import android.app.Application

/**
 * Application subclass — installs the global crash-restart handler on startup.
 * Mirrors PlayerApp's PlayerApp.kt Application class.
 * Referenced in AndroidManifest via android:name=".SignageApplication".
 */
class SignageApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Install crash auto-restart handler once, at application startup
        CrashRestartHandler.install(this)
        println("DEBUG: SignageApplication - App started, crash handler installed")
    }
}
