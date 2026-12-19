package com.optimus.app.core.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.optimus.app.MainActivity
import java.util.Locale

class WakeWordService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var isRunning = false
    private var isPausedForCommand = false
    private var lastTriggerMs = 0L

    private val channelId = "optimus_wake_channel"
    private val notificationId = 1001

    private val controlReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PAUSE_WAKE -> {
                    isPausedForCommand = true
                    mainHandler.removeCallbacksAndMessages(null)
                    recognizer?.cancel()
                    recognizer?.destroy()
                    recognizer = null
                    startInForeground("Command mic active...")
                }
                ACTION_RESUME_WAKE -> {
                    isPausedForCommand = false
                    if (isRunning) {
                        startInForeground("Listening for wake word")
                        scheduleRestart(1200L)
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        val filter = IntentFilter().apply {
            addAction(ACTION_PAUSE_WAKE)
            addAction(ACTION_RESUME_WAKE)
        }
        ContextCompat.registerReceiver(
            this,
            controlReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        startInForeground("Listening for wake word")
        isRunning = true
        scheduleRestart(500L)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        startInForeground("Listening for wake word")
        isRunning = true
        if (!isPausedForCommand) {
            scheduleRestart(500L)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(controlReceiver) }
        recognizer?.destroy()
        recognizer = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun scheduleRestart(delayMs: Long) {
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({
            if (isRunning && !isPausedForCommand) {
                startWakeRecognizer()
            }
        }, delayMs)
    }

    private fun startWakeRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            startInForeground("Speech recognizer unavailable")
            scheduleRestart(3000L)
            return
        }

        try {
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        startInForeground("Listening for wake word")
                    }

                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}

                    override fun onPartialResults(partialResults: Bundle?) {
                        checkWakePhrase(partialResults)
                    }

                    override fun onResults(results: Bundle?) {
                        checkWakePhrase(results)
                        scheduleRestart(800L)
                    }

                    override fun onError(error: Int) {
                        if (isPausedForCommand) return
                        startInForeground("Wake retrying ($error)")
                        val delay = if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) 5000L else 1800L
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
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2500L)
            }
            recognizer?.startListening(intent)
        } catch (_: Exception) {
            scheduleRestart(2500L)
        }
    }

    private fun checkWakePhrase(bundle: Bundle?) {
        val phrases = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
        val combined = phrases.joinToString(" ").lowercase(Locale.getDefault())
        if (combined.contains("wake up") || combined.contains("optimus") || combined.contains("hello")) {
            val now = System.currentTimeMillis()
            if (now - lastTriggerMs > 4000L) {
                lastTriggerMs = now
                isPausedForCommand = true
                recognizer?.cancel()
                startInForeground("WAKE DETECTED — tap to open OPTIMUS")
                sendBroadcast(Intent(ACTION_WAKE_DETECTED).setPackage(packageName))
            }
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(
                NotificationChannel(channelId, "Optimus Wake Service", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun startInForeground(statusText: String) {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("OPTIMUS")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()

        startForeground(notificationId, notification)
    }

    companion object {
        const val ACTION_WAKE_DETECTED = "com.optimus.app.ACTION_WAKE_DETECTED"
        const val ACTION_PAUSE_WAKE = "com.optimus.app.ACTION_PAUSE_WAKE"
        const val ACTION_RESUME_WAKE = "com.optimus.app.ACTION_RESUME_WAKE"
    }
}
