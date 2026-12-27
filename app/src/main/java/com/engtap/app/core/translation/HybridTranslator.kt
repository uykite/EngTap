package com.engtap.app.core.translation

import com.engtap.app.core.ai.AiTeacherEngine
import com.engtap.app.data.preferences.SettingsRepository
import com.engtap.app.data.preferences.TranslatorMode

/**
 * Multi-engine translator with graceful cascading fallbacks:
 * - GOOGLE_ONLINE (default): Google Translate (free, accurate + alternatives) -> ML Kit Offline
 * - GEMINI_NANO: On-device Gemini Nano (context/slang-aware) -> Google Translate -> ML Kit Offline
 * - DEEPL_WITH_FALLBACK: DeepL API -> Google Translate -> ML Kit Offline
 * - MLKIT_OFFLINE: Offline ML Kit Translation directly
 */
class HybridTranslator(
    private val settingsRepository: SettingsRepository,
    val mlKitTranslator: MlKitTranslator,
    val googleTranslateClient: GoogleTranslateClient,
    val aiTeacherEngine: AiTeacherEngine
) {

    suspend fun translate(text: String, contextSentence: String? = null): Result<TranslationResult> {
        val settings = settingsRepository.getSettings()
        return when (settings.translatorMode) {
            TranslatorMode.GOOGLE_ONLINE -> translateGoogleWithMlKitFallback(text, null)

            TranslatorMode.GEMINI_NANO -> {
                val nanoRes = aiTeacherEngine.translateWithContext(text, contextSentence)
                if (nanoRes.isSuccess) {
                    Result.success(
                        TranslationResult(
                            translatedText = nanoRes.getOrThrow(),
                            engineUsed = TranslationEngineId.GEMINI_NANO
                        )
                    )
                } else {
                    val reason = nanoRes.exceptionOrNull()?.message ?: "Gemini Nano недоступен"
                    translateGoogleWithMlKitFallback(text, reason)
                }
            }

            TranslatorMode.DEEPL_WITH_FALLBACK -> {
                if (settings.deepLApiKey.isNotBlank()) {
                    val deepLRes = DeepLTranslator(apiKeyProvider = { settings.deepLApiKey }).translate(text)
                    if (deepLRes.isSuccess) {
                        return Result.success(
                            TranslationResult(
                                translatedText = deepLRes.getOrThrow(),
                                engineUsed = TranslationEngineId.DEEPL
                            )
                        )
                    }
                    val reason = deepLRes.exceptionOrNull()?.message ?: "Ошибка DeepL"
                    translateGoogleWithMlKitFallback(text, reason)
                } else {
                    translateGoogleWithMlKitFallback(text, "Не указан ключ DeepL")
                }
            }

            TranslatorMode.MLKIT_OFFLINE -> {
                mlKitTranslator.translate(text).map { translated ->
                    TranslationResult(
                        translatedText = translated,
                        engineUsed = TranslationEngineId.MLKIT
                    )
                }
            }
        }
    }

    private suspend fun translateGoogleWithMlKitFallback(
        text: String,
        priorFallbackReason: String?
    ): Result<TranslationResult> {
        val googleRes = googleTranslateClient.translateDetailed(text)
        if (googleRes.isSuccess) {
            val data = googleRes.getOrThrow()
            return Result.success(
                TranslationResult(
                    translatedText = data.primaryTranslation,
                    engineUsed = TranslationEngineId.GOOGLE,
                    alternatives = data.alternatives,
                    isFallback = priorFallbackReason != null,
                    fallbackReason = priorFallbackReason
                )
            )
        }
        val reason = googleRes.exceptionOrNull()?.message ?: priorFallbackReason ?: "Нет сети"
        return mlKitTranslator.translate(text).map { translated ->
            TranslationResult(
                translatedText = translated,
                engineUsed = TranslationEngineId.MLKIT,
                isFallback = true,
                fallbackReason = reason
            )
        }
    }

    suspend fun testDeepL(apiKey: String, sampleText: String = "That tweet is spot on."): Result<String> {
        return DeepLTranslator(apiKeyProvider = { apiKey }).translate(sampleText)
    }
}
