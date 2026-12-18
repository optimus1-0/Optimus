package com.optimus.app.core.ai

class OptimusAiEngine(
    private val provider: AiProvider,
    private val memoryManager: MemoryManager,
    private val maxHistoryTurns: Int = 12
) {
    suspend fun respond(
        history: List<ChatMessage>,
        userPrompt: String,
        language: String = "en"
    ): Result<String> {
        if (userPrompt.isBlank()) {
            return Result.failure(IllegalArgumentException("Directive cannot be empty."))
        }

        val trimmedHistory = history.takeLast(maxHistoryTurns)
        val memoryBlock = memoryManager.buildMemoryContext()
        val systemPrompt = buildString {
            append(
                "You are OPTIMUS, an intelligent, analytical, calm, and confident personal AI assistant. " +
                    "Be concise for quick commands and thorough for technical or scientific explanations. " +
                    "Respond in language code: $language."
            )
            if (memoryBlock.isNotBlank()) {
                append("\n\n")
                append(memoryBlock)
            }
        }

        return provider.generateReply(
            AiRequest(
                systemPrompt = systemPrompt,
                history = trimmedHistory,
                userPrompt = userPrompt.trim(),
                preferredLanguage = language
            )
        )
    }
}
