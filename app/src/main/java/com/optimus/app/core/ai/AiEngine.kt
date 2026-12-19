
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
    private val endpointUrl: String,
    private val useStrictJsonSchema: Boolean = false
) : AiProvider {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    override suspend fun completeStructured(
        apiKey: String,
        messages: List<ChatMessage>,
        model: String
    ): Result<OptimusAction> = withContext(Dispatchers.IO) {

        runCatching {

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
                put("temperature", 0.3)

                if (useStrictJsonSchema) {
                    val schema = JSONObject().apply {
                        put("type", "object")
                        put("additionalProperties", false)

                        put(
                            "properties",
                            JSONObject().apply {
                                put(
                                    "action",
                                    JSONObject().apply {
                                        put("type", "string")
                                        put(
                                            "enum",
                                            JSONArray(
                                                listOf(
                                                    "chat",
                                                    "open_app",
                                                    "dial",
                                                    "timer",
                                                    "settings"
                                                )
                                            )
                                        )
                                    }
                                )

                                put(
                                    "target",
                                    JSONObject().apply {
                                        put(
                                            "type",
                                            JSONArray(listOf("string", "null"))
                                        )
                                    }
                                )

                                put(
                                    "reply",
                                    JSONObject().apply {
                                        put("type", "string")
                                    }
                                )
                            }
                        )

                        put(
                            "required",
                            JSONArray(
                                listOf("action", "target", "reply")
                            )
                        )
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
                    put(
                        "response_format",
                        JSONObject().put("type", "json_object")
                    )
                }
            }

            val requestBuilder = Request.Builder()
                .url(endpointUrl)
                .addHeader(
                    "Authorization",
                    "Bearer ${apiKey.trim()}"
                )
                .addHeader("Content-Type", "application/json")
                .post(
                    payload.toString().toRequestBody(
                        "application/json".toMediaType()
                    )
                )

            if (endpointUrl.contains("openrouter.ai")) {
                requestBuilder
                    .addHeader("HTTP-Referer", "https://openrouter.ai/")
                    .addHeader("X-Title", "Optimus Android")
            }

            val request = requestBuilder.build()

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

                val action = parsed.optString("action", "chat")
                    .takeIf {
                        it in listOf(
                            "chat",
                            "open_app",
                            "dial",
                            "timer",
                            "settings"
                        )
                    } ?: "chat"

                OptimusAction(
                    action = action,
                    target = if (
                        parsed.isNull("target") ||
                        !parsed.has("target")
                    ) {
                        null
                    } else {
                        parsed.optString("target").takeIf {
                            it.isNotBlank()
                        }
                    },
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

        val openRouterKey =
            memoryManager.getApiKey("openrouter")?.trim().orEmpty()

        val groqKey =
            memoryManager.getApiKey("groq")?.trim().orEmpty()

        val savedKey =
            memoryManager.getApiKey("openai")?.trim().orEmpty()

        return when {

            // OpenRouter
            openRouterKey.startsWith("sk-or-v1-") -> {
                ResolvedProviderConfig(
                    apiKey = openRouterKey,
                    endpointUrl =
                        "https://openrouter.ai/api/v1/chat/completions",
                    model = modelOverride ?: "openai/gpt-4o-mini",
                    useStrictJsonSchema = false
                )
            }

            savedKey.startsWith("sk-or-v1-") -> {
                ResolvedProviderConfig(
                    apiKey = savedKey,
                    endpointUrl =
                        "https://openrouter.ai/api/v1/chat/completions",
                    model = modelOverride ?: "openai/gpt-4o-mini",
                    useStrictJsonSchema = false
                )
            }

            // Groq
            groqKey.isNotEmpty() || savedKey.startsWith("gsk_") -> {
                val key = if (groqKey.isNotEmpty()) {
                    groqKey
                } else {
                    savedKey
                }

                ResolvedProviderConfig(
                    apiKey = key,
                    endpointUrl =
                        "https://api.groq.com/openai/v1/chat/completions",
                    model = modelOverride ?: "llama-3.3-70b-versatile",
                    useStrictJsonSchema = false
                )
            }

            // OpenAI
            savedKey.isNotEmpty() -> {
                ResolvedProviderConfig(
                    apiKey = savedKey,
                    endpointUrl =
                        "https://api.openai.com/v1/chat/completions",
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
            return Result.failure(
                IllegalArgumentException("Question cannot be empty.")
            )
        }

        val config = resolveConfig()
            ?: return Result.failure(
                IllegalStateException(
                    "No API key saved. Add your OpenRouter API key in KEYS."
                )
            )

        val systemPrompt = buildString {

            append(
                """
                You are OPTIMUS, an intelligent, analytical,
                calm and professional personal AI assistant.

                Your purpose is to help the operator with:
                - General knowledge and reasoning
                - Problem solving
                - Programming and technology
                - Planning and organization
                - Android device assistance
                - Scientific explanations

                Respond ONLY with valid JSON containing:
                action, target, reply.

                Allowed actions:
                chat, open_app, dial, timer, settings.

                Rules:

                1. Use open_app with the application name
                   when asked to launch an application.

                2. Use dial with the contact name or number
                   when asked to call someone.

                3. Use timer with total seconds as digits
                   when asked to set a timer.

                4. Use settings when asked to open Android settings.

                5. Otherwise use chat.

                For chat:
                target must be null.

                Never invent successful device actions.
                Keep replies clear, useful and concise.
                """.trimIndent()
            )

            val memoryContext =
                memoryManager.buildMemoryContext()

            if (memoryContext.isNotBlank()) {
                append("\n\n")
                append("Approved operator preferences:\n")
                append(memoryContext)
            }
        }

        val requestMessages = buildList {

            add(
                ChatMessage(
                    role = "system",
                    content = systemPrompt
                )
            )

            addAll(history.takeLast(maxHistoryMessages))

            add(
                ChatMessage(
                    role = "user",
                    content = trimmed
                )
            )
        }

        val activeProvider = providerOverride
            ?: OpenAiCompatibleProvider(
                endpointUrl = config.endpointUrl,
                useStrictJsonSchema = config.useStrictJsonSchema
            )

        val result = activeProvider.completeStructured(
            apiKey = config.apiKey,
            messages = requestMessages,
            model = config.model
        )

        result.onSuccess { actionObj ->

            history.add(
                ChatMessage("user", trimmed)
            )

            history.add(
                ChatMessage("assistant", JSONObject().apply {
                    put("action", actionObj.action)
                    put("target", actionObj.target)
                    put("reply", actionObj.reply)
                }.toString())
            )

            while (history.size > maxHistoryMessages) {
                history.removeAt(0)
            }
        }

        return result
    }
}
