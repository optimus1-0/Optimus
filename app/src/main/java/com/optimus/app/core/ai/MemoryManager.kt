
package com.optimus.app.core.ai

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class MemoryManager(context: Context) {

    private val masterKey = MasterKey.Builder(context.applicationContext)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs = EncryptedSharedPreferences.create(
        context.applicationContext,
        "optimus_secure_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    // Save memory only with user approval
    fun saveApprovedMemory(
        key: String,
        value: String,
        approvedByUser: Boolean
    ): Boolean {
        if (!approvedByUser || key.isBlank() || value.isBlank()) {
            return false
        }

        prefs.edit()
            .putString("mem_$key", value.trim())
            .apply()

        return true
    }

    // Retrieve saved memory
    fun getMemory(key: String): String? {
        return prefs.getString("mem_$key", null)
    }

    // Delete individual memory
    fun clearMemory(key: String) {
        prefs.edit()
            .remove("mem_$key")
            .apply()
    }

    // Save API key securely
    fun saveApiKey(providerKey: String, apiKey: String) {
        if (providerKey.isBlank() || apiKey.isBlank()) return

        prefs.edit()
            .putString("api_$providerKey", apiKey.trim())
            .apply()
    }

    // Retrieve API key
    fun getApiKey(providerKey: String): String? {
        return prefs.getString("api_$providerKey", null)
    }

    // Build AI memory context
    fun buildMemoryContext(): String {

        val entries = prefs.all
            .filterKeys { it.startsWith("mem_") }
            .mapNotNull { (key, value) ->

                val cleanKey = key.removePrefix("mem_")
                val cleanValue = value as? String

                if (cleanValue != null) {
                    "- $cleanKey: $cleanValue"
                } else {
                    null
                }
            }

        return if (entries.isEmpty()) {
            ""
        } else {
            "Approved operator preferences:\n${entries.joinToString("\n")}"
        }
    }
}
