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
    // Appearance & Language
    val darkMode: Boolean = true,
    val languageCode: String = "ar",
    val hapticFeedbackEnabled: Boolean = true,
    val compactCards: Boolean = false,

    // My Account
    val userDisplayName: String = "",
    val userStatusMessage: String = "Available on NEGM CONNECT",
    val userCustomPhotoUri: String = "",

    // Privacy & Security
    val aiSummaryConsent: Boolean = true,
    val contactSyncConsent: Boolean = false,
    val autoScreenSpam: Boolean = true,
    val appLockEnabled: Boolean = false,
    val shareAvailability: Boolean = true,
    val hideCallerIdOutgoing: Boolean = false,

    // Notifications
    val missedCallNotifications: Boolean = true,
    val spamAlertsEnabled: Boolean = true,
    val ringVibrateEnabled: Boolean = true,
    val messageSoundEnabled: Boolean = true,

    // Call & Speed Dial Settings
    val autoSpeakerOnPickup: Boolean = false,
    val flashOnRing: Boolean = false,
    val quickReplyTemplate: String = "في اجتماع الآن، سأتصل بك لاحقاً",
    val speedDial1: String = "",
    val speedDial2: String = "",
    val speedDial3: String = "",

    // Video Settings
    val defaultVideoQuality: String = "720P",
    val mirrorFrontCamera: Boolean = true,
    val hdVoipBandwidth: Boolean = true,

    // Voice Studio Defaults
    val defaultVoiceEffect: String = "NONE",
    val voiceNoiseReduction: Boolean = true,
    val voiceEnhancement: Boolean = true,

    // Caller ID Rules
    val screenUnknownCallers: Boolean = false,
    val showSuspiciousBanner: Boolean = true,
    val autoBlockTopSpammers: Boolean = false,

    // AI Assistant
    val aiAutoDetectPhishing: Boolean = true,

    // Network & Mode
    val localOfflineMode: Boolean = false,
    val signalingServerUrl: String = BuildConfig.NEGM_SIGNALING_URL.ifBlank { "wss://negm-connect-signaling.example.com/ws" }
)

class UserPreferences(private val context: Context) {

    private object Keys {
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val LANGUAGE = stringPreferencesKey("language_code")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val COMPACT_CARDS = booleanPreferencesKey("compact_cards")

        val USER_DISPLAY_NAME = stringPreferencesKey("user_display_name")
        val USER_STATUS_MSG = stringPreferencesKey("user_status_message")
        val USER_PHOTO_URI = stringPreferencesKey("user_photo_uri")

        val AI_CONSENT = booleanPreferencesKey("ai_summary_consent")
        val CONTACT_SYNC_CONSENT = booleanPreferencesKey("contact_sync_consent")
        val AUTO_SCREEN_SPAM = booleanPreferencesKey("auto_screen_spam")
        val APP_LOCK = booleanPreferencesKey("app_lock_enabled")
        val SHARE_AVAILABILITY = booleanPreferencesKey("share_availability")
        val HIDE_CALLER_ID = booleanPreferencesKey("hide_caller_id")

        val MISSED_CALL_NOTIFS = booleanPreferencesKey("missed_call_notifs")
        val SPAM_ALERTS = booleanPreferencesKey("spam_alerts")
        val RING_VIBRATE = booleanPreferencesKey("ring_vibrate")
        val MSG_SOUND = booleanPreferencesKey("msg_sound")

        val AUTO_SPEAKER = booleanPreferencesKey("auto_speaker")
        val FLASH_ON_RING = booleanPreferencesKey("flash_on_ring")
        val QUICK_REPLY_TEMPLATE = stringPreferencesKey("quick_reply_template")
        val SPEED_DIAL_1 = stringPreferencesKey("speed_dial_1")
        val SPEED_DIAL_2 = stringPreferencesKey("speed_dial_2")
        val SPEED_DIAL_3 = stringPreferencesKey("speed_dial_3")

        val VIDEO_QUALITY = stringPreferencesKey("video_quality")
        val MIRROR_FRONT_CAM = booleanPreferencesKey("mirror_front_cam")
        val HD_VOIP_BW = booleanPreferencesKey("hd_voip_bw")

        val DEFAULT_VOICE_FX = stringPreferencesKey("default_voice_fx")
        val VOICE_NOISE_REDUCTION = booleanPreferencesKey("voice_noise_reduction")
        val VOICE_ENHANCEMENT = booleanPreferencesKey("voice_enhancement")

        val SCREEN_UNKNOWN = booleanPreferencesKey("screen_unknown")
        val SHOW_SUSPICIOUS_BANNER = booleanPreferencesKey("show_suspicious_banner")
        val AUTO_BLOCK_TOP_SPAMMERS = booleanPreferencesKey("auto_block_top_spammers")

        val AI_AUTO_PHISHING = booleanPreferencesKey("ai_auto_phishing")

        val LOCAL_MODE = booleanPreferencesKey("local_offline_mode")
        val SIGNALING_URL = stringPreferencesKey("signaling_server_url")
    }

    val settingsFlow: Flow<NegmSettings> = context.negmDataStore.data.map { prefs ->
        NegmSettings(
            darkMode = prefs[Keys.DARK_MODE] ?: true,
            languageCode = prefs[Keys.LANGUAGE] ?: "ar",
            hapticFeedbackEnabled = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            compactCards = prefs[Keys.COMPACT_CARDS] ?: false,
            userDisplayName = prefs[Keys.USER_DISPLAY_NAME] ?: "",
            userStatusMessage = prefs[Keys.USER_STATUS_MSG] ?: "Available on NEGM CONNECT",
            userCustomPhotoUri = prefs[Keys.USER_PHOTO_URI] ?: "",
            aiSummaryConsent = prefs[Keys.AI_CONSENT] ?: true,
            contactSyncConsent = prefs[Keys.CONTACT_SYNC_CONSENT] ?: false,
            autoScreenSpam = prefs[Keys.AUTO_SCREEN_SPAM] ?: true,
            appLockEnabled = prefs[Keys.APP_LOCK] ?: false,
            shareAvailability = prefs[Keys.SHARE_AVAILABILITY] ?: true,
            hideCallerIdOutgoing = prefs[Keys.HIDE_CALLER_ID] ?: false,
            missedCallNotifications = prefs[Keys.MISSED_CALL_NOTIFS] ?: true,
            spamAlertsEnabled = prefs[Keys.SPAM_ALERTS] ?: true,
            ringVibrateEnabled = prefs[Keys.RING_VIBRATE] ?: true,
            messageSoundEnabled = prefs[Keys.MSG_SOUND] ?: true,
            autoSpeakerOnPickup = prefs[Keys.AUTO_SPEAKER] ?: false,
            flashOnRing = prefs[Keys.FLASH_ON_RING] ?: false,
            quickReplyTemplate = prefs[Keys.QUICK_REPLY_TEMPLATE] ?: "في اجتماع الآن، سأتصل بك لاحقاً",
            speedDial1 = prefs[Keys.SPEED_DIAL_1] ?: "",
            speedDial2 = prefs[Keys.SPEED_DIAL_2] ?: "",
            speedDial3 = prefs[Keys.SPEED_DIAL_3] ?: "",
            defaultVideoQuality = prefs[Keys.VIDEO_QUALITY] ?: "720P",
            mirrorFrontCamera = prefs[Keys.MIRROR_FRONT_CAM] ?: true,
            hdVoipBandwidth = prefs[Keys.HD_VOIP_BW] ?: true,
            defaultVoiceEffect = prefs[Keys.DEFAULT_VOICE_FX] ?: "NONE",
            voiceNoiseReduction = prefs[Keys.VOICE_NOISE_REDUCTION] ?: true,
            voiceEnhancement = prefs[Keys.VOICE_ENHANCEMENT] ?: true,
            screenUnknownCallers = prefs[Keys.SCREEN_UNKNOWN] ?: false,
            showSuspiciousBanner = prefs[Keys.SHOW_SUSPICIOUS_BANNER] ?: true,
            autoBlockTopSpammers = prefs[Keys.AUTO_BLOCK_TOP_SPAMMERS] ?: false,
            aiAutoDetectPhishing = prefs[Keys.AI_AUTO_PHISHING] ?: true,
            localOfflineMode = prefs[Keys.LOCAL_MODE] ?: false,
            signalingServerUrl = prefs[Keys.SIGNALING_URL]
                ?: BuildConfig.NEGM_SIGNALING_URL.ifBlank { "wss://negm-connect-signaling.example.com/ws" }
        )
    }

    suspend fun setDarkMode(enabled: Boolean) = context.negmDataStore.edit { it[Keys.DARK_MODE] = enabled }
    suspend fun setLanguage(code: String) = context.negmDataStore.edit { it[Keys.LANGUAGE] = if (code == "ar") "ar" else "en" }
    suspend fun setHapticFeedback(enabled: Boolean) = context.negmDataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    suspend fun setCompactCards(enabled: Boolean) = context.negmDataStore.edit { it[Keys.COMPACT_CARDS] = enabled }

    suspend fun setUserProfileDetails(name: String, status: String) = context.negmDataStore.edit {
        it[Keys.USER_DISPLAY_NAME] = name.trim()
        it[Keys.USER_STATUS_MSG] = status.trim()
    }
    suspend fun setUserPhotoUri(uri: String) = context.negmDataStore.edit { it[Keys.USER_PHOTO_URI] = uri }

    suspend fun setAiConsent(enabled: Boolean) = context.negmDataStore.edit { it[Keys.AI_CONSENT] = enabled }
    suspend fun setContactSyncConsent(enabled: Boolean) = context.negmDataStore.edit { it[Keys.CONTACT_SYNC_CONSENT] = enabled }
    suspend fun setAutoScreenSpam(enabled: Boolean) = context.negmDataStore.edit { it[Keys.AUTO_SCREEN_SPAM] = enabled }
    suspend fun setAppLockEnabled(enabled: Boolean) = context.negmDataStore.edit { it[Keys.APP_LOCK] = enabled }
    suspend fun setShareAvailability(enabled: Boolean) = context.negmDataStore.edit { it[Keys.SHARE_AVAILABILITY] = enabled }
    suspend fun setHideCallerId(enabled: Boolean) = context.negmDataStore.edit { it[Keys.HIDE_CALLER_ID] = enabled }

    suspend fun setNotificationSettings(missed: Boolean, spam: Boolean, vibrate: Boolean, msgSound: Boolean) =
        context.negmDataStore.edit {
            it[Keys.MISSED_CALL_NOTIFS] = missed
            it[Keys.SPAM_ALERTS] = spam
            it[Keys.RING_VIBRATE] = vibrate
            it[Keys.MSG_SOUND] = msgSound
        }

    suspend fun setCallSettings(autoSpeaker: Boolean, flashOnRing: Boolean, quickReply: String) =
        context.negmDataStore.edit {
            it[Keys.AUTO_SPEAKER] = autoSpeaker
            it[Keys.FLASH_ON_RING] = flashOnRing
            it[Keys.QUICK_REPLY_TEMPLATE] = quickReply
        }

    suspend fun setVideoSettings(quality: String, mirrorFront: Boolean, hdBandwidth: Boolean) =
        context.negmDataStore.edit {
            it[Keys.VIDEO_QUALITY] = quality
            it[Keys.MIRROR_FRONT_CAM] = mirrorFront
            it[Keys.HD_VOIP_BW] = hdBandwidth
        }

    suspend fun setVoiceStudioDefaults(effect: String, noiseReduction: Boolean, voiceEnhancement: Boolean) =
        context.negmDataStore.edit {
            it[Keys.DEFAULT_VOICE_FX] = effect
            it[Keys.VOICE_NOISE_REDUCTION] = noiseReduction
            it[Keys.VOICE_ENHANCEMENT] = voiceEnhancement
        }

    suspend fun setCallerIdSettings(screenUnknown: Boolean, suspiciousBanner: Boolean, autoBlockTop: Boolean) =
        context.negmDataStore.edit {
            it[Keys.SCREEN_UNKNOWN] = screenUnknown
            it[Keys.SHOW_SUSPICIOUS_BANNER] = suspiciousBanner
            it[Keys.AUTO_BLOCK_TOP_SPAMMERS] = autoBlockTop
        }

    suspend fun setAiAutoPhishing(enabled: Boolean) = context.negmDataStore.edit { it[Keys.AI_AUTO_PHISHING] = enabled }
    suspend fun setLocalOfflineMode(enabled: Boolean) = context.negmDataStore.edit { it[Keys.LOCAL_MODE] = enabled }
    suspend fun setSignalingServerUrl(url: String) = context.negmDataStore.edit { it[Keys.SIGNALING_URL] = url.trim() }

    suspend fun setSpeedDial(slot: Int, number: String) = context.negmDataStore.edit {
        when (slot) {
            1 -> it[Keys.SPEED_DIAL_1] = number.trim()
            2 -> it[Keys.SPEED_DIAL_2] = number.trim()
            3 -> it[Keys.SPEED_DIAL_3] = number.trim()
        }
    }
}
