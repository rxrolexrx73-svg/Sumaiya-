package com.byarthokobi.dsboly.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class VoiceRecognizerManager(
    private val context: Context,
    private val onResult: (String) -> Unit,
    private val onListeningState: (Boolean) -> Unit,
    private val onRmsChangedCallback: (Float) -> Unit,
    private val onErrorCallback: (String) -> Unit
) {
    private var speechRecognizer: SpeechRecognizer? = null

    fun startListening() {
        stopListening()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onErrorCallback("এই ডিভাইসে ভয়েস রিকগনিশন সাপোর্ট করছে না।")
            return
        }

        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = onListeningState(true)
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) = onRmsChangedCallback(rmsdB)
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() = onListeningState(false)

                override fun onError(error: Int) {
                    onListeningState(false)
                    if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        onErrorCallback("কথা স্পষ্ট শোনা যায়নি, আবার চেষ্টা করুন।")
                    }
                }

                override fun onResults(results: Bundle?) {
                    onListeningState(false)
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    if (!matches.isNullOrEmpty()) {
                        onResult(matches[0])
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_EXTRA_LANGUAGES, arrayOf("bn-BD", "en-US"))
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        speechRecognizer?.startListening(intent)
    }

    fun stopListening() {
        speechRecognizer?.destroy()
        speechRecognizer = null
        onListeningState(false)
    }
}
