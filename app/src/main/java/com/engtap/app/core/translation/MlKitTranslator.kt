package com.engtap.app.core.translation

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

/**
 * Fully offline on-device EN -> RU translation via ML Kit Translation.
 * The model (~30 MB) is downloaded once without requiring Wi-Fi so it never stalls on cellular.
 */
class MlKitTranslator : TranslatorEngine {

    private val modelMutex = Mutex()

    private val options = TranslatorOptions.Builder()
        .setSourceLanguage(TranslateLanguage.ENGLISH)
        .setTargetLanguage(TranslateLanguage.RUSSIAN)
        .build()

    private val client = Translation.getClient(options)
    private val modelManager = RemoteModelManager.getInstance()
    private val russianModel = TranslateRemoteModel.Builder(TranslateLanguage.RUSSIAN).build()
    private val englishModel = TranslateRemoteModel.Builder(TranslateLanguage.ENGLISH).build()

    suspend fun isModelDownloaded(): Boolean {
        return runCatching {
            val ruReady = modelManager.isModelDownloaded(russianModel).await()
            val enReady = modelManager.isModelDownloaded(englishModel).await()
            ruReady && enReady
        }.getOrDefault(false)
    }

    suspend fun ensureModelDownloaded(): Result<Unit> = modelMutex.withLock {
        runCatching {
            // Do NOT enforce requireWifi(), otherwise download stalls on cellular/emulator
            val conditions = DownloadConditions.Builder().build()
            client.downloadModelIfNeeded(conditions).await()
            Unit
        }
    }

    override suspend fun translate(text: String): Result<String> {
        val cleaned = text.trim()
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("Пустой текст для перевода"))
        }
        return runCatching {
            if (!isModelDownloaded()) {
                ensureModelDownloaded().getOrThrow()
            }
            client.translate(cleaned).await().trim()
        }
    }

    fun close() {
        runCatching { client.close() }
    }
}
