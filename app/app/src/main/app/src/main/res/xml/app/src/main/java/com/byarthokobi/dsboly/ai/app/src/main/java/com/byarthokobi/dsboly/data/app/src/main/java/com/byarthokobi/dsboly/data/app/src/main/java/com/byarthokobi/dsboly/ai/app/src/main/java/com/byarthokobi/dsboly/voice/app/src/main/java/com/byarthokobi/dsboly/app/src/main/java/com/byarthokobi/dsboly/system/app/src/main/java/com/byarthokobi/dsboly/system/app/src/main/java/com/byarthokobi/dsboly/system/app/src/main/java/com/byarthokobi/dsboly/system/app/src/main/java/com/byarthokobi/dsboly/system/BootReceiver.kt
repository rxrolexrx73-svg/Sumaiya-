package com.byarthokobi.dsboly.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.byarthokobi.dsboly.data.UserPreferences

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val prefs = UserPreferences(context)
            if (prefs.isAlwaysReadyEnabled) {
                val serviceIntent = Intent(context, AlwaysReadyService::class.java)
                ContextCompat.startForegroundService(context, serviceIntent)
            }
        }
    }
}
