package com.example.core

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.negmDataStore by preferencesDataStore(name = "negm_connect_prefs")

data class NegmSettings(
    val darkMode: Boolean = true,
    val languageCode: String = "en",
    val aiSummaryConsent: Boolean = true,
    val contactSyncConsent: Boolean = false,
    val autoScreenSpam: Boolean = true,
    val localOfflineMode: Boolean = false,
    val signalingServerUrl: String = BuildConfig.NEGM_SIGNALING_URL.ifBlank { "wss://negm-connect-signaling.example.com/ws" },
    val speedDial1: String = "",
    val speedDial2: String = "",
    val speedDial3: String = ""
)

class UserPreferences(private val context: Context) {

    private object Keys {
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val LANGUAGE = stringPreferencesKey("language_code")
        val AI_CONSENT = booleanPreferencesKey("ai_summary_consent")
        val CONTACT_SYNC_CONSENT = booleanPreferencesKey("contact_sync_consent")
        val AUTO_SCREEN_SPAM = booleanPreferencesKey("auto_screen_spam")
        val LOCAL_MODE = booleanPreferencesKey("local_offline_mode")
        val SIGNALING_URL = stringPreferencesKey("signaling_server_url")
        val SPEED_DIAL_1 = stringPreferencesKey("speed_dial_1")
        val SPEED_DIAL_2 = stringPreferencesKey("speed_dial_2")
        val SPEED_DIAL_3 = stringPreferencesKey("speed_dial_3")
    }

    val settingsFlow: Flow<NegmSettings> = context.negmDataStore.data.map { prefs ->
        NegmSettings(
            darkMode = prefs[Keys.DARK_MODE] ?: true,
            languageCode = prefs[Keys.LANGUAGE] ?: "en",
            aiSummaryConsent = prefs[Keys.AI_CONSENT] ?: true,
            contactSyncConsent = prefs[Keys.CONTACT_SYNC_CONSENT] ?: false,
            autoScreenSpam = prefs[Keys.AUTO_SCREEN_SPAM] ?: true,
            localOfflineMode = prefs[Keys.LOCAL_MODE] ?: false,
            signalingServerUrl = prefs[Keys.SIGNALING_URL]
                ?: BuildConfig.NEGM_SIGNALING_URL.ifBlank { "wss://negm-connect-signaling.example.com/ws" },
            speedDial1 = prefs[Keys.SPEED_DIAL_1] ?: "",
            speedDial2 = prefs[Keys.SPEED_DIAL_2] ?: "",
            speedDial3 = prefs[Keys.SPEED_DIAL_3] ?: ""
        )
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.negmDataStore.edit { it[Keys.DARK_MODE] = enabled }
    }

    suspend fun setLanguage(code: String) {
        context.negmDataStore.edit { it[Keys.LANGUAGE] = if (code == "ar") "ar" else "en" }
    }

    suspend fun setAiConsent(enabled: Boolean) {
        context.negmDataStore.edit { it[Keys.AI_CONSENT] = enabled }
    }

    suspend fun setContactSyncConsent(enabled: Boolean) {
        context.negmDataStore.edit { it[Keys.CONTACT_SYNC_CONSENT] = enabled }
    }

    suspend fun setAutoScreenSpam(enabled: Boolean) {
        context.negmDataStore.edit { it[Keys.AUTO_SCREEN_SPAM] = enabled }
    }

    suspend fun setLocalOfflineMode(enabled: Boolean) {
        context.negmDataStore.edit { it[Keys.LOCAL_MODE] = enabled }
    }

    suspend fun setSignalingServerUrl(url: String) {
        context.negmDataStore.edit { it[Keys.SIGNALING_URL] = url.trim() }
    }

    suspend fun setSpeedDial(slot: Int, number: String) {
        context.negmDataStore.edit {
            when (slot) {
                1 -> it[Keys.SPEED_DIAL_1] = number.trim()
                2 -> it[Keys.SPEED_DIAL_2] = number.trim()
                3 -> it[Keys.SPEED_DIAL_3] = number.trim()
            }
        }
    }
}
