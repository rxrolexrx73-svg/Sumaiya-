package com.byarthokobi.dsboly.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class UserPreferences(context: Context) {
    private val appContext = context.applicationContext

    private val sharedPrefs: SharedPreferences = createSafePrefs(appContext)

    private fun createSafePrefs(ctx: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(ctx)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            EncryptedSharedPreferences.create(
                ctx,
                "ds_boly_secure_prefs",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            ctx.getSharedPreferences("ds_boly_fallback_prefs", Context.MODE_PRIVATE)
        }
    }

    var apiKey: String
        get() = try {
            sharedPrefs.getString("gemini_api_key", "") ?: ""
        } catch (_: Exception) {
            ""
        }
        set(value) {
            try {
                sharedPrefs.edit().putString("gemini_api_key", value.trim()).apply()
            } catch (_: Exception) {
            }
        }

    var selectedVoice: String // "সুমাইয়া" or "আতিক"
        get() = try {
            sharedPrefs.getString("selected_voice", "সুমাইয়া") ?: "সুমাইয়া"
        } catch (_: Exception) {
            "সুমাইয়া"
        }
        set(value) {
            try {
                sharedPrefs.edit().putString("selected_voice", value).apply()
            } catch (_: Exception) {
            }
        }

    var isDarkMode: Boolean
        get() = try {
            sharedPrefs.getBoolean("dark_mode", true)
        } catch (_: Exception) {
            true
        }
        set(value) {
            try {
                sharedPrefs.edit().putBoolean("dark_mode", value).apply()
            } catch (_: Exception) {
            }
        }

    var isAlwaysReadyEnabled: Boolean
        get() = try {
            sharedPrefs.getBoolean("always_ready", false)
        } catch (_: Exception) {
            false
        }
        set(value) {
            try {
                sharedPrefs.edit().putBoolean("always_ready", value).apply()
            } catch (_: Exception) {
            }
        }
}
