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
    val role: String,
    val content: String
)

data class OptimusAction(
    val action: String,        // "chat", "open_app", "dial", "timer", "settings"
    val target: String?,       // app name, contact/number, or seconds as string
    val reply: String          // natural spoken response
)

interface AiProvider {
    suspend fun completeStructured(
        apiKey: String,
        messages: List<ChatMessage>,
        model: String
    ): Result<OptimusAction>
}

class OpenAiCompatibleProvider(
    private val endpointUrl: String = "https://api.openai.com/v1/chat/completions"
) : AiProvider {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    override suspend fun completeStructured(
        apiKey: String,
        messages: List<ChatMessage>,
        model: String
    ): Result<OptimusAction> = withContext(Dispatchers.IO) {
        val messagesArray = JSONArray().apply {
            messages.forEach { msg ->
                put(JSONObject().apply {
                    put("role", msg.role)
                    put("content", msg.content)
                })
            }
        }

        // Strict JSON Schema so the model always returns predictable fields
        val schema = JSONObject().apply {
            put("type", "object")
            put("additionalProperties", false)
            put("properties", JSONObject().apply {
                put("action", JSONObject().apply {
                    put("type", "string")
                    put("enum", JSONArray(listOf("chat", "open_app", "dial", "timer", "settings")))
                })
                put("target", JSONObject().apply {
                    put("type", JSONArray(listOf("string", "null")))
                })
                put("reply", JSONObject().apply {
                    put("type", "string")
                })
            })
            put("required", JSONArray(listOf("action", "target", "reply")))
        }

        val responseFormat = JSONObject().apply {
            put("type", "json_schema")
            put("json_schema", JSONObject().apply {
                put("name", "optimus_action")
                put("strict", true)
                put("schema", schema)
            })
        }

        val payload = JSONObject().apply {
            put("model", model)
            put("messages", messagesArray)
            put("response_format", responseFormat)
            put("temperature", 0.3)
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
                val content = JSONObject(body)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
                    .trim()

                val parsed = JSONObject(content)
                OptimusAction(
                    action = parsed.optString("action", "chat"),
                    target = if (parsed.isNull("target")) null else parsed.optString("target"),
                    reply = parsed.optString("reply", "Done.")
                )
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

    suspend fun ask(question: String): Result<OptimusAction> {
        val trimmed = question.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Question cannot be empty."))
        }

        val apiKey = memoryManager.getApiKey("openai")
            ?: return Result.failure(IllegalStateException("No API key saved. Add one in Settings first."))

        val systemPrompt = buildString {
            append(
                "You are OPTIMUS, an intelligent, analytical, calm, professional personal AI assistant. " +
                    "Return JSON matching the schema. " +
                    "Choose action='open_app' with target=app name when asked to launch an app. " +
                    "Choose action='dial' with target=contact name or number when asked to call/ring/dial someone. " +
                    "Choose action='timer' with target=total seconds as digits when asked to set a timer. " +
                    "Choose action='settings' when asked to open Android settings. " +
                    "Otherwise choose action='chat' with target=null and answer the user's question concisely in reply."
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

        val result = provider.completeStructured(apiKey = apiKey, messages = requestMessages, model = model)

        result.onSuccess { actionObj ->
            history.add(ChatMessage("user", trimmed))
            history.add(ChatMessage("assistant", actionObj.reply))
            if (history.size > maxHistoryMessages * 2) {
                history.subList(0, history.size - maxHistoryMessages * 2).clear()
            }
        }

        return result
    }
}
