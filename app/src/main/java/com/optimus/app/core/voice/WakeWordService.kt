package com.optimus.app.core.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

class WakeWordService : Service() {

    private lateinit var voiceManager: VoiceManager
    private var isActive = false

    override fun onCreate() {
        super.onCreate()
        voiceManager = VoiceManager(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (!isActive) {
            isActive = true
            listenForWakeWord()
        }
        return START_STICKY
    }

    private fun listenForWakeWord() {
        if (!isActive) return
        voiceManager.startListening(
            onResult = { transcript ->
                val lower = transcript.lowercase()
                if (lower.contains("hey optimus") || lower.contains("wake up")) {
                    voiceManager.speak("Online. Awaiting your command.")
                    sendBroadcast(Intent(ACTION_WAKE_DETECTED).setPackage(packageName))
                }
                listenForWakeWord()
            },
            onError = {
                if (isActive) listenForWakeWord()
            }
        )
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Optimus Wake-Word Listener",
            NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("OPTIMUS Active")
            .setContentText("Listening for \"Hey Optimus\" or \"Wake up\"")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        isActive = false
        voiceManager.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "optimus_wake_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_WAKE_DETECTED = "com.optimus.app.WAKE_DETECTED"
    }
}
