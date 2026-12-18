package com.optimus.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* Permissions handled gracefully via UI error states */ }

    private val wakeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == WakeWordService.ACTION_WAKE_DETECTED) {
                viewModel.onWakeWordDetected()
            }
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val permissions = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        permissionLauncher.launch(permissions)

        val filter = IntentFilter(WakeWordService.ACTION_WAKE_DETECTED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(wakeReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(wakeReceiver, filter)
        }

        setContent {
            val state by viewModel.uiState.collectAsState()
            OptimusScreen(
                state = state,
                onSendPrompt = viewModel::submitCommand,
                onMicClick = viewModel::startVoiceCommand,
                onToggleWake = viewModel::toggleWakeService,
                onGenerateHologram = viewModel::generateHologram,
                onSaveApiKey = viewModel::saveApiKey,
                onSavePreference = viewModel::savePreference,
                onStopSpeech = viewModel::stopSpeech
            )
        }
    }

    override fun onDestroy() {
        unregisterReceiver(wakeReceiver)
        super.onDestroy()
    }
}
