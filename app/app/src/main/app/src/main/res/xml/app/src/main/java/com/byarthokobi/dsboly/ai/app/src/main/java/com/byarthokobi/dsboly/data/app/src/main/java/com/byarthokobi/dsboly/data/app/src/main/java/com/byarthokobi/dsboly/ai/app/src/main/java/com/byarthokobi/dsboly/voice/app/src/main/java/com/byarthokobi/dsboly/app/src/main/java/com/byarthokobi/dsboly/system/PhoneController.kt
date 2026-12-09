package com.byarthokobi.dsboly.system

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.telephony.SmsManager
import androidx.core.content.ContextCompat

class PhoneController(private val context: Context) {

    fun openApp(appName: String): String {
        val lower = appName.lowercase()
        val packageMap = mapOf(
            "youtube" to "com.google.android.youtube",
            "ইউটিউব" to "com.google.android.youtube",
            "facebook" to "com.facebook.katana",
            "ফেসবুক" to "com.facebook.katana",
            "whatsapp" to "com.whatsapp",
            "হোয়াটসঅ্যাপ" to "com.whatsapp",
            "chrome" to "com.android.chrome",
            "ক্রোম" to "com.android.chrome",
            "messenger" to "com.facebook.orca",
            "instagram" to "com.instagram.android"
        )

        if (lower.contains("camera") || lower.contains("ক্যামেরা")) {
            val camIntent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(camIntent)
            return "ক্যামেরা চালু করা হয়েছে।"
        }

        val targetPkg = packageMap.entries.firstOrNull { lower.contains(it.key) }?.value
        if (targetPkg != null) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(targetPkg)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                return "$appName চালু করা হয়েছে।"
            }
        }

        // ইনস্টল করা সব অ্যাপ থেকে নাম মিলিয়ে খোঁজা
        val pm = context.packageManager
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        for (app in apps) {
            val label = pm.getApplicationLabel(app).toString().lowercase()
            if (label.contains(lower)) {
                val intent = pm.getLaunchIntentForPackage(app.packageName)
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    return "${pm.getApplicationLabel(app)} চালু করা হয়েছে।"
                }
            }
        }
        return "দুঃখিত, ফোনে $appName অ্যাপটি খুঁজে পাওয়া যায়নি।"
    }

    fun toggleFlashlight(turnOn: Boolean): String {
        return try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cameraManager.cameraIdList[0]
            cameraManager.setTorchMode(cameraId, turnOn)
            if (turnOn) "ফ্ল্যাশলাইট চালু করা হয়েছে।" else "ফ্ল্যাশলাইট বন্ধ করা হয়েছে।"
        } catch (e: Exception) {
            "ফ্ল্যাশলাইট নিয়ন্ত্রণ করতে সমস্যা হচ্ছে।"
        }
    }

    fun controlVolume(action: String): String {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        when (action.uppercase()) {
            "UP" -> audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            "DOWN" -> audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            "MUTE" -> audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
            "MAX" -> {
                val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, max, AudioManager.FLAG_SHOW_UI)
            }
        }
        return "ভলিউম পরিবর্তন করা হয়েছে।"
    }

    fun setAlarm(timeStr: String, label: String): String {
        return try {
            val parts = timeStr.split(":")
            val hour = parts[0].toInt()
            val minute = parts[1].toInt()
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "ᴰˢ⸙B〄LY Alarm" })
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "$hour টা $minute মিনিটে অ্যালার্ম সেট করা হয়েছে।"
        } catch (e: Exception) {
            "অ্যালার্ম সেট করতে সঠিক সময় বলুন।"
        }
    }

    @SuppressLint("Range")
    fun resolveContactNumber(query: String): Pair<String, String>? {
        if (query.all { it.isDigit() || it == '+' }) return Pair(query, query)
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        val cursor = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$query%"),
            null
        )
        cursor?.use {
            if (it.moveToFirst()) {
                val name = it.getString(it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME))
                val number = it.getString(it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER))
                return Pair(name, number)
            }
        }
        return null
    }

    fun executeCall(number: String): String {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            return "ফোন কল করার অনুমতি দেওয়া নেই।"
        }
        val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$number")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return "$number নম্বরে কল করা হচ্ছে।"
    }

    fun executeSms(number: String, message: String): String {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return "SMS পাঠানোর অনুমতি দেওয়া নেই।"
        }
        val smsManager = context.getSystemService(SmsManager::class.java)
        smsManager.sendTextMessage(number, null, message, null, null)
        return "$number নম্বরে মেসেজ পাঠানো হয়েছে।"
    }

    fun openSystemSettings(settingType: String): String {
        val action = when (settingType.uppercase()) {
            "WIFI" -> Settings.Panel.ACTION_WIFI
            "BLUETOOTH" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "DISPLAY" -> Settings.ACTION_DISPLAY_SETTINGS
            "BATTERY" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        context.startActivity(intent)
        return "$settingType সেটিংস খোলা হয়েছে।"
    }
}
