package com.fitcounter.ai

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.fitcounter.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Gemini API (Google AI Studio). Klucz pochodzi z sekretu CI i jest w Google Cloud ograniczony do
 * Generative Language API oraz tej aplikacji (pakiet + SHA-1 podpisu) – dlatego wysyłamy nagłówki X-Android-*.
 */
object GeminiClient {
    private val MODELS = listOf("gemini-2.5-flash", "gemini-flash-latest")
    val isConfigured get() = BuildConfig.GEMINI_API_KEY.isNotBlank()

    private fun certSha1(ctx: Context): String? = runCatching {
        val pm = ctx.packageManager
        val sigs = if (Build.VERSION.SDK_INT >= 28) {
            val info = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            info.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES).signatures
        }
        val sig = sigs?.firstOrNull() ?: return null
        MessageDigest.getInstance("SHA-1").digest(sig.toByteArray()).joinToString("") { "%02X".format(it) }
    }.getOrNull()

    suspend fun generate(ctx: Context, prompt: String): String = withContext(Dispatchers.IO) {
        check(isConfigured) { "Brak klucza Gemini w tej wersji aplikacji" }
        val body = buildJsonObject {
            putJsonArray("contents") { add(buildJsonObject { put("role", "user"); putJsonArray("parts") { add(buildJsonObject { put("text", prompt) }) } }) }
            putJsonObject("generationConfig") {
                put("temperature", 0.7); put("maxOutputTokens", 1500)
                putJsonObject("thinkingConfig") { put("thinkingBudget", 0) }
            }
        }.toString()
        val sha1 = certSha1(ctx)
        var lastError = "Nieznany błąd"
        for (model in MODELS) {
            val conn = (URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; doOutput = true
                connectTimeout = 15_000; readTimeout = 60_000
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("x-goog-api-key", BuildConfig.GEMINI_API_KEY)
                setRequestProperty("X-Android-Package", ctx.packageName)
                if (sha1 != null) setRequestProperty("X-Android-Cert", sha1)
            }
            try {
                conn.outputStream.use { it.write(body.toByteArray()) }
                val code = conn.responseCode
                val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                when {
                    code in 200..299 -> return@withContext parse(text)
                    code == 404 -> { lastError = "Model $model niedostępny"; continue }
                    code == 429 -> error("Wyczerpany darmowy limit zapytań – spróbuj za chwilę lub jutro.")
                    code == 403 -> error("Klucz odrzucony (403). Sprawdź ograniczenia klucza w Google Cloud.")
                    else -> error("Gemini zwrócił błąd $code")
                }
            } finally { conn.disconnect() }
        }
        error(lastError)
    }

    private fun parse(json: String): String {
        val root = Json.parseToJsonElement(json).jsonObject
        val cand = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject ?: error("Pusta odpowiedź modelu")
        val parts = (cand["content"] as? JsonObject)?.get("parts")?.jsonArray ?: error("Model nie zwrócił tekstu (${cand["finishReason"]?.jsonPrimitive?.content})")
        return parts.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content.orEmpty() }.trim()
    }
}
