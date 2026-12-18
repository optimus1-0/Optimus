package com.optimus.app.core.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ChatMessage(
    val role: String, // "system", "user", "assistant"
    val content: String
)

interface AiProvider {
    suspend fun complete(
        apiKey: String,
        messages: List<ChatMessage>,
        model: String
    ): Result<String>
}

class OpenAiCompatibleProvider(
    private val endpointUrl: String = "https://api.openai.com/v1/chat/completions"
) : AiProvider {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    override suspend fun complete(
        apiKey: String,
        messages: List<ChatMessage>,
        model: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val messagesArray = JSONArray().apply {
            messages.forEach { msg ->
                put(
                    JSONObject().apply {
                        put("role", msg.role)
                        put("content", msg.content)
                    }
                )
            }
        }

        val payload = JSONObject().apply {
            put("model", model)
            put("messages", messagesArray)
            put("temperature", 0.4)
        }

        val request = Request.Builder()
            .url(endpointUrl)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("AI request failed (${response.code}): $body")
                }
                val json = JSONObject(body)
                val choices = json.getJSONArray("choices")
                choices.getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
                    .trim()
            }
        }
    }
}

class AiEngine(
    private val memoryManager: MemoryManager,
    private val provider: AiProvider = OpenAiCompatibleProvider(),
    private val model: String = "gpt-4o-mini"
) {
    private val history = mutableListOf<ChatMessage>()
    private val maxHistoryMessages = 16

    fun clearConversation() {
        history.clear()
    }

    suspend fun ask(question: String, speakReply: ((String) -> Unit)? = null): Result<String> {
        val trimmed = question.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Question cannot be empty."))
        }

        val apiKey = memoryManager.getApiKey("openai")
            ?: return Result.failure(IllegalStateException("No API key saved. Add one in Settings first."))

        val systemPrompt = buildString {
            append(
                "You are OPTIMUS, an intelligent, analytical, calm, professional, and confident personal AI assistant. " +
                    "Answer any general, scientific, technical, coding, or everyday question accurately. " +
                    "Respond concisely when appropriate, and explain complex topics clearly when needed. " +
                    "Support the user's language naturally."
            )
            val memoryContext = memoryManager.buildMemoryContext()
            if (memoryContext.isNotBlank()) {
                append("\n\n")
                append(memoryContext)
            }
        }

        val requestMessages = buildList {
            add(ChatMessage("system", systemPrompt))
            addAll(history.takeLast(maxHistoryMessages))
            add(ChatMessage("user", trimmed))
        }

        val result = provider.complete(apiKey = apiKey, messages = requestMessages, model = model)

        result.onSuccess { answer ->
            history.add(ChatMessage("user", trimmed))
            history.add(ChatMessage("assistant", answer))
            if (history.size > maxHistoryMessages * 2) {
                history.subList(0, history.size - maxHistoryMessages * 2).clear()
            }
            speakReply?.invoke(answer)
        }

        return result
    }
}
