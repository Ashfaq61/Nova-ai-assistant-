package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.local.PreferredAiLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class VoiceUiStatus(
    val ttsReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val sttSupported: Boolean = false,
    val isListening: Boolean = false,
    val partialTranscript: String = "",
    val statusNote: String = "Voice idle",
)

class NovaVoiceAssistant(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext

    private val sttAvailable: Boolean = runCatching {
        SpeechRecognizer.isRecognitionAvailable(appContext)
    }.getOrDefault(false)

    private val _status = MutableStateFlow(
        VoiceUiStatus(
            sttSupported = sttAvailable,
            statusNote = if (sttAvailable) "Voice ready" else "Speech recognition unsupported on this device",
        ),
    )
    val status: StateFlow<VoiceUiStatus> = _status.asStateFlow()

    private var tts: TextToSpeech? = runCatching {
        TextToSpeech(appContext, this)
    }.onFailure { err ->
        Log.w(TAG, "TextToSpeech init unavailable: ${err.message}")
    }.getOrNull()

    private var speechRecognizer: SpeechRecognizer? = null

    override fun onInit(statusCode: Int) {
        val ready = statusCode == TextToSpeech.SUCCESS
        if (ready) {
            runCatching {
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _status.value = _status.value.copy(isSpeaking = true, statusNote = "Speaking reply...")
                    }

                    override fun onDone(utteranceId: String?) {
                        _status.value = _status.value.copy(isSpeaking = false, statusNote = "Voice ready")
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _status.value = _status.value.copy(isSpeaking = false, statusNote = "TTS playback error")
                    }
                })
            }
        }
        _status.value = _status.value.copy(
            ttsReady = ready,
            statusNote = if (ready) _status.value.statusNote else "Text-to-Speech unavailable on device",
        )
    }

    fun speak(text: String, language: PreferredAiLanguage) {
        val engine = tts
        if (engine == null || !_status.value.ttsReady) {
            _status.value = _status.value.copy(statusNote = "Text-to-Speech engine not ready on this device.")
            return
        }
        val clean = text.trim()
        if (clean.isBlank()) return

        val targetLocale = when (language) {
            PreferredAiLanguage.ENGLISH -> Locale.US
            PreferredAiLanguage.ROMAN_URDU, PreferredAiLanguage.URDU -> Locale.forLanguageTag("ur-PK")
        }
        val langResult = runCatching { engine.setLanguage(targetLocale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            runCatching { engine.setLanguage(Locale.US) }
        }
        runCatching {
            engine.speak(clean.take(1500), TextToSpeech.QUEUE_FLUSH, null, "nova_${System.currentTimeMillis()}")
        }.onFailure { err ->
            _status.value = _status.value.copy(isSpeaking = false, statusNote = "TTS error: ${err.message}")
        }
    }

    fun stopSpeaking() {
        runCatching { tts?.stop() }
        _status.value = _status.value.copy(isSpeaking = false, statusNote = "Voice stopped")
    }

    fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun startListening(
        language: PreferredAiLanguage,
        onFinalResult: (String) -> Unit,
    ) {
        if (!sttAvailable) {
            _status.value = _status.value.copy(
                sttSupported = false,
                isListening = false,
                statusNote = "Voice input unsupported on this device (no SpeechRecognizer service).",
            )
            return
        }
        if (!hasRecordAudioPermission()) {
            _status.value = _status.value.copy(
                isListening = false,
                statusNote = "Microphone permission required for voice input.",
            )
            return
        }

        stopListening()
        runCatching {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _status.value = _status.value.copy(
                        isListening = true,
                        partialTranscript = "",
                        statusNote = "Listening...",
                    )
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    _status.value = _status.value.copy(isListening = false, statusNote = "Processing speech...")
                }

                override fun onError(error: Int) {
                    _status.value = _status.value.copy(
                        isListening = false,
                        statusNote = "Voice input error ($error) — type message or retry.",
                    )
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val best = matches.firstOrNull()?.trim().orEmpty()
                    _status.value = _status.value.copy(
                        isListening = false,
                        partialTranscript = best,
                        statusNote = if (best.isNotBlank()) "Captured speech" else "No speech detected",
                    )
                    if (best.isNotBlank()) onFinalResult(best)
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull().orEmpty()
                    if (partial.isNotBlank()) {
                        _status.value = _status.value.copy(partialTranscript = partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE,
                    if (language == PreferredAiLanguage.URDU) "ur-PK" else "en-US",
                )
            }
            recognizer.startListening(intent)
        }.onFailure { err ->
            _status.value = _status.value.copy(
                isListening = false,
                statusNote = "Unable to start SpeechRecognizer: ${err.message}",
            )
        }
    }

    fun stopListening() {
        runCatching {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
        _status.value = _status.value.copy(isListening = false)
    }

    fun release() {
        stopSpeaking()
        stopListening()
        runCatching { tts?.shutdown() }
        tts = null
    }

    companion object {
        private const val TAG = "NovaVoiceAssistant"
    }
}
