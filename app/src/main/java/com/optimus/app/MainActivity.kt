package com.optimus.app

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import com.optimus.app.core.voice.WakeWordService
import com.optimus.app.ui.OptimusScreen
import com.optimus.app.ui.OptimusViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: OptimusViewModel by viewModels()
    private var receiverRegistered = false

    private val wakeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == WakeWordService.ACTION_WAKE_DETECTED) {
                viewModel.onWakeWordDetected()
            }
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (viewModel.uiState.value.isWakeWordEnabled) {
            toggleWakeService(true)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestRequiredPermissions()

        setContent {
            val uiState by viewModel.uiState.collectAsState()

            OptimusScreen(
                uiState = uiState,
                onSendCommand = { cmd -> viewModel.submitCommand(cmd) },
                onStartVoiceCommand = { viewModel.onWakeWordDetected() },
                onToggleWakeService = { enabled -> toggleWakeService(enabled) },
                onSaveApiKey = { provider, key -> viewModel.saveApiKey(provider, key) },
                onSavePreference = { key, value -> viewModel.savePreference(key, value) },
                onSaveMemoryNote = { note -> viewModel.saveMemoryNote(note) },
                onGenerateHologram = { prompt -> viewModel.generateHologram(prompt) },
                onStopSpeech = { viewModel.voiceManager.stopSpeaking() },
                onClearChat = { viewModel.clearConversation() }
            )
        }
    }

    private fun toggleWakeService(enabled: Boolean) {
        val intent = Intent(this, WakeWordService::class.java)
        if (enabled) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED
            ) {
                requestRequiredPermissions()
                return
            }
            ContextCompat.startForegroundService(this, intent)
        } else {
            stopService(intent)
        }
        viewModel.setWakeWordEnabled(enabled)
    }

    private fun requestRequiredPermissions() {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED
            ) add(Manifest.permission.RECORD_AUDIO)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    override fun onStart() {
        super.onStart()
        if (!receiverRegistered) {
            val filter = IntentFilter(WakeWordService.ACTION_WAKE_DETECTED)
            ContextCompat.registerReceiver(
                this,
                wakeReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }
    }

    override fun onStop() {
        if (receiverRegistered) {
            runCatching { unregisterReceiver(wakeReceiver) }
            receiverRegistered = false
        }
        super.onStop()
    }
}
