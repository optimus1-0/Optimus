package com.optimus.app.core.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import java.util.Locale

class WakeWordService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var isRunning = false
    private var lastTriggerMs = 0L

    override fun onCreate() {
        super.onCreate()
        startInForeground()
        isRunning = true
        scheduleRestart(400L)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startInForeground()
        isRunning = true
        scheduleRestart(400L)
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        mainHandler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        recognizer = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun scheduleRestart(delayMs: Long) {
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({
            if (isRunning) startWakeRecognizer()
        }, delayMs)
    }

    private fun startWakeRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            scheduleRestart(3000L)
            return
        }

        try {
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}

                    override fun onPartialResults(partialResults: Bundle?) {
                        checkWakePhrase(partialResults)
                    }

                    override fun onResults(results: Bundle?) {
                        checkWakePhrase(results)
                        scheduleRestart(600L)
                    }

                    override fun onError(error: Int) {
                        val delay = if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) 5000L else 1200L
                        scheduleRestart(delay)
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 2)
            }
            recognizer?.startListening(intent)
        } catch (_: Exception) {
            scheduleRestart(2000L)
        }
    }

    private fun checkWakePhrase(bundle: Bundle?) {
        val phrases = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
        val combined = phrases.joinToString(" ").lowercase(Locale.getDefault())
        if (combined.contains("wake up") || combined.contains("optimus") || combined.contains("jarvis")) {
            val now = System.currentTimeMillis()
            if (now - lastTriggerMs > 3500L) {
                lastTriggerMs = now
                sendBroadcast(Intent(ACTION_WAKE_DETECTED).setPackage(packageName))
            }
        }
    }

    private fun startInForeground() {
        val channelId = "optimus_wake_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(
                NotificationChannel(channelId, "Optimus Wake Service", NotificationManager.IMPORTANCE_LOW)
            )
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("OPTIMUS")
            .setContentText("Listening for wake word")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()

        startForeground(1001, notification)
    }

    companion object {
        const val ACTION_WAKE_DETECTED = "com.optimus.app.ACTION_WAKE_DETECTED"
    }
}
