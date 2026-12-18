package com.optimus.app.core.hologram

import com.optimus.app.core.ai.MemoryManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

class HologramGenerator(private val memoryManager: MemoryManager) {

    private val client = OkHttpClient()

    suspend fun generateConcept(prompt: String): Result<String> = withContext(Dispatchers.IO) {
        val apiKey = memoryManager.getApiKey("openai")
            ?: return@withContext Result.failure(IllegalStateException("Missing image API key in Settings."))

        val enhancedPrompt = "Futuristic military-grade holographic wireframe blueprint, dark obsidian background, muted gold metallic highlights, technical HUD aesthetic: $prompt"
        val bodyJson = JSONObject().apply {
            put("model", "dall-e-3")
            put("prompt", enhancedPrompt)
            put("n", 1)
            put("size", "1024x1024")
        }

        val request = Request.Builder()
            .url("https://api.openai.com/v1/images/generations")
            .addHeader("Authorization", "Bearer $apiKey")
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) error("Image generation failed (${response.code}): $raw")
                JSONObject(raw).getJSONArray("data").getJSONObject(0).getString("url")
            }
        }
    }
}
