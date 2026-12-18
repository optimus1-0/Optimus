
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
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestRequiredPermissions()

        setContent {
            val uiState by viewModel.uiState.collectAsState()

            OptimusScreen(
                state = uiState,

                onSendPrompt = { prompt ->
                    viewModel.submitCommand(prompt)
                },

                onMicClick = {
                    viewModel.onWakeWordDetected()
                },

                onToggleWake = {
                    toggleWakeService(!uiState.wakeServiceRunning)
                },

                onGenerateHologram = { prompt ->
                    viewModel.generateHologram(prompt)
                },

                onSaveApiKey = { key ->
                    viewModel.saveApiKey(key = key)
                },

                onSavePreference = { key, value ->
                    viewModel.savePreference(key, value)
                },

                onStopSpeech = {
                    viewModel.voiceManager.stopSpeaking()
                }
            )
        }
    }

    private fun toggleWakeService(enabled: Boolean) {
        val intent = Intent(this, WakeWordService::class.java)

        if (enabled) {
            ContextCompat.startForegroundService(this, intent)
        } else {
            stopService(intent)
        }

        viewModel.setWakeWordEnabled(enabled)
    }

    private fun requestRequiredPermissions() {
        val needed = buildList {

            if (
                ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.RECORD_AUDIO
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.RECORD_AUDIO)
            }

            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    override fun onStart() {
        super.onStart()

        if (!receiverRegistered) {
            val filter = IntentFilter(
                WakeWordService.ACTION_WAKE_DETECTED
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(
                    wakeReceiver,
                    filter,
                    Context.RECEIVER_NOT_EXPORTED
                )
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(wakeReceiver, filter)
            }

            receiverRegistered = true
        }
    }

    override fun onStop() {
        if (receiverRegistered) {
            unregisterReceiver(wakeReceiver)
            receiverRegistered = false
        }

        super.onStop()
    }
}
