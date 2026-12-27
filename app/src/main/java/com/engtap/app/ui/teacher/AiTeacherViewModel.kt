package com.engtap.app.ui.teacher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.engtap.app.core.ai.AiAvailabilityState
import com.engtap.app.core.ai.AiChatMessage
import com.engtap.app.core.ai.AiTeacherEngine
import com.engtap.app.data.repository.VocabRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray

class AiTeacherViewModel(
    private val aiTeacherEngine: AiTeacherEngine,
    private val vocabRepository: VocabRepository
) : ViewModel() {

    val pendingCount: StateFlow<Int> = vocabRepository.observePendingAiCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _availability = MutableStateFlow(AiAvailabilityState.UNAVAILABLE)
    val availability: StateFlow<AiAvailabilityState> = _availability.asStateFlow()

    private val _isDownloading = MutableStateFlow(false)
    val isDownloading: StateFlow<Boolean> = _isDownloading.asStateFlow()

    private val _downloadProgressMb = MutableStateFlow<Long?>(null)
    val downloadProgressMb: StateFlow<Long?> = _downloadProgressMb.asStateFlow()

    private val _isEnriching = MutableStateFlow(false)
    val isEnriching: StateFlow<Boolean> = _isEnriching.asStateFlow()

    private val _enrichProgressText = MutableStateFlow<String?>(null)
    val enrichProgressText: StateFlow<String?> = _enrichProgressText.asStateFlow()

    private val _messages = MutableStateFlow(
        listOf(
            AiChatMessage(
                role = "assistant",
                text = "Привет! Я твой локальный ИИ-учитель (Gemini Nano). Могу разобрать твои слова из X, объяснить сленг или устроить мини-диалог для практики."
            )
        )
    )
    val messages: StateFlow<List<AiChatMessage>> = _messages.asStateFlow()

    private val _isChatBusy = MutableStateFlow(false)
    val isChatBusy: StateFlow<Boolean> = _isChatBusy.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    init {
        refreshAvailability()
    }

    fun refreshAvailability() {
        viewModelScope.launch {
            _availability.value = aiTeacherEngine.checkAvailability()
        }
    }

    fun downloadModel() {
        if (_isDownloading.value) return
        viewModelScope.launch {
            _isDownloading.value = true
            _availability.value = AiAvailabilityState.DOWNLOADING
            _downloadProgressMb.value = 0L
            aiTeacherEngine.downloadModel { bytes ->
                _downloadProgressMb.value = bytes / (1024L * 1024L)
            }.onSuccess {
                _statusBanner.value = "Gemini Nano загружен и готов!"
            }.onFailure { err ->
                _statusBanner.value = "Не удалось скачать модель: ${err.message ?: "проверьте AICore"}"
            }
            _isDownloading.value = false
            _downloadProgressMb.value = null
            _availability.value = aiTeacherEngine.checkAvailability()
        }
    }

    fun enrichPendingWords() {
        if (_isEnriching.value) return
        viewModelScope.launch {
            val pending = vocabRepository.getPendingAiEntries(limit = 15)
            if (pending.isEmpty()) {
                _statusBanner.value = "Все слова уже разобраны ИИ!"
                return@launch
            }
            val categories = vocabRepository.getAllCategories()
            val catNames = categories.map { it.name }

            _isEnriching.value = true
            var enrichedOk = 0
            pending.forEachIndexed { idx, entry ->
                _enrichProgressText.value = "Разбираю ${idx + 1} / ${pending.size}: «${entry.originalText}»"
                val result = aiTeacherEngine.classifyAndExplain(
                    selectedText = entry.originalText,
                    translation = entry.translation,
                    contextSentence = entry.contextSentence,
                    availableCategories = catNames
                )
                if (result.isSuccess) {
                    val data = result.getOrThrow()
                    val matchedCat = categories.firstOrNull {
                        it.name.equals(data.suggestedCategoryName, ignoreCase = true)
                    }
                    val examplesJson = data.generatedExamples.takeIf { it.isNotEmpty() }?.let { list ->
                        JSONArray().apply { list.forEach { put(it) } }.toString()
                    }
                    vocabRepository.applyAiEnrichment(
                        entryId = entry.id,
                        categoryId = matchedCat?.id,
                        entryType = data.suggestedEntryType,
                        explanation = data.combinedExplanation,
                        examplesJson = examplesJson
                    )
                    enrichedOk++
                } else {
                    _statusBanner.value = result.exceptionOrNull()?.message ?: "Ошибка Gemini Nano"
                    _isEnriching.value = false
                    _enrichProgressText.value = null
                    return@launch
                }
            }
            _statusBanner.value = "Готово! Разобрано слов: $enrichedOk"
            _isEnriching.value = false
            _enrichProgressText.value = null
        }
    }

    fun sendMessage(userText: String) {
        val cleaned = userText.trim()
        if (cleaned.isBlank() || _isChatBusy.value) return

        val updated = _messages.value + AiChatMessage(role = "user", text = cleaned)
        _messages.value = updated
        _isChatBusy.value = true

        viewModelScope.launch {
            val vocabWords = runCatching {
                vocabRepository.observeAllEntries().first().take(15).map { it.entry.originalText }
            }.getOrDefault(emptyList())

            aiTeacherEngine.chat(updated, vocabWords)
                .onSuccess { reply ->
                    _messages.value = _messages.value + AiChatMessage(role = "assistant", text = reply)
                }
                .onFailure { err ->
                    _messages.value = _messages.value + AiChatMessage(
                        role = "assistant",
                        text = "⚠️ ${err.message ?: "Gemini Nano недоступен. Проверь статус модели выше."}"
                    )
                }
            _isChatBusy.value = false
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    class Factory(
        private val aiTeacherEngine: AiTeacherEngine,
        private val vocabRepository: VocabRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AiTeacherViewModel(aiTeacherEngine, vocabRepository) as T
        }
    }
}
