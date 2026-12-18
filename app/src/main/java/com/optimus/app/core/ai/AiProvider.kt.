package com.optimus.app.core.ai

enum class AssistantRole {
    OPERATOR,
    ASSISTANT
}

data class ChatMessage(
    val id: String,
    val role: AssistantRole,
    val content: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class AiRequest(
    val systemPrompt: String,
    val history: List<ChatMessage>,
    val userPrompt: String,
    val preferredLanguage: String = "en"
)

interface AiProvider {
    val providerName: String
    suspend fun generateReply(request: AiRequest): Result<String>
}
