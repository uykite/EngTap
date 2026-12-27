package com.engtap.app.core.translation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class GoogleTranslationData(
    val primaryTranslation: String,
    val alternatives: List<String> = emptyList()
)

/**
 * Fast, free Google Translate client (no API key required).
 * Returns primary translation plus concise part-of-speech dictionary alternatives.
 */
class GoogleTranslateClient(
    private val httpClient: OkHttpClient = defaultClient
) {

    suspend fun translateDetailed(text: String): Result<GoogleTranslationData> = withContext(Dispatchers.IO) {
        val cleaned = text.trim()
        if (cleaned.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Пустой текст для перевода"))
        }

        val encoded = URLEncoder.encode(cleaned, "UTF-8")
        val url = "https://translate.googleapis.com/translate_a/single" +
            "?client=gtx&sl=en&tl=ru&dt=t&dt=bd&dt=rm&q=$encoded"

        val request = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 15; Pixel) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
            )
            .get()
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IOException("Google Translate HTTP ${response.code}")
                }
                parseResponse(rawBody)
            }
        }
    }

    companion object {
        private val defaultClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .build()
        }

        private val posShortMap = mapOf(
            "noun" to "сущ.",
            "verb" to "гл.",
            "adjective" to "прил.",
            "adverb" to "нареч.",
            "pronoun" to "мест.",
            "preposition" to "предл.",
            "conjunction" to "союз",
            "interjection" to "межд.",
            "abbreviation" to "сокр."
        )

        /**
         * Parses Google Translate `translate_a/single` JSON payload:
         * - Joins ALL translated chunks from index 0 (multi-sentence text is split across elements)
         * - Extracts up to 3 concise dictionary synonym lines from index 1
         */
        fun parseResponse(jsonBody: String): GoogleTranslationData {
            val root = JSONArray(jsonBody)
            val segments = root.optJSONArray(0)
                ?: throw IllegalStateException("Некорректный ответ Google Translate")

            val primaryBuilder = StringBuilder()
            for (i in 0 until segments.length()) {
                val seg = segments.optJSONArray(i) ?: continue
                val chunk = seg.optString(0, "")
                if (chunk.isNotEmpty() && chunk != "null") {
                    primaryBuilder.append(chunk)
                }
            }
            val primary = primaryBuilder.toString().trim()
            if (primary.isBlank()) {
                throw IllegalStateException("Google Translate вернул пустой перевод")
            }

            val alternatives = mutableListOf<String>()
            val dictArray = root.optJSONArray(1)
            if (dictArray != null) {
                for (i in 0 until minOf(dictArray.length(), 3)) {
                    val posBlock = dictArray.optJSONArray(i) ?: continue
                    val rawPos = posBlock.optString(0, "").lowercase().trim()
                    val posLabel = posShortMap[rawPos] ?: rawPos
                    val terms = posBlock.optJSONArray(1) ?: continue
                    val list = mutableListOf<String>()
                    for (j in 0 until minOf(terms.length(), 4)) {
                        val term = terms.optString(j, "").trim()
                        if (term.isNotBlank() && term != "null" && !term.equals(primary, ignoreCase = true)) {
                            list.add(term)
                        }
                    }
                    if (list.isNotEmpty()) {
                        val prefix = if (posLabel.isNotBlank()) "$posLabel: " else ""
                        alternatives.add("$prefix${list.joinToString(", ")}")
                    }
                }
            }

            return GoogleTranslationData(
                primaryTranslation = primary,
                alternatives = alternatives
            )
        }
    }
}
