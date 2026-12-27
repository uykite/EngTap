package com.engtap.app.ui.practice

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.engtap.app.core.ai.AiTeacherEngine
import com.engtap.app.core.training.ReviewGrade
import com.engtap.app.core.training.SrsScheduler
import com.engtap.app.core.training.SrsUpdate
import com.engtap.app.core.training.StudyFilter
import com.engtap.app.core.training.TrainingMode
import com.engtap.app.core.training.TrainingQuestion
import com.engtap.app.core.training.TrainingSessionBuilder
import com.engtap.app.core.training.TranslationDirection
import com.engtap.app.core.translation.MlKitTranslator
import com.engtap.app.core.tts.TtsManager
import com.engtap.app.data.local.dao.CategoryWithCount
import com.engtap.app.data.local.dao.VocabWithCategory
import com.engtap.app.data.local.entity.UserStatsEntity
import com.engtap.app.data.local.entity.VocabEntryEntity
import com.engtap.app.data.preferences.AppSettings
import com.engtap.app.data.preferences.SettingsRepository
import com.engtap.app.data.repository.VocabRepository
import com.engtap.app.overlay.OverlayStateHolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ActiveTrainingSession(
    val sessionId: Long = System.currentTimeMillis(),
    val mode: TrainingMode,
    val title: String,
    val questions: List<TrainingQuestion>,
    val pool: List<VocabWithCategory>
)

data class PracticeUiState(
    val totalWords: Int = 0,
    val wordsToday: Int = 0,
    val dueCount: Int = 0,
    val newWordsCount: Int = 0,
    val learningWordsCount: Int = 0,
    val masteredWordsCount: Int = 0,
    val hardWordsCount: Int = 0,
    val filteredCount: Int = 0,
    val stats: UserStatsEntity = UserStatsEntity(),
    val categoriesWithWords: List<CategoryWithCount> = emptyList(),
    val selectedFilter: StudyFilter = StudyFilter.DUE_REVIEW,
    val selectedCategoryId: Long? = null,
    val selectedDirection: TranslationDirection = TranslationDirection.EN_TO_RU,
    val sessionLength: Int = 10,
    val autoSpeak: Boolean = true,
    val allEntries: List<VocabWithCategory> = emptyList(),
    val isOverlayEnabled: Boolean = false,
    val isMlKitReady: Boolean = false,
    val isDownloadingModel: Boolean = false,
    val modelMessage: String? = null
)

class PracticeViewModel(
    private val vocabRepository: VocabRepository,
    private val settingsRepository: SettingsRepository,
    private val mlKitTranslator: MlKitTranslator,
    private val ttsManager: TtsManager,
    private val aiTeacherEngine: AiTeacherEngine
) : ViewModel() {

    private val _isOverlayEnabled = MutableStateFlow(false)
    private val _isMlKitReady = MutableStateFlow(false)
    private val _isDownloadingModel = MutableStateFlow(false)
    private val _modelMessage = MutableStateFlow<String?>(null)

    private val _selectedFilter = MutableStateFlow(StudyFilter.DUE_REVIEW)
    private val _selectedCategoryId = MutableStateFlow<Long?>(null)

    private val _activeSession = MutableStateFlow<ActiveTrainingSession?>(null)
    val activeSession: StateFlow<ActiveTrainingSession?> = _activeSession.asStateFlow()

    private val baseData = combine(
        vocabRepository.observeTotalCount(),
        vocabRepository.observeTodayCount(),
        vocabRepository.observeStats(),
        vocabRepository.observeCategoriesWithCounts(),
        vocabRepository.observeAllEntries()
    ) { total, today, stats, cats, entries ->
        BasePracticeData(total, today, stats ?: UserStatsEntity(), cats.filter { it.wordCount > 0 }, entries)
    }

    private val setupData = combine(
        _isOverlayEnabled,
        _isMlKitReady,
        _isDownloadingModel,
        _modelMessage
    ) { overlay, mlKit, downloading, msg ->
        SetupStatus(overlay, mlKit, downloading, msg)
    }

    private val configData = combine(
        _selectedFilter,
        _selectedCategoryId,
        settingsRepository.settingsFlow
    ) { filter, catId, settings ->
        Triple(filter, catId, settings)
    }

    val uiState: StateFlow<PracticeUiState> = combine(
        baseData,
        configData,
        setupData
    ) { base, (filter, catId, settings), setup ->
        val now = System.currentTimeMillis()
        val direction = runCatching {
            TranslationDirection.valueOf(settings.trainingDirection)
        }.getOrDefault(TranslationDirection.EN_TO_RU)

        val filtered = TrainingSessionBuilder.filterEntries(base.entries, filter, catId, now)
        val due = base.entries.count { SrsScheduler.isDueForReview(it.entry, now) }
        val newWords = base.entries.count { it.entry.reviewCount == 0 }
        val masteredWords = base.entries.count { it.entry.masteryLevel >= 4 }
        val learningWords = (base.entries.size - newWords - masteredWords).coerceAtLeast(0)
        val hardWords = base.entries.count { SrsScheduler.isHardWord(it.entry) }

        PracticeUiState(
            totalWords = base.total,
            wordsToday = base.today,
            dueCount = due,
            newWordsCount = newWords,
            learningWordsCount = learningWords,
            masteredWordsCount = masteredWords,
            hardWordsCount = hardWords,
            filteredCount = filtered.size,
            stats = base.stats,
            categoriesWithWords = base.categoriesWithWords,
            selectedFilter = filter,
            selectedCategoryId = catId,
            selectedDirection = direction,
            sessionLength = settings.trainingSessionLength,
            autoSpeak = settings.trainingAutoSpeak,
            allEntries = base.entries,
            isOverlayEnabled = setup.overlayEnabled,
            isMlKitReady = setup.mlKitReady,
            isDownloadingModel = setup.downloading,
            modelMessage = setup.modelMessage
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PracticeUiState())

    init {
        refreshModelStatus()
    }

    fun selectFilter(filter: StudyFilter) {
        _selectedFilter.value = filter
    }

    fun selectCategory(categoryId: Long?) {
        _selectedCategoryId.value = if (_selectedCategoryId.value == categoryId) null else categoryId
    }

    fun selectDirection(direction: TranslationDirection) {
        viewModelScope.launch {
            settingsRepository.setTrainingDirection(direction.name)
        }
    }

    fun selectSessionLength(length: Int) {
        viewModelScope.launch {
            settingsRepository.setTrainingSessionLength(length)
        }
    }

    fun toggleAutoSpeak(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setTrainingAutoSpeak(enabled)
        }
    }

    fun refreshSetupStatus(context: Context) {
        _isOverlayEnabled.value = OverlayStateHolder.isAccessibilityServiceEnabled(context)
        refreshModelStatus()
    }

    private fun refreshModelStatus() {
        viewModelScope.launch {
            _isMlKitReady.value = mlKitTranslator.isModelDownloaded()
        }
    }

    fun downloadMlKitModel() {
        if (_isDownloadingModel.value) return
        viewModelScope.launch {
            _isDownloadingModel.value = true
            _modelMessage.value = "Загружаю пакет EN→RU (~30 МБ)…"
            mlKitTranslator.ensureModelDownloaded()
                .onSuccess {
                    _isMlKitReady.value = true
                    _modelMessage.value = "Офлайн-модель ML Kit готова!"
                }
                .onFailure { err ->
                    _modelMessage.value = "Не удалось скачать: ${err.message ?: "проверьте сеть"}"
                }
            _isDownloadingModel.value = false
        }
    }

    fun startMode(mode: TrainingMode, overrideFilter: StudyFilter? = null) {
        val state = uiState.value
        val activeFilter = overrideFilter ?: state.selectedFilter
        val catId = if (overrideFilter == StudyFilter.HARD) null else state.selectedCategoryId
        val byCategory = if (catId == null) {
            state.allEntries
        } else {
            state.allEntries.filter { it.category.id == catId }
        }
        val filtered = TrainingSessionBuilder.filterEntries(
            allEntries = state.allEntries,
            filter = activeFilter,
            categoryId = catId
        ).ifEmpty {
            // If user explicitly starts training with 0 due/new items, fall back smoothly by review urgency
            byCategory.sortedBy { it.entry.nextReviewAt }.ifEmpty { state.allEntries }
        }
        if (filtered.isEmpty()) return

        val questions = TrainingSessionBuilder.buildSession(
            mode = mode,
            entries = filtered,
            allPool = state.allEntries,
            direction = state.selectedDirection,
            maxItems = state.sessionLength
        )
        if (questions.isNotEmpty()) {
            val title = if (overrideFilter == StudyFilter.HARD) "Трудные слова" else mode.titleRu
            _activeSession.value = ActiveTrainingSession(
                sessionId = System.nanoTime(),
                mode = mode,
                title = title,
                questions = questions,
                pool = state.allEntries
            )
        }
    }

    fun startTargetedSession(entryIds: List<Long>, title: String = "Работа над ошибками") {
        val state = uiState.value
        val targetSet = entryIds.toSet()
        val targets = state.allEntries.filter { it.entry.id in targetSet }
        if (targets.isEmpty()) return

        val questions = TrainingSessionBuilder.buildSession(
            mode = TrainingMode.SMART_MIX,
            entries = targets,
            allPool = state.allEntries,
            direction = state.selectedDirection,
            maxItems = targets.size.coerceAtLeast(1)
        )
        if (questions.isNotEmpty()) {
            _activeSession.value = ActiveTrainingSession(
                sessionId = System.nanoTime(),
                mode = TrainingMode.SMART_MIX,
                title = title,
                questions = questions,
                pool = state.allEntries
            )
        }
    }

    suspend fun recordWordGrade(entryId: Long, grade: ReviewGrade): SrsUpdate? {
        return vocabRepository.recordWordReviewGrade(entryId, grade)
    }

    suspend fun markWordMastered(entryId: Long): SrsUpdate? {
        return vocabRepository.markEntryAsMastered(entryId)
    }

    fun updateEntryInSession(
        entry: VocabEntryEntity,
        newOriginal: String,
        newTranslation: String,
        newContext: String?
    ) {
        val cleanedOriginal = newOriginal.trim().replace(Regex("\\s+"), " ")
        val cleanedTranslation = newTranslation.trim()
        val cleanedContext = newContext?.trim()?.takeIf { it.isNotBlank() }
        if (cleanedOriginal.isBlank() || cleanedTranslation.isBlank()) return

        val updatedEntity = entry.copy(
            originalText = cleanedOriginal,
            translation = cleanedTranslation,
            contextSentence = cleanedContext
        )

        viewModelScope.launch {
            vocabRepository.updateEntry(updatedEntity)
        }

        val current = _activeSession.value ?: return
        val matchingCategory = current.pool.firstOrNull { it.entry.id == entry.id }?.category ?: return
        val updatedWithCategory = VocabWithCategory(entry = updatedEntity, category = matchingCategory)
        val newPool = current.pool.map { if (it.entry.id == entry.id) updatedWithCategory else it }
        val newQuestions = current.questions.map { q ->
            TrainingSessionBuilder.refreshQuestionWithEntry(q, updatedWithCategory, newPool)
        }
        _activeSession.value = current.copy(questions = newQuestions, pool = newPool)
    }

    suspend fun explainMistake(
        prompt: String,
        userAnswer: String,
        correctAnswer: String,
        contextSentence: String?
    ): Result<String> {
        return aiTeacherEngine.explainMistake(
            prompt = prompt,
            userAnswer = userAnswer,
            correctAnswer = correctAnswer,
            contextSentence = contextSentence
        )
    }

    fun finishSession(xpEarned: Int) {
        viewModelScope.launch {
            vocabRepository.recordLessonCompleted(xpEarned)
            _activeSession.value = null
        }
    }

    fun restartCurrentModeAfterFinish(xpEarned: Int) {
        val currentMode = _activeSession.value?.mode ?: TrainingMode.SMART_MIX
        viewModelScope.launch {
            vocabRepository.recordLessonCompleted(xpEarned)
            startMode(currentMode)
        }
    }

    fun practiceMissedAfterFinish(xpEarned: Int, missedIds: List<Long>) {
        viewModelScope.launch {
            vocabRepository.recordLessonCompleted(xpEarned)
            startTargetedSession(missedIds)
        }
    }

    fun closeSession() {
        _activeSession.value = null
    }

    fun speak(text: String, slow: Boolean = false) {
        ttsManager.speak(text, speechRate = if (slow) 0.68f else 0.95f)
    }

    private data class BasePracticeData(
        val total: Int,
        val today: Int,
        val stats: UserStatsEntity,
        val categoriesWithWords: List<CategoryWithCount>,
        val entries: List<VocabWithCategory>
    )

    private data class SetupStatus(
        val overlayEnabled: Boolean,
        val mlKitReady: Boolean,
        val downloading: Boolean,
        val modelMessage: String?
    )

    class Factory(
        private val vocabRepository: VocabRepository,
        private val settingsRepository: SettingsRepository,
        private val mlKitTranslator: MlKitTranslator,
        private val ttsManager: TtsManager,
        private val aiTeacherEngine: AiTeacherEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PracticeViewModel(
                vocabRepository = vocabRepository,
                settingsRepository = settingsRepository,
                mlKitTranslator = mlKitTranslator,
                ttsManager = ttsManager,
                aiTeacherEngine = aiTeacherEngine
            ) as T
        }
    }
}
