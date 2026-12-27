package com.engtap.app.core.translation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Optional DeepL API client (supports user-supplied Free ":fx" or Pro API key).
 */
class DeepLTranslator(
    private val apiKeyProvider: () -> String,
    private val httpClient: OkHttpClient = defaultClient
) : TranslatorEngine {

    override suspend fun translate(text: String): Result<String> = withContext(Dispatchers.IO) {
        val key = apiKeyProvider().trim()
        if (key.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Не указан API-ключ DeepL"))
        }
        val cleaned = text.trim()
        if (cleaned.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Пустой текст для перевода"))
        }

        val endpoint = resolveEndpoint(key)
        val body = FormBody.Builder()
            .add("text", cleaned)
            .add("source_lang", "EN")
            .add("target_lang", "RU")
            .build()

        val request = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "DeepL-Auth-Key $key")
            .post(body)
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IOException("DeepL HTTP ${response.code}: ${rawBody.take(180)}")
                }
                parseTranslationResponse(rawBody)
            }
        }
    }

    companion object {
        const val FREE_ENDPOINT = "https://api-free.deepl.com/v2/translate"
        const val PRO_ENDPOINT = "https://api.deepl.com/v2/translate"

        private val defaultClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .writeTimeout(6, TimeUnit.SECONDS)
                .build()
        }

        fun resolveEndpoint(apiKey: String): String {
            return if (apiKey.trim().endsWith(":fx", ignoreCase = true)) {
                FREE_ENDPOINT
            } else {
                PRO_ENDPOINT
            }
        }

        fun parseTranslationResponse(jsonBody: String): String {
            val root = JSONObject(jsonBody)
            val translations = root.optJSONArray("translations")
                ?: throw IllegalStateException("В ответе DeepL отсутствует массив translations")
            if (translations.length() == 0) {
                throw IllegalStateException("DeepL вернул пустой список переводов")
            }
            val first = translations.getJSONObject(0)
            val text = first.optString("text", "").trim()
            if (text.isBlank()) {
                throw IllegalStateException("DeepL вернул пустой перевод")
            }
            return text
        }
    }
}
