package com.optimus.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.optimus.app.core.ai.AiProvider
import com.optimus.app.core.ai.AiRequest
import com.optimus.app.core.ai.AssistantRole
import com.optimus.app.core.ai.ChatMessage
import com.optimus.app.core.ai.MemoryManager
import com.optimus.app.core.ai.OptimusAiEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

// Temporary simulated AI backend so the app compiles and runs immediately
private class LocalMockAiProvider : AiProvider {
    override val providerName: String = "OPTIMUS Local Core (Simulated)"

    override suspend fun generateReply(request: AiRequest): Result<String> {
        delay(800) // Simulated processing latency
        return Result.success(
            "Acknowledged. Received directive: \"${request.userPrompt}\". " +
                "All local core systems nominal. Live LLM backend not yet linked."
        )
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val memoryManager = MemoryManager(applicationContext)
        val aiEngine = OptimusAiEngine(
            provider = LocalMockAiProvider(),
            memoryManager = memoryManager
        )

        setContent {
            OptimusTheme {
                val scope = rememberCoroutineScope()
                val messages = remember {
                    mutableStateListOf(
                        ChatMessage(
                            id = UUID.randomUUID().toString(),
                            role = AssistantRole.ASSISTANT,
                            content = "OPTIMUS online. Awaiting your directive."
                        )
                    )
                }
                var isThinking by remember { mutableStateOf(false) }
                var isListening by remember { mutableStateOf(false) }
                var wakeWordEnabled by remember { mutableStateOf(false) }

                OptimusCommandScreen(
                    messages = messages,
                    isThinking = isThinking,
                    isListening = isListening,
                    wakeWordEnabled = wakeWordEnabled,
                    onToggleWakeWord = { enabled ->
                        wakeWordEnabled = enabled
                        // Next step: hook up WakeWordForegroundService here
                    },
                    onMicClick = {
                        isListening = !isListening
                        // Next step: hook up Android SpeechRecognizer here
                    },
                    onSendPrompt = { prompt ->
                        messages.add(
                            ChatMessage(
                                id = UUID.randomUUID().toString(),
                                role = AssistantRole.OPERATOR,
                                content = prompt
                            )
                        )
                        isThinking = true
                        scope.launch {
                            val result = aiEngine.respond(messages.toList(), prompt)
                            isThinking = false
                            val replyText = result.getOrElse {
                                "System fault: ${it.message ?: "Unknown error"}"
                            }
                            messages.add(
                                ChatMessage(
                                    id = UUID.randomUUID().toString(),
                                    role = AssistantRole.ASSISTANT,
                                    content = replyText
                                )
                            )
                        }
                    },
                    onOpenHologramStudio = {
                        messages.add(
                            ChatMessage(
                                id = UUID.randomUUID().toString(),
                                role = AssistantRole.ASSISTANT,
                                content = "Hologram Studio module queued for Step 4."
                            )
                        )
                    }
                )
            }
        }
    }
}
