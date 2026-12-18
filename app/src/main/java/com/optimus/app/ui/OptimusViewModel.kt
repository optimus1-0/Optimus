package com.optimus.app.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.optimus.app.core.ai.AiEngine
import com.optimus.app.core.ai.MemoryManager
import com.optimus.app.core.control.DeviceControlManager
import com.optimus.app.core.hologram.HologramGenerator
import com.optimus.app.core.voice.VoiceManager
import com.optimus.app.core.voice.WakeWordService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiMessage(
    val isUser: Boolean,
    val text: String
)

data class OptimusUiState(
    val statusText: String = "STANDBY",
    val messages: List<UiMessage> = emptyList(),
    val hologramUrl: String? = null,
    val wakeServiceRunning: Boolean = false,
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val hasApiKey: Boolean = false
)

class OptimusViewModel(app: Application) : AndroidViewModel(app) {

    private val memoryManager = MemoryManager(app)
    private val aiEngine = AiEngine(memoryManager)
    private val voiceManager = VoiceManager(app)
    private val hologramGenerator = HologramGenerator(memoryManager)
    private val deviceControl = DeviceControlManager(app)

    private val _uiState = MutableStateFlow(
        OptimusUiState(hasApiKey = !memoryManager.getApiKey("openai").isNullOrBlank())
    )
    val uiState: StateFlow<OptimusUiState> = _uiState.asStateFlow()

    fun saveApiKey(key: String) {
        memoryManager.saveApiKey("openai", key)
        _uiState.update {
            it.copy(
                hasApiKey = key.isNotBlank(),
                statusText = "KEY STORED",
                errorMessage = null
            )
        }
    }

    fun savePreference(key: String, value: String) {
        if (memoryManager.saveApprovedMemory(key, value, approvedByUser = true)) {
            _uiState.update { it.copy(statusText = "MEMORY UPDATED") }
        }
    }

    fun onWakeWordDetected() {
        _uiState.update { it.copy(statusText = "LISTENING (WAKE)") }
        startVoiceCommand()
    }

    fun startVoiceCommand() {
        _uiState.update { it.copy(statusText = "LISTENING", errorMessage = null) }
        voiceManager.startListening(
            onResult = { spoken -> submitCommand(spoken) },
            onError = { err -> _uiState.update { it.copy(statusText = "STANDBY", errorMessage = err) } }
        )
    }

    fun submitCommand(rawInput: String) {
        val text = rawInput.trim()
        if (text.isEmpty()) return

        // Basic authorized device-control routing before hitting the LLM
        val lower = text.lowercase()
        when {
            lower.startsWith("set timer ") -> {
                val seconds = lower.removePrefix("set timer ").filter { it.isDigit() }.toIntOrNull()
                if (seconds != null && seconds > 0) {
                    deviceControl.setTimer(seconds)
                    voiceManager.speak("Timer set for $seconds seconds.")
                    appendMessage(false, "Timer initiated for $seconds seconds.")
                    return
                }
            }
            lower.startsWith("open settings") -> {
                deviceControl.openSettings()
                voiceManager.speak("Opening system settings.")
                return
            }
        }

        appendMessage(true, text)
        _uiState.update { it.copy(isBusy = true, statusText = "PROCESSING", errorMessage = null) }

        viewModelScope.launch {
            aiEngine.ask(text) { reply ->
                voiceManager.speak(reply)
            }.onSuccess { reply ->
                appendMessage(false, reply)
                _uiState.update { it.copy(isBusy = false, statusText = "ONLINE") }
            }.onFailure { err ->
                val msg = err.message ?: "Request failed."
                voiceManager.speak(msg)
                _uiState.update { it.copy(isBusy = false, statusText = "ERROR", errorMessage = msg) }
            }
        }
    }

    fun generateHologram(prompt: String) {
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        _uiState.update { it.copy(isBusy = true, statusText = "RENDERING HOLOGRAM", errorMessage = null) }

        viewModelScope.launch {
            hologramGenerator.generateConcept(clean)
                .onSuccess { url ->
                    _uiState.update {
                        it.copy(
                            hologramUrl = url,
                            isBusy = false,
                            statusText = "HOLOGRAM READY"
                        )
                    }
                    voiceManager.speak("Holographic concept rendered.")
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusText = "ERROR",
                            errorMessage = err.message ?: "Hologram generation failed."
                        )
                    }
                }
        }
    }

    fun toggleWakeService() {
        val context = getApplication<Application>()
        val intent = Intent(context, WakeWordService::class.java)
        val currentlyRunning = _uiState.value.wakeServiceRunning

        if (currentlyRunning) {
            context.stopService(intent)
            _uiState.update { it.copy(wakeServiceRunning = false, statusText = "WAKE OFF") }
        } else {
            context.startForegroundService(intent)
            _uiState.update { it.copy(wakeServiceRunning = true, statusText = "WAKE ARMED") }
        }
    }

    fun stopSpeech() = voiceManager.stopSpeaking()

    private fun appendMessage(isUser: Boolean, text: String) {
        _uiState.update { it.copy(messages = it.messages + UiMessage(isUser, text)) }
    }

    override fun onCleared() {
        voiceManager.release()
        super.onCleared()
    }
}
