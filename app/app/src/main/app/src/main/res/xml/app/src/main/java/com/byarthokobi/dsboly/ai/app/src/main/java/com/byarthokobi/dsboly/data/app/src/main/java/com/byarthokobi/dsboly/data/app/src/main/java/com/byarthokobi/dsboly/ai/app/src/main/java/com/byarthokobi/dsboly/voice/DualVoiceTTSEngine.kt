package com.byarthokobi.dsboly.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

class DualVoiceTTSEngine(
    context: Context,
    private val onSpeakingStateChanged: (Boolean) -> Unit
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech = TextToSpeech(context.applicationContext, this)
    private var isReady = false
    private var currentPersona = "সুমাইয়া"

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val banglaLocale = Locale("bn", "BD")
            val result = tts.setLanguage(banglaLocale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(Locale("bn", "IN"))
            }
            isReady = true
            applyPersonaVoice(currentPersona)

            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = onSpeakingStateChanged(true)
                override fun onDone(utteranceId: String?) = onSpeakingStateChanged(false)
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) = onSpeakingStateChanged(false)
            })
        }
    }

    fun applyPersonaVoice(personaName: String) {
        currentPersona = personaName
        if (!isReady) return

        val voices = tts.voices ?: emptySet()
        val banglaVoices = voices.filter { it.locale.language == "bn" }

        if (personaName == "সুমাইয়া") {
            // নারী কণ্ঠের জন্য মিষ্টি পিচ ও বাংলা ফিমেল ভয়েস খোঁজা
            val femaleVoice = banglaVoices.firstOrNull {
                it.name.contains("female", true) || it.name.contains("bn-bd-x-ban", true) || it.name.contains("bn-in-x-bnf", true)
            }
            if (femaleVoice != null) tts.voice = femaleVoice
            tts.setPitch(1.12f)
            tts.setSpeechRate(0.98f)
        } else {
            // আতিক (পুরুষ কণ্ঠ) এর জন্য গম্ভীর ও আত্মবিশ্বাসী পিচ
            val maleVoice = banglaVoices.firstOrNull {
                it.name.contains("male", true) || it.name.contains("bn-in-x-bnm", true) || it.name.contains("bn-bd-x-bam", true)
            }
            if (maleVoice != null) tts.voice = maleVoice
            tts.setPitch(0.84f)
            tts.setSpeechRate(1.0f)
        }
    }

    fun speak(text: String, personaName: String) {
        if (!isReady) return
        applyPersonaVoice(personaName)
        val cleanSpeech = text.replace("ᴰˢ⸙B〄LY", "ডি এস বলি")
            .replace("*", "")
            .replace("#", "")
        tts.speak(cleanSpeech, TextToSpeech.QUEUE_FLUSH, null, "BOLY_UTTERANCE")
    }

    fun stop() {
        if (isReady) {
            tts.stop()
            onSpeakingStateChanged(false)
        }
    }

    fun shutdown() {
        tts.shutdown()
    }
}
