package com.optimus.app.core.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import com.optimus.app.MainActivity
import java.util.Locale

class WakeWordService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var audioManager: AudioManager? = null
    private var isRunning = false
    private var lastTriggerMs = 0L

    private val channelId = "optimus_wake_channel"
    private val notificationId = 1001

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        ensureChannel()
        startInForeground("Listening for wake word")
        isRunning = true
        scheduleRestart(400L)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        startInForeground("Listening for wake word")
        isRunning = true
        scheduleRestart(400L)
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        mainHandler.removeCallbacksAndMessages(null)
        setBeepMuted(false)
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

    private fun setBeepMuted(mute: Boolean) {
        try {
            val direction = if (mute) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE
            audioManager?.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, direction, 0)
            audioManager?.adjustStreamVolume(AudioManager.STREAM_SYSTEM, direction, 0)
        } catch (_: Exception) {
            // Some Funtouch OS versions restrict muting system streams without DND access
        }
    }

    private fun startWakeRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            startInForeground("Speech recognizer unavailable")
            scheduleRestart(3000L)
            return
        }

        try {
            recognizer?.destroy()
            setBeepMuted(true)

            recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        mainHandler.postDelayed({ setBeepMuted(false) }, 300L)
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
                        setBeepMuted(false)
                        checkWakePhrase(results)
                        scheduleRestart(600L)
                    }

                    override fun onError(error: Int) {
                        setBeepMuted(false)
                        startInForeground("Wake loop retrying ($error)")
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
            setBeepMuted(false)
            startInForeground("Wake loop error — retrying")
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
                setBeepMuted(false)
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
    }
}
