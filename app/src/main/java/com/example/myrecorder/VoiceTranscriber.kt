package com.example.myrecorder

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class VoiceTranscriber(private val context: Context) {

    interface Callback {
        fun onReadyForSpeech()
        fun onRmsChanged(rmsdB: Float)
        fun onPartialResults(partialText: String)
        fun onResults(transcribedText: String)
        fun onError(errorDescription: String)
    }

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private var isStoppingOrCancelled = false

    fun isListening(): Boolean = isListening

    fun startListening(callback: Callback) {
        isStoppingOrCancelled = false
        AppLogger.i("VoiceTranscriber", "startListening requested")
        startListeningInternal(callback = callback)
    }

    private fun startListeningInternal(callback: Callback) {
        cleanUpSpeechRecognizer()

        val appContext = context.applicationContext ?: context
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            val msg = "Speech recognition is not available on this device."
            AppLogger.e("VoiceTranscriber", msg)
            callback.onError(msg)
            return
        }

        try {
            AppLogger.d("VoiceTranscriber", "Creating SpeechRecognizer instance with ApplicationContext")
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
        } catch (e: Exception) {
            val msg = "Failed to create SpeechRecognizer: ${e.message}"
            AppLogger.e("VoiceTranscriber", msg, e)
            callback.onError(msg)
            return
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-US")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                AppLogger.d("VoiceTranscriber", "onReadyForSpeech")
                isListening = true
                callback.onReadyForSpeech()
            }

            override fun onBeginningOfSpeech() {
                AppLogger.d("VoiceTranscriber", "onBeginningOfSpeech")
            }

            override fun onRmsChanged(rmsdB: Float) {
                callback.onRmsChanged(rmsdB)
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                AppLogger.d("VoiceTranscriber", "onEndOfSpeech")
                isListening = false
            }

            override fun onError(error: Int) {
                isListening = false
                val errorMsg = getErrorMessage(error)
                AppLogger.w("VoiceTranscriber", "onError received: code=$error ($errorMsg), isStoppingOrCancelled=$isStoppingOrCancelled")

                if (isStoppingOrCancelled) {
                    AppLogger.d("VoiceTranscriber", "Ignoring onError callback because session was explicitly stopped/cancelled.")
                    destroy()
                    return
                }

                callback.onError(errorMsg)
                destroy()
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = matches?.firstOrNull()?.trim()
                AppLogger.i("VoiceTranscriber", "onResults received: \"$text\"")

                if (isStoppingOrCancelled) {
                    AppLogger.d("VoiceTranscriber", "Session was cancelled; ignoring onResults.")
                    destroy()
                    return
                }

                if (!text.isNullOrEmpty()) {
                    callback.onResults(text)
                } else {
                    callback.onError("No speech recognized. Please try again.")
                }
                destroy()
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (isStoppingOrCancelled) return
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = matches?.firstOrNull()?.trim()
                if (!text.isNullOrEmpty()) {
                    AppLogger.d("VoiceTranscriber", "onPartialResults: \"$text\"")
                    callback.onPartialResults(text)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        try {
            AppLogger.d("VoiceTranscriber", "Invoking SpeechRecognizer.startListening()")
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            AppLogger.e("VoiceTranscriber", "Exception starting speech recognizer: ${e.message}", e)
            callback.onError("Failed to start speech recognizer: ${e.message}")
        }
    }

    fun stopListening() {
        AppLogger.i("VoiceTranscriber", "stopListening() called (isListening=$isListening)")
        isStoppingOrCancelled = true
        if (isListening) {
            try {
                speechRecognizer?.stopListening()
            } catch (e: Exception) {
                AppLogger.w("VoiceTranscriber", "Exception in stopListening(): ${e.message}")
            }
            isListening = false
        }
    }

    private fun cleanUpSpeechRecognizer() {
        if (speechRecognizer != null) {
            try {
                AppLogger.d("VoiceTranscriber", "Cancelling and destroying existing SpeechRecognizer instance")
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            } catch (e: Exception) {
                AppLogger.w("VoiceTranscriber", "Error cancelling/destroying SpeechRecognizer: ${e.message}")
            }
            speechRecognizer = null
        }
    }

    fun destroy() {
        AppLogger.i("VoiceTranscriber", "destroy() called")
        isListening = false
        isStoppingOrCancelled = true
        cleanUpSpeechRecognizer()
    }

    private fun getErrorMessage(errorCode: Int): String {
        return when (errorCode) {
            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
            SpeechRecognizer.ERROR_CLIENT -> "Speech recognition client error"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
            SpeechRecognizer.ERROR_NETWORK -> "Network error"
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout"
            SpeechRecognizer.ERROR_NO_MATCH -> "No speech recognized. Speak clearly."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Recognition service busy. Try again."
            SpeechRecognizer.ERROR_SERVER -> "Server error"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech input detected"
            11 -> "Speech service disconnected. Retrying..."
            12 -> "Language not supported on device"
            13 -> "Offline speech model unavailable"
            14 -> "Cannot check speech support"
            else -> "Speech recognition error ($errorCode)"
        }
    }
}
