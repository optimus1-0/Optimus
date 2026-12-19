package com.optimus.app.core.voice

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import com.optimus.app.core.ai.MemoryManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

class VoiceManager(
    private val context: Context,
    private val memoryManager: MemoryManager
) : TextToSpeech.OnInitListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var tts: TextToSpeech? = TextToSpeech(context, this)
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var mediaPlayer: MediaPlayer? = null

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val defaultVoiceId = "pNInz6obpgDQGcFmaJgB"

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
            val preferred = tts?.voices?.firstOrNull { v ->
                v.locale.language == "en" && !v.isNetworkConnectionRequired
            }
            if (preferred != null) {
                tts?.voice = preferred
            }
            tts?.setSpeechRate(0.96f)
            tts?.setPitch(0.94f)
            ttsReady = true
        }
    }

    fun startListening(
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        mainHandler.post {
            stopSpeaking()
            context.sendBroadcast(Intent(WakeWordService.ACTION_PAUSE_WAKE).setPackage(context.packageName))

            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                context.sendBroadcast(Intent(WakeWordService.ACTION_RESUME_WAKE).setPackage(context.packageName))
                onError("Speech recognition unavailable on this device.")
                return@post
            }

            try {
                speechRecognizer?.destroy()
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {}
                        override fun onBeginningOfSpeech() {}
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}
                        override fun onEndOfSpeech() {}

                        override fun onError(error: Int) {
                            context.sendBroadcast(Intent(WakeWordService.ACTION_RESUME_WAKE).setPackage(context.packageName))
                            val msg = when (error) {
                                SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                                SpeechRecognizer.ERROR_CLIENT -> "Mic busy, try again."
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Grant Microphone permission."
                                SpeechRecognizer.ERROR_NETWORK -> "Network error during speech."
                                SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Tap MIC again."
                                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Recognizer busy."
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech heard."
                                else -> "Mic error ($error)."
                            }
                            onError(msg)
                        }

                        override fun onResults(results: Bundle?) {
                            context.sendBroadcast(Intent(WakeWordService.ACTION_RESUME_WAKE).setPackage(context.packageName))
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            val text = matches?.firstOrNull().orEmpty().trim()
                            if (text.isNotEmpty()) {
                                onResult(text)
                            } else {
                                onError("No speech detected.")
                            }
                        }

                        override fun onPartialResults(partialResults: Bundle?) {}
                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2500L)
                }

                speechRecognizer?.startListening(intent)
            } catch (e: Exception) {
                context.sendBroadcast(Intent(WakeWordService.ACTION_RESUME_WAKE).setPackage(context.packageName))
                onError("Failed to start mic: ${e.message}")
            }
        }
    }

    fun speak(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return

        stopSpeaking()

        val elevenKey = memoryManager.getApiKey("elevenlabs")?.trim().orEmpty()
        if (elevenKey.isNotEmpty()) {
            scope.launch {
                val ok = speakWithElevenLabs(elevenKey, clean)
                if (!ok) {
                    speakWithAndroidTts(clean)
                }
            }
        } else {
            speakWithAndroidTts(clean)
        }
    }

    private suspend fun speakWithElevenLabs(apiKey: String, text: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "https://api.elevenlabs.io/v1/text-to-speech/$defaultVoiceId"
                val json = JSONObject().apply {
                    put("text", text)
                    put("model_id", "eleven_turbo_v2_5")
                    put("voice_settings", JSONObject().apply {
                        put("stability", 0.35)
                        put("similarity_boost", 0.82)
                        put("style", 0.15)
                        put("use_speaker_boost", true)
                    })
                }

                val request = Request.Builder()
                    .url(url)
                    .addHeader("xi-api-key", apiKey)
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Accept", "audio/mpeg")
                    .post(json.toString().toRequestBody("application/json".toMediaType()))
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@runCatching false
                    val bytes = response.body?.bytes() ?: return@runCatching false
                    if (bytes.size < 256) return@runCatching false
                    val tempFile = File(context.cacheDir, "optimus_tts.mp3")
                    tempFile.writeBytes(bytes)

                    withContext(Dispatchers.Main) {
                        mediaPlayer?.release()
                        mediaPlayer = MediaPlayer().apply {
                            setDataSource(tempFile.absolutePath)
                            setOnCompletionListener {
                                it.release()
                                mediaPlayer = null
                            }
                            prepare()
                            start()
                        }
                    }
                    true
                }
            }.getOrDefault(false)
        }

    private fun speakWithAndroidTts(text: String) {
        mainHandler.post {
            if (ttsReady) {
                val preferred = tts?.voices?.firstOrNull { v ->
                    v.locale.language == "en" && !v.isNetworkConnectionRequired
                }
                if (preferred != null) {
                    tts?.voice = preferred
                }
                tts?.setSpeechRate(0.96f)
                tts?.setPitch(0.94f)
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "optimus_utterance")
            }
        }
    }

    fun stopSpeaking() {
        mainHandler.post {
            try {
                tts?.stop()
                mediaPlayer?.let {
                    if (it.isPlaying) it.stop()
                    it.release()
                }
                mediaPlayer = null
            } catch (_: Exception) {
            }
        }
    }

    fun release() {
        mainHandler.post {
            stopSpeaking()
            speechRecognizer?.destroy()
            speechRecognizer = null
            tts?.shutdown()
            tts = null
        }
    }
}
