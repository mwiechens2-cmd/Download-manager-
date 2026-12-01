package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppSettings
import com.example.data.model.MobileDataPreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "downloadx_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val MAX_SIMULTANEOUS = intPreferencesKey("max_simultaneous")
        val MAX_CONNECTIONS = intPreferencesKey("max_connections")
        val SPEED_LIMIT_KBPS = intPreferencesKey("speed_limit_kbps")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val MOBILE_DATA_PREF = stringPreferencesKey("mobile_data_pref")
        val DEFAULT_DIR_URI = stringPreferencesKey("default_dir_uri")
        val DEFAULT_DIR_LABEL = stringPreferencesKey("default_dir_label")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val AUTO_RETRY = booleanPreferencesKey("auto_retry")
        val MAX_RETRY_ATTEMPTS = intPreferencesKey("max_retry_attempts")
        val OLED_BLACK = booleanPreferencesKey("oled_black")
        val LIFETIME_BYTES = longPreferencesKey("lifetime_bytes")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val mobilePref = prefs[Keys.MOBILE_DATA_PREF]?.let {
            runCatching { MobileDataPreference.valueOf(it) }.getOrNull()
        } ?: MobileDataPreference.ALLOW

        AppSettings(
            maxSimultaneousDownloads = (prefs[Keys.MAX_SIMULTANEOUS] ?: 3).coerceIn(1, 5),
            maxConnectionsPerDownload = (prefs[Keys.MAX_CONNECTIONS] ?: 4).coerceIn(1, 8),
            speedLimitKbps = (prefs[Keys.SPEED_LIMIT_KBPS] ?: 0).coerceAtLeast(0),
            wifiOnlyMode = prefs[Keys.WIFI_ONLY] ?: false,
            mobileDataPreference = mobilePref,
            defaultDirectoryUri = prefs[Keys.DEFAULT_DIR_URI],
            defaultDirectoryLabel = prefs[Keys.DEFAULT_DIR_LABEL] ?: "App Downloads + MediaStore",
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            autoRetryEnabled = prefs[Keys.AUTO_RETRY] ?: true,
            maxRetryAttempts = (prefs[Keys.MAX_RETRY_ATTEMPTS] ?: 3).coerceIn(1, 5),
            oledBlackTheme = prefs[Keys.OLED_BLACK] ?: false,
            totalLifetimeDownloadedBytes = prefs[Keys.LIFETIME_BYTES] ?: 0L
        )
    }

    suspend fun updateMaxSimultaneous(value: Int) {
        context.settingsDataStore.edit { it[Keys.MAX_SIMULTANEOUS] = value.coerceIn(1, 5) }
    }

    suspend fun updateMaxConnections(value: Int) {
        context.settingsDataStore.edit { it[Keys.MAX_CONNECTIONS] = value.coerceIn(1, 8) }
    }

    suspend fun updateSpeedLimitKbps(kbps: Int) {
        context.settingsDataStore.edit { it[Keys.SPEED_LIMIT_KBPS] = kbps.coerceAtLeast(0) }
    }

    suspend fun updateWifiOnly(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.WIFI_ONLY] = enabled }
    }

    suspend fun updateMobileDataPreference(pref: MobileDataPreference) {
        context.settingsDataStore.edit { it[Keys.MOBILE_DATA_PREF] = pref.name }
    }

    suspend fun updateDefaultDirectory(uri: String?, label: String) {
        context.settingsDataStore.edit {
            if (uri == null) it.remove(Keys.DEFAULT_DIR_URI) else it[Keys.DEFAULT_DIR_URI] = uri
            it[Keys.DEFAULT_DIR_LABEL] = label
        }
    }

    suspend fun updateNotificationsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun updateAutoRetry(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_RETRY] = enabled }
    }

    suspend fun updateOledBlack(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.OLED_BLACK] = enabled }
    }

    suspend fun addLifetimeDownloadedBytes(delta: Long) {
        if (delta <= 0L) return
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.LIFETIME_BYTES] ?: 0L
            prefs[Keys.LIFETIME_BYTES] = current + delta
        }
    }
}
