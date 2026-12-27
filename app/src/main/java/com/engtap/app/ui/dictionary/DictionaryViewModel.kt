package com.engtap.app.ui.dictionary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.engtap.app.core.ai.AiTeacherEngine
import com.engtap.app.core.translation.HybridTranslator
import com.engtap.app.core.tts.TtsManager
import org.json.JSONArray
import com.engtap.app.data.local.dao.CategoryWithCount
import com.engtap.app.data.local.dao.VocabWithCategory
import com.engtap.app.data.local.entity.EntryType
import com.engtap.app.data.local.entity.VocabEntryEntity
import com.engtap.app.data.repository.VocabRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DictionaryFilterState(
    val query: String = "",
    val selectedCategoryId: Long? = null,
    val selectedEntryType: EntryType? = null
)

data class DictionaryToastEvent(
    val message: String,
    val undoEntry: VocabEntryEntity? = null
)

class DictionaryViewModel(
    private val vocabRepository: VocabRepository,
    private val hybridTranslator: HybridTranslator,
    private val aiTeacherEngine: AiTeacherEngine,
    private val ttsManager: TtsManager
) : ViewModel() {

    private val _filterState = MutableStateFlow(DictionaryFilterState())
    val filterState: StateFlow<DictionaryFilterState> = _filterState.asStateFlow()

    val categoriesWithCounts: StateFlow<List<CategoryWithCount>> = vocabRepository
        .observeCategoriesWithCounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val entries: StateFlow<List<VocabWithCategory>> = _filterState
        .flatMapLatest { filter ->
            vocabRepository.observeFilteredEntries(
                query = filter.query,
                categoryId = filter.selectedCategoryId,
                entryType = filter.selectedEntryType
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val totalCount: StateFlow<Int> = vocabRepository
        .observeTotalCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _manualTranslateBusy = MutableStateFlow(false)
    val manualTranslateBusy: StateFlow<Boolean> = _manualTranslateBusy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _toastEvent = MutableStateFlow<DictionaryToastEvent?>(null)
    val toastEvent: StateFlow<DictionaryToastEvent?> = _toastEvent.asStateFlow()

    private fun showToast(message: String, undoEntry: VocabEntryEntity? = null) {
        _message.value = message
        _toastEvent.value = DictionaryToastEvent(message = message, undoEntry = undoEntry)
    }

    fun setQuery(query: String) {
        _filterState.value = _filterState.value.copy(query = query)
    }

    fun clearAllFilters() {
        _filterState.value = DictionaryFilterState()
    }

    fun selectCategory(categoryId: Long?) {
        val current = _filterState.value.selectedCategoryId
        _filterState.value = _filterState.value.copy(
            selectedCategoryId = if (current == categoryId) null else categoryId
        )
    }

    fun selectEntryType(type: EntryType?) {
        val current = _filterState.value.selectedEntryType
        _filterState.value = _filterState.value.copy(
            selectedEntryType = if (current == type) null else type
        )
    }

    fun speak(text: String) {
        ttsManager.speak(text)
    }

    fun translateForDialog(
        text: String,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (text.isBlank()) return
        viewModelScope.launch {
            _manualTranslateBusy.value = true
            hybridTranslator.translate(text)
                .onSuccess { res ->
                    val suffix = if (res.isFallback) " (ML Kit фолбэк)" else ""
                    if (suffix.isNotEmpty()) {
                        showToast("Переведено через ML Kit (DeepL недоступен)")
                    }
                    onResult(res.translatedText)
                }
                .onFailure { err ->
                    onError(err.message ?: "Ошибка перевода")
                }
            _manualTranslateBusy.value = false
        }
    }

    fun addManualEntry(
        originalText: String,
        translation: String,
        contextSentence: String?,
        categoryId: Long?,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            val res = vocabRepository.saveEntry(
                originalText = originalText,
                translation = translation,
                contextSentence = contextSentence,
                categoryId = categoryId,
                sourceApp = "manual"
            )
            showToast(
                if (res.alreadyExisted) "Такая запись уже есть в словаре"
                else "Добавлено в словарь"
            )
            onDone()
        }
    }

    fun updateEntry(entry: VocabEntryEntity) {
        viewModelScope.launch {
            vocabRepository.updateEntry(entry)
            showToast("Изменения сохранены")
        }
    }

    fun deleteEntry(entry: VocabEntryEntity) {
        viewModelScope.launch {
            vocabRepository.deleteEntry(entry)
            showToast("Запись удалена", undoEntry = entry)
        }
    }

    fun undoDelete(entry: VocabEntryEntity) {
        viewModelScope.launch {
            vocabRepository.restoreEntry(entry)
            showToast("Запись восстановлена")
        }
    }

    fun analyzeWithAi(
        entry: VocabEntryEntity,
        onResult: (explanation: String, categoryId: Long) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            val categories = vocabRepository.getAllCategories()
            val catNames = categories.map { it.name }
            aiTeacherEngine.classifyAndExplain(
                selectedText = entry.originalText,
                translation = entry.translation,
                contextSentence = entry.contextSentence,
                availableCategories = catNames
            ).onSuccess { data ->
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
                onResult(data.combinedExplanation, matchedCat?.id ?: entry.categoryId)
            }.onFailure { err ->
                onError(err.message ?: "Gemini Nano недоступен")
            }
        }
    }

    fun clearMessage() {
        _message.value = null
        _toastEvent.value = null
    }

    fun notifyMessage(msg: String) {
        showToast(msg)
    }

    class Factory(
        private val vocabRepository: VocabRepository,
        private val hybridTranslator: HybridTranslator,
        private val aiTeacherEngine: AiTeacherEngine,
        private val ttsManager: TtsManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DictionaryViewModel(vocabRepository, hybridTranslator, aiTeacherEngine, ttsManager) as T
        }
    }
}
