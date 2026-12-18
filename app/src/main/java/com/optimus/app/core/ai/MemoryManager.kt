package com.optimus.app.core.ai

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class MemoryManager(context: Context) {

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs = EncryptedSharedPreferences.create(
        context,
        "optimus_secure_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_GCM,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun saveApprovedMemory(key: String, value: String, approvedByUser: Boolean): Boolean {
        if (!approvedByUser || key.isBlank() || value.isBlank()) return false
        prefs.edit().putString("mem_$key", value.trim()).apply()
        return true
    }

    fun getMemory(key: String): String? = prefs.getString("mem_$key", null)

    fun clearMemory(key: String) {
        prefs.edit().remove("mem_$key").apply()
    }

    fun saveApiKey(providerKey: String, apiKey: String) {
        prefs.edit().putString("api_$providerKey", apiKey.trim()).apply()
    }

    fun getApiKey(providerKey: String): String? = prefs.getString("api_$providerKey", null)

    fun buildMemoryContext(): String {
        val entries = prefs.all
            .filterKeys { it.startsWith("mem_") }
            .mapNotNull { (k, v) ->
                val cleanKey = k.removePrefix("mem_")
                val cleanVal = v as? String
                if (cleanVal != null) "- $cleanKey: $cleanVal" else null
            }
        return if (entries.isEmpty()) "" else "Approved operator preferences:\n${entries.joinToString("\n")}"
    }
}
