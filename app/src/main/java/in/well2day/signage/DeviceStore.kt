package `in`.well2day.signage

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "well2day_signage")

class DeviceStore(private val context: Context) {
    private object Keys {
        val serverUrl = stringPreferencesKey("server_url")
        val screenId = stringPreferencesKey("screen_id")
        val deviceName = stringPreferencesKey("device_name")
    }

    val prefs: Flow<DevicePrefs> = context.dataStore.data.map { pref ->
        DevicePrefs(
            serverUrl = pref[Keys.serverUrl] ?: BuildConfig.DEFAULT_SERVER_URL,
            screenId = pref[Keys.screenId] ?: "",
            deviceName = pref[Keys.deviceName] ?: "Well2Day Android Player"
        )
    }

    suspend fun save(devicePrefs: DevicePrefs) {
        context.dataStore.edit { pref ->
            pref[Keys.serverUrl] = devicePrefs.serverUrl
            pref[Keys.screenId] = devicePrefs.screenId
            pref[Keys.deviceName] = devicePrefs.deviceName
        }
    }
}
