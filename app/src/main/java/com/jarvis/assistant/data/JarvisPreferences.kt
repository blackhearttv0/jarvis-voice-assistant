package com.jarvis.assistant.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

object JarvisVoices {
    val ALL = listOf("Aoede", "Charon", "Kore", "Fenrir", "Puck", "Leda", "Orus", "Zephyr")
    val FEMALE = setOf("Kore", "Aoede", "Leda", "Zephyr")
    const val DEFAULT = "Kore"
}

class JarvisPreferences(context: Context) {
    private val masterKey = MasterKey.Builder(context.applicationContext)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        context.applicationContext,
        "jarvis_secure_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    var apiKey: String
        get() = prefs.getString(KEY_API_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_API_KEY, value.trim()).apply()

    var voiceName: String
        get() = prefs.getString(KEY_VOICE, JarvisVoices.DEFAULT) ?: JarvisVoices.DEFAULT
        set(value) {
            val valid = if (value in JarvisVoices.ALL) value else JarvisVoices.DEFAULT
            prefs.edit().putString(KEY_VOICE, valid).apply()
        }

    var wakeWordEnabled: Boolean
        get() = prefs.getBoolean(KEY_WAKE_WORD, true)
        set(value) = prefs.edit().putBoolean(KEY_WAKE_WORD, value).apply()

    var isDarkTheme: Boolean
        get() = prefs.getBoolean(KEY_DARK_THEME, true)
        set(value) = prefs.edit().putBoolean(KEY_DARK_THEME, value).apply()

    var userName: String
        get() = prefs.getString(KEY_USER_NAME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_USER_NAME, value.trim()).apply()

    var language: String
        get() = prefs.getString(KEY_LANGUAGE, "auto") ?: "auto"
        set(value) = prefs.edit().putString(KEY_LANGUAGE, value.trim().ifEmpty { "auto" }).apply()

    var batteryPromptShown: Boolean
        get() = prefs.getBoolean(KEY_BATTERY_PROMPT, false)
        set(value) = prefs.edit().putBoolean(KEY_BATTERY_PROMPT, value).apply()

    // Boss voice profile (lightweight pitch/energy signature)
    var bossVoiceEnrolled: Boolean
        get() = prefs.getBoolean(KEY_BOSS_ENROLLED, false)
        set(value) = prefs.edit().putBoolean(KEY_BOSS_ENROLLED, value).apply()

    var bossPitchHz: Float
        get() = prefs.getFloat(KEY_BOSS_PITCH, 0f)
        set(value) = prefs.edit().putFloat(KEY_BOSS_PITCH, value).apply()

    var bossZcr: Float
        get() = prefs.getFloat(KEY_BOSS_ZCR, 0f)
        set(value) = prefs.edit().putFloat(KEY_BOSS_ZCR, value).apply()

    var bossOnlyMode: Boolean
        get() = prefs.getBoolean(KEY_BOSS_ONLY, false)
        set(value) = prefs.edit().putBoolean(KEY_BOSS_ONLY, value).apply()

    var customSkills: String
        get() = prefs.getString(KEY_CUSTOM_SKILLS, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CUSTOM_SKILLS, value.trim()).apply()

    fun hasApiKey(): Boolean = apiKey.isNotBlank()

    fun maskedApiKey(): String {
        val k = apiKey
        return if (k.isBlank()) "not set" else "........" + k.takeLast(4)
    }

    companion object {
        private const val KEY_API_KEY = "gemini_api_key"
        private const val KEY_VOICE = "voice_name"
        private const val KEY_WAKE_WORD = "wake_word_enabled"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_BATTERY_PROMPT = "battery_prompt_shown"
        private const val KEY_BOSS_ENROLLED = "boss_voice_enrolled"
        private const val KEY_BOSS_PITCH = "boss_voice_pitch_hz"
        private const val KEY_BOSS_ZCR = "boss_voice_zcr"
        private const val KEY_BOSS_ONLY = "boss_only_mode"
        private const val KEY_CUSTOM_SKILLS = "custom_skills"
    }
}
