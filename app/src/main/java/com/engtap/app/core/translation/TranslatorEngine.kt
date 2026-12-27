package com.engtap.app.core.translation

enum class TranslationEngineId(val displayName: String) {
    GOOGLE("Google"),
    GEMINI_NANO("Gemini Nano"),
    DEEPL("DeepL"),
    MLKIT("ML Kit")
}

data class TranslationResult(
    val translatedText: String,
    val engineUsed: TranslationEngineId,
    val alternatives: List<String> = emptyList(),
    val isFallback: Boolean = false,
    val fallbackReason: String? = null
)

interface TranslatorEngine {
    suspend fun translate(text: String): Result<String>
}
