package `in`.well2day.signage

import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/**
 * Global uncaught exception handler that schedules an auto-restart 3 seconds after a crash.
 * Mirrors PlayerApp CrashRestartHandler.kt.
 * Install this once in Application.onCreate().
 */
object CrashRestartHandler {
    fun install(application: Application) {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            println("DEBUG: CrashRestartHandler - Uncaught exception on ${thread.name}: ${throwable.message}")
            runCatching {
                val intent = Intent(application, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
                val pendingIntent = PendingIntent.getActivity(
                    application, 0, intent,
                    PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
                )
                val alarmManager = application.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                alarmManager.set(AlarmManager.RTC, System.currentTimeMillis() + 3000L, pendingIntent)
                println("DEBUG: CrashRestartHandler - Restart scheduled in 3 seconds")
            }.onFailure {
                println("DEBUG: CrashRestartHandler - Failed to schedule restart: ${it.message}")
            }
            // Let the default handler terminate the process
            defaultHandler?.uncaughtException(thread, throwable)
        }
        println("DEBUG: CrashRestartHandler - Global crash handler installed")
    }
}
