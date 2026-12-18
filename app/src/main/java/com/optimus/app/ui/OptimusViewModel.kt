package com.optimus.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.optimus.app.core.ai.AiEngine
import com.optimus.app.core.ai.MemoryManager
import com.optimus.app.core.ai.OptimusAction
import com.optimus.app.core.control.DeviceControlManager
import com.optimus.app.core.hologram.HologramGenerator
import com.optimus.app.core.voice.VoiceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatMessageUi(
    val isUser: Boolean,
    val text: String
)

data class OptimusUiState(
    val statusText: String = "ONLINE",
    val isBusy: Boolean = false,
    val isWakeWordEnabled: Boolean = false,
    val wakeServiceRunning: Boolean = false,
    val messages: List<ChatMessageUi> = emptyList(),
    val hologramUrl: String? = null,
    val errorMessage: String? = null
)

class OptimusViewModel(application: Application) : AndroidViewModel(application) {

    private val memoryManager = MemoryManager(application)
    private val aiEngine = AiEngine(memoryManager)
    private val deviceControl = DeviceControlManager(application)
    private val hologramGenerator = HologramGenerator(memoryManager)
    val voiceManager = VoiceManager(application)

    private val _uiState = MutableStateFlow(OptimusUiState())
    val uiState: StateFlow<OptimusUiState> = _uiState.asStateFlow()

    fun setWakeWordEnabled(enabled: Boolean) {
        _uiState.update {
            it.copy(
                isWakeWordEnabled = enabled,
                wakeServiceRunning = enabled,
                statusText = if (enabled) "WAKE ACTIVE" else "ONLINE"
            )
        }
        savePreference("wake_word_enabled", enabled.toString())
    }

    fun onWakeWordDetected() {
        _uiState.update { it.copy(statusText = "LISTENING", errorMessage = null) }
        voiceManager.startListening(
            onResult = { spokenText -> submitCommand(spokenText) },
            onError = { err ->
                _uiState.update {
                    it.copy(
                        statusText = if (it.isWakeWordEnabled) "WAKE ACTIVE" else "ONLINE",
                        errorMessage = err
                    )
                }
            }
        )
    }

    fun submitCommand(rawInput: String) {
        val text = rawInput.trim()
        if (text.isEmpty()) return

        appendMessage(isUser = true, text = text)
        _uiState.update { it.copy(isBusy = true, statusText = "PROCESSING", errorMessage = null) }

        viewModelScope.launch {
            aiEngine.ask(text).onSuccess { result: OptimusAction ->
                val spoken = when (result.action) {
                    "open_app" -> {
                        val appName = result.target.orEmpty()
                        val opened = deviceControl.openAppByName(appName)
                        if (opened != null) "Opening $opened." else "I couldn't find $appName installed."
                    }
                    "dial" -> deviceControl.dialTarget(result.target.orEmpty())
                    "timer" -> {
                        val seconds = result.target?.filter { it.isDigit() }?.toIntOrNull()
                        if (seconds != null && seconds > 0) {
                            deviceControl.setTimer(seconds)
                            "Timer set for $seconds seconds."
                        } else {
                            result.reply
                        }
                    }
                    "settings" -> {
                        deviceControl.openSettings()
                        "Opening system settings."
                    }
                    else -> result.reply
                }

                voiceManager.speak(spoken)
                appendMessage(isUser = false, text = spoken)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusText = if (it.isWakeWordEnabled) "WAKE ACTIVE" else "ONLINE"
                    )
                }
            }.onFailure { err ->
                val msg = err.message ?: "Request failed."
                voiceManager.speak(msg)
                appendMessage(isUser = false, text = msg)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusText = "ERROR",
                        errorMessage = msg
                    )
                }
            }
        }
    }

    fun generateHologram(prompt: String) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) return

        _uiState.update { it.copy(isBusy = true, statusText = "RENDERING", errorMessage = null) }
        viewModelScope.launch {
            hologramGenerator.generateConcept(cleanPrompt)
                .onSuccess { url ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusText = if (it.isWakeWordEnabled) "WAKE ACTIVE" else "ONLINE",
                            hologramUrl = url
                        )
                    }
                    appendMessage(isUser = false, text = "Hologram concept ready.")
                }
                .onFailure { err ->
                    val msg = err.message ?: "Hologram generation failed."
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusText = "ERROR",
                            errorMessage = msg
                        )
                    }
                }
        }
    }

    fun saveApiKey(provider: String = "openai", key: String) {
        memoryManager.saveApiKey(provider, key.trim())
    }

    fun getApiKey(provider: String = "openai"): String? = memoryManager.getApiKey(provider)

    fun savePreference(key: String, value: String) {
        val prefs = getApplication<Application>().getSharedPreferences("optimus_prefs", Application.MODE_PRIVATE)
        prefs.edit().putString(key, value).apply()
    }

    fun getPreference(key: String, defaultValue: String = ""): String {
        val prefs = getApplication<Application>().getSharedPreferences("optimus_prefs", Application.MODE_PRIVATE)
        return prefs.getString(key, defaultValue) ?: defaultValue
    }

    fun saveMemoryNote(note: String) {
        val clean = note.trim()
        if (clean.isEmpty()) return
        val prefs = getApplication<Application>().getSharedPreferences("optimus_memory", Application.MODE_PRIVATE)
        val existing = prefs.getStringSet("notes", emptySet())?.toMutableSet() ?: mutableSetOf()
        existing.add(clean)
        prefs.edit().putStringSet("notes", existing).apply()
    }

    fun clearConversation() {
        aiEngine.clearConversation()
        _uiState.update { it.copy(messages = emptyList(), errorMessage = null) }
    }

    override fun onCleared() {
        voiceManager.release()
        super.onCleared()
    }

    private fun appendMessage(isUser: Boolean, text: String) {
        _uiState.update { state ->
            state.copy(messages = state.messages + ChatMessageUi(isUser = isUser, text = text))
        }
    }
}
