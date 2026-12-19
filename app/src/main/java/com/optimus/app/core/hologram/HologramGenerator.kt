package com.optimus.app.core.hologram

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.optimus.app.core.ai.MemoryManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class HologramGenerator(
    private val context: Context,
    private val memoryManager: MemoryManager
) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun generateConcept(prompt: String): Result<String> = withContext(Dispatchers.IO) {
        val clean = prompt.trim()
        if (clean.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Enter a hologram prompt first."))
        }

        val styled = "$clean, glowing cyan holographic wireframe projection, dark HUD background, sharp detail"
        val encoded = URLEncoder.encode(styled, "UTF-8")
        val url = "https://image.pollinations.ai/prompt/$encoded?width=768&height=768&nologo=true"

        val downloaded = runCatching {
            val request = Request.Builder()
                .url(url)
                .addHeader("User-Agent", "OptimusAndroid/1.0")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                val bytes = response.body?.bytes() ?: error("Empty response")
                if (bytes.size < 1024) error("Invalid image")
                val outFile = File(context.cacheDir, "optimus_hologram_${System.currentTimeMillis()}.jpg")
                outFile.writeBytes(bytes)
                outFile.absolutePath
            }
        }.getOrNull()

        if (downloaded != null) {
            return@withContext Result.success(downloaded)
        }

        val fallback = createLocalHudHologram(clean)
        Result.success(fallback)
    }

    private fun createLocalHudHologram(label: String): String {
        val size = 512
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor("#04111A"))

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B3544")
            strokeWidth = 2f
        }
        var i = 0
        while (i <= size) {
            canvas.drawLine(i.toFloat(), 0f, i.toFloat(), size.toFloat(), gridPaint)
            canvas.drawLine(0f, i.toFloat(), size.toFloat(), i.toFloat(), gridPaint)
            i += 32
        }

        val cyanRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00E5FF")
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        val cx = size / 2f
        val cy = size / 2f
        canvas.drawCircle(cx, cy, 150f, cyanRing)
        canvas.drawCircle(cx, cy, 105f, cyanRing)
        canvas.drawLine(cx - 190f, cy, cx + 190f, cy, cyanRing)
        canvas.drawLine(cx, cy - 190f, cx, cy + 190f, cyanRing)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E0F7FA")
            textSize = 26f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("HOLOGRAM: ${label.take(24).uppercase()}", cx, size - 48f, textPaint)

        val outFile = File(context.cacheDir, "optimus_holo_local.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        bitmap.recycle()
        return outFile.absolutePath
    }
}
