package com.byarthokobi.dsboly.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

class DualVoiceTTSEngine(
    context: Context,
    private val onSpeakingStateChanged: (Boolean) -> Unit
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isReady = false
    private var currentPersona = "সুমাইয়া"

    init {
        try {
            tts = TextToSpeech(context.applicationContext, this)
        } catch (_: Exception) {
            tts = null
            isReady = false
        }
    }

    override fun onInit(status: Int) {
        try {
            val engine = tts ?: return
            if (status == TextToSpeech.SUCCESS) {
                val banglaLocale = Locale("bn", "BD")
                val result = engine.setLanguage(banglaLocale)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(Locale("bn", "IN"))
                }
                isReady = true
                applyPersonaVoice(currentPersona)

                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        try {
                            onSpeakingStateChanged(true)
                        } catch (_: Exception) {
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        try {
                            onSpeakingStateChanged(false)
                        } catch (_: Exception) {
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        try {
                            onSpeakingStateChanged(false)
                        } catch (_: Exception) {
                        }
                    }
                })
            } else {
                isReady = false
            }
        } catch (_: Exception) {
            isReady = false
        }
    }

    fun applyPersonaVoice(personaName: String) {
        currentPersona = personaName
        val engine = tts ?: return
        if (!isReady) return

        try {
            val voices = engine.voices ?: emptySet()
            val banglaVoices = voices.filter { it.locale.language == "bn" }

            if (personaName == "সুমাইয়া") {
                val femaleVoice = banglaVoices.firstOrNull {
                    it.name.contains("female", true) ||
                        it.name.contains("bn-bd-x-ban", true) ||
                        it.name.contains("bn-in-x-bnf", true)
                }
                if (femaleVoice != null) engine.voice = femaleVoice
                engine.setPitch(1.12f)
                engine.setSpeechRate(0.98f)
            } else {
                val maleVoice = banglaVoices.firstOrNull {
                    it.name.contains("male", true) ||
                        it.name.contains("bn-in-x-bnm", true) ||
                        it.name.contains("bn-bd-x-bam", true)
                }
                if (maleVoice != null) engine.voice = maleVoice
                engine.setPitch(0.84f)
                engine.setSpeechRate(1.0f)
            }
        } catch (_: Exception) {
        }
    }

    fun speak(text: String, personaName: String) {
        val engine = tts ?: return
        if (!isReady || text.isBlank()) return

        try {
            applyPersonaVoice(personaName)
            val cleanSpeech = text.replace("ᴰˢ⸙B〄LY", "ডি এস বলি")
                .replace("*", "")
                .replace("#", "")
            engine.speak(cleanSpeech, TextToSpeech.QUEUE_FLUSH, null, "BOLY_UTTERANCE")
        } catch (_: Exception) {
        }
    }

    fun stop() {
        try {
            if (isReady) {
                tts?.stop()
            }
            onSpeakingStateChanged(false)
        } catch (_: Exception) {
        }
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        } finally {
            isReady = false
            tts = null
        }
    }
}
