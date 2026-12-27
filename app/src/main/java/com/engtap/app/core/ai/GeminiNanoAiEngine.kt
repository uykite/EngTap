package com.engtap.app.core.ai

import com.engtap.app.data.local.DefaultCategories
import com.engtap.app.data.local.entity.EntryType
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Real on-device Gemini Nano implementation powered by ML Kit GenAI Prompt API (Android AICore).
 * Safely degrades to [AiAvailabilityState.UNAVAILABLE] on devices/emulators without AICore.
 */
class GeminiNanoAiEngine : AiTeacherEngine {

    @Volatile
    private var model: GenerativeModel? = null

    private fun getOrCreateModel(): GenerativeModel {
        return model ?: synchronized(this) {
            model ?: Generation.getClient().also { model = it }
        }
    }

    override suspend fun checkAvailability(): AiAvailabilityState = withContext(Dispatchers.IO) {
        runCatching {
            when (getOrCreateModel().checkStatus()) {
                FeatureStatus.AVAILABLE -> AiAvailabilityState.AVAILABLE
                FeatureStatus.DOWNLOADABLE -> AiAvailabilityState.DOWNLOADABLE
                FeatureStatus.DOWNLOADING -> AiAvailabilityState.DOWNLOADING
                else -> AiAvailabilityState.UNAVAILABLE
            }
        }.getOrDefault(AiAvailabilityState.UNAVAILABLE)
    }

    override suspend fun downloadModel(onProgressBytes: (Long) -> Unit): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val client = getOrCreateModel()
                var failure: Throwable? = null
                client.download().collect { status ->
                    when (status) {
                        is DownloadStatus.DownloadProgress -> onProgressBytes(status.totalBytesDownloaded)
                        is DownloadStatus.DownloadFailed -> failure = status.e
                        else -> Unit
                    }
                }
                failure?.let { throw it }
                Unit
            }
        }

    private suspend fun runPrompt(
        prompt: String,
        temperature: Float = 0.4f,
        maxTokens: Int = 256
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val client = getOrCreateModel()
            val status = client.checkStatus()
            if (status != FeatureStatus.AVAILABLE) {
                throw IllegalStateException(
                    when (status) {
                        FeatureStatus.DOWNLOADABLE -> "Модель Gemini Nano не загружена. Нажми «Скачать» на вкладке ИИ-Учитель."
                        FeatureStatus.DOWNLOADING -> "Модель Gemini Nano сейчас загружается…"
                        else -> "Gemini Nano (AICore) недоступен на этом устройстве."
                    }
                )
            }
            val request = generateContentRequest(TextPart(prompt)) {
                this.temperature = temperature
                this.maxOutputTokens = maxTokens
            }
            val response = client.generateContent(request)
            val text = response.candidates.firstOrNull()?.text?.trim().orEmpty()
            if (text.isBlank()) {
                throw IllegalStateException("Gemini Nano вернул пустой ответ")
            }
            text
        }
    }

    override suspend fun translateWithContext(
        text: String,
        contextSentence: String?
    ): Result<String> {
        val contextLine = contextSentence?.trim()?.takeIf {
            it.isNotBlank() && !it.equals(text.trim(), ignoreCase = true)
        }?.let { "\nКонтекст (твит): \"$it\"" }.orEmpty()

        val prompt = """
            Переведи английское слово, сленг или фразу на естественный живой русский язык с учётом контекста X (Twitter).
            Верни ТОЛЬКО сам перевод (без пояснений, кавычек и лишнего текста).
            Фраза: "$text"$contextLine
        """.trimIndent()

        return runPrompt(prompt, temperature = 0.2f, maxTokens = 120)
            .map { raw -> raw.trim().trim('"', '«', '»', '`') }
    }

    override suspend fun classifyAndExplain(
        selectedText: String,
        translation: String,
        contextSentence: String?,
        availableCategories: List<String>
    ): Result<AiEnrichmentResult> {
        val catsList = availableCategories.joinToString(", ")
        val ctx = contextSentence?.trim()?.takeIf { it.isNotBlank() } ?: "нет контекста"
        val prompt = """
            Ты опытный преподаватель английского для читателей X (Twitter).
            Проанализируй выражение и ответь СТРОГО валидным JSON без markdown-блоков:
            {
              "category": "одна категория строго из списка",
              "entryType": "WORD | PHRASE | IDIOM | SLANG | SENTENCE",
              "explanation": "краткое понятное объяснение смысла, оттенка или сленга на русском (1-2 предложения)",
              "grammar": "краткая грамматическая подсказка или нюанс употребления (1 предложение)",
              "examples": ["короткий пример 1 на EN — перевод на RU", "короткий пример 2 на EN — перевод на RU"]
            }
            Выражение: "$selectedText"
            Перевод: "$translation"
            Контекст твита: "$ctx"
            Доступные категории: $catsList
        """.trimIndent()

        return runPrompt(prompt, temperature = 0.3f, maxTokens = 320).map { raw ->
            GeminiNanoResponseParser.parseEnrichment(
                rawResponse = raw,
                availableCategories = availableCategories,
                fallbackEntryType = com.engtap.app.core.text.TextUtils.detectEntryType(selectedText)
            )
        }
    }

    override suspend fun generateExamples(targetText: String, count: Int): Result<List<String>> {
        val prompt = """
            Придумай $count коротких естественных примера в стиле твитов на английском с выражением "$targetText" и коротким переводом на русский.
            Каждый пример с новой строки в формате: EN — RU.
        """.trimIndent()
        return runPrompt(prompt, temperature = 0.6f, maxTokens = 200).map { raw ->
            raw.lines()
                .map { it.trim().removePrefix("-").removePrefix("•").trim() }
                .filter { it.isNotBlank() }
                .take(count)
        }
    }

    override suspend fun explainMistake(
        prompt: String,
        userAnswer: String,
        correctAnswer: String,
        contextSentence: String?
    ): Result<String> {
        val llmPrompt = """
            Ученик ошибся в упражнении по английскому. Коротко (1-2 предложения на русском) объясни разницу и как запомнить правильно.
            Задание: "$prompt"
            Ответ ученика: "$userAnswer"
            Правильный ответ: "$correctAnswer"
            ${contextSentence?.let { "Контекст: \"$it\"" }.orEmpty()}
        """.trimIndent()
        return runPrompt(llmPrompt, temperature = 0.4f, maxTokens = 160)
    }

    override suspend fun chat(
        history: List<AiChatMessage>,
        activeVocabulary: List<String>
    ): Result<String> {
        val vocabHint = activeVocabulary.take(15).joinToString(", ")
        val transcript = history.takeLast(8).joinToString("\n") { msg ->
            val label = if (msg.role == "user") "Ученик" else "Учитель"
            "$label: ${msg.text}"
        }
        val prompt = """
            Ты дружелюбный ИИ-учитель английского, помогающий учить слова из X (Twitter).
            Отвечай кратко, живо и по делу на русском (примеры давай на английском с переводом).
            ${if (vocabHint.isNotBlank()) "Словарь ученика для практики: $vocabHint" else ""}
            Диалог:
            $transcript
            Учитель:
        """.trimIndent()
        return runPrompt(prompt, temperature = 0.6f, maxTokens = 320)
    }

    fun close() {
        runCatching { model?.close() }
        model = null
    }
}

/**
 * Pure Kotlin resilient parser for Gemini Nano JSON responses (100% unit-testable).
 */
object GeminiNanoResponseParser {

    fun parseEnrichment(
        rawResponse: String,
        availableCategories: List<String>,
        fallbackEntryType: EntryType = EntryType.WORD
    ): AiEnrichmentResult {
        val cleaned = rawResponse
            .replace(Regex("```json", RegexOption.IGNORE_CASE), "")
            .replace("```", "")
            .trim()

        val jsonSlice = extractJsonObject(cleaned)
        if (jsonSlice != null) {
            val parsed = runCatching {
                val obj = JSONObject(jsonSlice)
                val rawCat = obj.optString("category", "").trim()
                val rawType = obj.optString("entryType", "").trim().uppercase()
                val explanation = obj.optString("explanation", "").trim()
                val grammar = obj.optString("grammar", "").trim()
                val examplesArr = obj.optJSONArray("examples") ?: JSONArray()
                val examples = mutableListOf<String>()
                for (i in 0 until examplesArr.length()) {
                    val ex = examplesArr.optString(i, "").trim()
                    if (ex.isNotBlank()) examples.add(ex)
                }

                AiEnrichmentResult(
                    suggestedCategoryName = matchCategory(rawCat, availableCategories),
                    suggestedEntryType = runCatching { EntryType.valueOf(rawType) }.getOrDefault(fallbackEntryType),
                    slangOrNuanceNote = explanation.ifBlank { "Разбор добавлен локальным Gemini Nano." },
                    grammarNote = grammar,
                    generatedExamples = examples
                )
            }.getOrNull()
            if (parsed != null) return parsed
        }

        // Plain-text graceful fallback if Gemini Nano didn't emit strict JSON
        return AiEnrichmentResult(
            suggestedCategoryName = matchCategory(cleaned, availableCategories),
            suggestedEntryType = fallbackEntryType,
            slangOrNuanceNote = cleaned.take(400),
            grammarNote = "",
            generatedExamples = emptyList()
        )
    }

    fun matchCategory(rawCandidate: String, availableCategories: List<String>): String {
        if (availableCategories.isEmpty()) return DefaultCategories.GENERAL_NAME
        val needle = rawCandidate.trim().lowercase()
        if (needle.isNotBlank()) {
            availableCategories.firstOrNull { it.lowercase() == needle }?.let { return it }
            availableCategories.firstOrNull {
                needle.contains(it.lowercase()) || it.lowercase().contains(needle)
            }?.let { return it }
            // Word-token overlap fallback (e.g. "IT" -> "IT и технологии", "Сленг" -> "Сленг и мемы")
            val firstWord = needle.split(Regex("[\\s,/]+")).firstOrNull { it.length >= 2 }
            if (firstWord != null) {
                availableCategories.firstOrNull { it.lowercase().contains(firstWord) }?.let { return it }
            }
        }
        return availableCategories.firstOrNull { it.equals(DefaultCategories.GENERAL_NAME, ignoreCase = true) }
            ?: availableCategories.last()
    }

    private fun extractJsonObject(text: String): String? {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return text.substring(start, end + 1)
    }
}
