package com.optimus.app.core.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.optimus.app.core.ai.MemoryManager

class WakeWordService : Service() {

    private lateinit var memoryManager: MemoryManager
    private lateinit var voiceManager: VoiceManager

    override fun onCreate() {
        super.onCreate()
        memoryManager = MemoryManager(this)
        voiceManager = VoiceManager(this, memoryManager)
        startInForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startInForeground()
        return START_STICKY
    }

    override fun onDestroy() {
        voiceManager.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startInForeground() {
        val channelId = "optimus_wake_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                channelId,
                "Optimus Wake Service",
                NotificationManager.IMPORTANCE_LOW
            )
            manager?.createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("OPTIMUS")
            .setContentText("Wake word service active")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()

        startForeground(1001, notification)
    }

    companion object {
        const val ACTION_WAKE_DETECTED = "com.optimus.app.ACTION_WAKE_DETECTED"
    }
}
