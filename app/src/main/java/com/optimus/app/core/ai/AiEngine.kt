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
    val action: String,
    val target: String?,
    val reply: String
)

interface AiProvider {
    suspend fun completeStructured(
        apiKey: String,
        messages: List<ChatMessage>,
        model: String
    ): Result<OptimusAction>
}

class OpenAiCompatibleProvider(
    private val endpointUrl: String = "https://api.openai.com/v1/chat/completions",
    private val useStrictJsonSchema: Boolean = true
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

        val payload = JSONObject().apply {
            put("model", model)
            put("messages", messagesArray)
            put("temperature", 0.3)
            if (useStrictJsonSchema) {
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
                put(
                    "response_format",
                    JSONObject().apply {
                        put("type", "json_schema")
                        put(
                            "json_schema",
                            JSONObject().apply {
                                put("name", "optimus_action")
                                put("strict", true)
                                put("schema", schema)
                            }
                        )
                    }
                )
            } else {
                put("response_format", JSONObject().put("type", "json_object"))
            }
        }

        val request = Request.Builder()
            .url(endpointUrl)
            .addHeader("Authorization", "Bearer ${apiKey.trim()}")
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

                val cleaned = content
                    .removePrefix("```json")
                    .removePrefix("```")
                    .removeSuffix("```")
                    .trim()

                val parsed = JSONObject(cleaned)
                OptimusAction(
                    action = parsed.optString("action", "chat"),
                    target = if (parsed.isNull("target")) null else parsed.optString("target"),
                    reply = parsed.optString("reply", "Done.")
                )
            }
        }
    }
}

private data class ResolvedProviderConfig(
    val apiKey: String,
    val endpointUrl: String,
    val model: String,
    val useStrictJsonSchema: Boolean
)

class AiEngine(
    private val memoryManager: MemoryManager,
    private val providerOverride: AiProvider? = null,
    private val modelOverride: String? = null
) {
    private val history = mutableListOf<ChatMessage>()
    private val maxHistoryMessages = 16

    fun clearConversation() {
        history.clear()
    }

    private fun resolveConfig(): ResolvedProviderConfig? {
        val groqKey = memoryManager.getApiKey("groq")?.trim().orEmpty()
        val openAiKey = memoryManager.getApiKey("openai")?.trim().orEmpty()

        return when {
            groqKey.isNotEmpty() || openAiKey.startsWith("gsk_") -> {
                val key = if (groqKey.isNotEmpty()) groqKey else openAiKey
                ResolvedProviderConfig(
                    apiKey = key,
                    endpointUrl = "[https://api.groq.com/openai/v1/chat/completions](https://api.groq.com/openai/v1/chat/completions)",
                    model = modelOverride ?: "llama-3.3-70b-versatile",
                    useStrictJsonSchema = false
                )
            }
            openAiKey.isNotEmpty() -> {
                ResolvedProviderConfig(
                    apiKey = openAiKey,
                    endpointUrl = "[https://api.openai.com/v1/chat/completions](https://api.openai.com/v1/chat/completions)",
                    model = modelOverride ?: "gpt-4o-mini",
                    useStrictJsonSchema = true
                )
            }
            else -> null
        }
    }

    suspend fun ask(question: String): Result<OptimusAction> {
        val trimmed = question.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Question cannot be empty."))
        }

        val config = resolveConfig()
            ?: return Result.failure(IllegalStateException("No API key saved. Add one in KEYS first."))

        val systemPrompt = buildString {
            append(
                "You are OPTIMUS, an intelligent, analytical, calm, professional personal AI assistant. " +
                    "Respond ONLY with valid JSON containing keys: action, target, reply. " +
                    "action must be one of: chat, open_app, dial, timer, settings. " +
                    "Choose action='open_app' with target=app name when asked to launch an app. " +
                    "Choose action='dial' with target=contact name or number when asked to call/ring/dial someone. " +
                    "Choose action='timer' with target=total seconds as digits when asked to set a timer. " +
                    "Choose action='settings' when asked to open Android settings. " +
                    "Otherwise choose action='chat' with target=null and answer concisely in reply."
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

        val activeProvider = providerOverride ?: OpenAiCompatibleProvider(
            endpointUrl = config.endpointUrl,
            useStrictJsonSchema = config.useStrictJsonSchema
        )

        val result = activeProvider.completeStructured(
            apiKey = config.apiKey,
            messages = requestMessages,
            model = config.model
        )

        result.onSuccess { actionObj ->
            history.add(ChatMessage("user", trimmed))
            history.add(ChatMessage("assistant
