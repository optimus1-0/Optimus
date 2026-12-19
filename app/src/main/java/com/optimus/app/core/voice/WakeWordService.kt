package com.optimus.app.core.voice

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.optimus.app.MainActivity
import kotlin.math.sqrt

class WakeWordService : Service() {

    private var audioRecord: AudioRecord? = null
    private var listeningThread: Thread? = null
    @Volatile private var isRunning = false
    @Volatile private var isPausedForCommand = false
    private var lastTriggerMs = 0L

    private val channelId = "optimus_wake_channel"
    private val notificationId = 1001

    private val sampleRate = 16000
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT

    private val controlReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PAUSE_WAKE -> {
                    isPausedForCommand = true
                    stopAudioStream()
                    startInForeground("Command mic active...")
                }
                ACTION_RESUME_WAKE -> {
                    isPausedForCommand = false
                    if (isRunning) {
                        startInForeground("Silent wake listening active")
                        startAudioStream()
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
        startInForeground("Silent wake listening active")
        isRunning = true
        startAudioStream()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        startInForeground("Silent wake listening active")
        isRunning = true
        if (!isPausedForCommand) {
            startAudioStream()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        stopAudioStream()
        runCatching { unregisterReceiver(controlReceiver) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("MissingPermission")
    private fun startAudioStream() {
        if (listeningThread?.isAlive == true) return

        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        if (minBuf <= 0) {
            startInForeground("AudioRecord unavailable")
            return
        }

        val bufferSize = (minBuf * 2).coerceAtLeast(4096)
        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfig,
                audioFormat,
                bufferSize
            )
            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                startInForeground("Mic init failed — check permission")
                audioRecord?.release()
                audioRecord = null
                return
            }
            audioRecord?.startRecording()
        } catch (_: Exception) {
            startInForeground("Mic blocked by OS")
            return
        }

        listeningThread = Thread {
            val buffer = ShortArray(1024)
            var sustainedVoiceFrames = 0
            // Threshold tuned to trigger on deliberate speech close to phone (no random room hiss)
            val rmsThreshold = 2600.0

            while (isRunning && !isPausedForCommand) {
                val read = audioRecord?.read(buffer, 0, buffer.size) ?: -1
                if (read > 0) {
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val s = buffer[i].toDouble()
                        sumSq += s * s
                    }
                    val rms = sqrt(sumSq / read)

                    if (rms > rmsThreshold) {
                        sustainedVoiceFrames++
                        if (sustainedVoiceFrames >= 4) {
                            val now = System.currentTimeMillis()
                            if (now - lastTriggerMs > 4500L) {
                                lastTriggerMs = now
                                isPausedForCommand = true
                                stopAudioStream()
                                startInForeground("VOICE DETECTED — listening")
                                sendBroadcast(Intent(ACTION_WAKE_DETECTED).setPackage(packageName))
                                break
                            }
                            sustainedVoiceFrames = 0
                        }
                    } else {
                        sustainedVoiceFrames = (sustainedVoiceFrames - 1).coerceAtLeast(0)
                    }
                } else {
                    try {
                        Thread.sleep(60)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            }
        }.apply {
            name = "OptimusSilentWakeThread"
            isDaemon = true
            start()
        }
    }

    private fun stopAudioStream() {
        try {
            listeningThread?.interrupt()
            listeningThread = null
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {
        } finally {
            audioRecord = null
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
