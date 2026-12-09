package com.byarthokobi.dsboly.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class UserPreferences(context: Context) {
    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val sharedPrefs = EncryptedSharedPreferences.create(
        context,
        "ds_boly_secure_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    var apiKey: String
        get() = sharedPrefs.getString("gemini_api_key", "") ?: ""
        set(value) = sharedPrefs.edit().putString("gemini_api_key", value.trim()).apply()

    var selectedVoice: String // "সুমাইয়া" or "আতিক"
        get() = sharedPrefs.getString("selected_voice", "সুমাইয়া") ?: "সুমাইয়া"
        set(value) = sharedPrefs.edit().putString("selected_voice", value).apply()

    var isDarkMode: Boolean
        get() = sharedPrefs.getBoolean("dark_mode", true)
        set(value) = sharedPrefs.edit().putBoolean("dark_mode", value).apply()

    var isAlwaysReadyEnabled: Boolean
        get() = sharedPrefs.getBoolean("always_ready", false)
        set(value) = sharedPrefs.edit().putBoolean("always_ready", value).apply()
}
