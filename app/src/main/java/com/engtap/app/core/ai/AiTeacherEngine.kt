package com.engtap.app.core.ai

import com.engtap.app.data.local.entity.EntryType

enum class AiAvailabilityState(val labelRu: String) {
    AVAILABLE("Готов (Gemini Nano)"),
    DOWNLOADABLE("Можно скачать модель"),
    DOWNLOADING("Идёт загрузка модели…"),
    UNAVAILABLE("Gemini Nano недоступен")
}

data class AiEnrichmentResult(
    val suggestedCategoryName: String,
    val suggestedEntryType: EntryType,
    val slangOrNuanceNote: String,
    val grammarNote: String,
    val generatedExamples: List<String>
) {
    val combinedExplanation: String
        get() = listOf(slangOrNuanceNote.trim(), grammarNote.trim())
            .filter { it.isNotBlank() }
            .joinToString("\n")
}

data class AiChatMessage(
    val role: String, // "user" or "assistant"
    val text: String
)

/**
 * Contract for on-device Gemini Nano (Android AICore via com.google.mlkit:genai-prompt:1.0.0).
 */
interface AiTeacherEngine {
    suspend fun checkAvailability(): AiAvailabilityState

    suspend fun downloadModel(onProgressBytes: (Long) -> Unit = {}): Result<Unit>

    suspend fun translateWithContext(
        text: String,
        contextSentence: String?
    ): Result<String>

    suspend fun classifyAndExplain(
        selectedText: String,
        translation: String,
        contextSentence: String?,
        availableCategories: List<String>
    ): Result<AiEnrichmentResult>

    suspend fun generateExamples(
        targetText: String,
        count: Int = 2
    ): Result<List<String>>

    suspend fun explainMistake(
        prompt: String,
        userAnswer: String,
        correctAnswer: String,
        contextSentence: String?
    ): Result<String>

    suspend fun chat(
        history: List<AiChatMessage>,
        activeVocabulary: List<String>
    ): Result<String>
}
