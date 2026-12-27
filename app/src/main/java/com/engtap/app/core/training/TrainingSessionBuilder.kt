package com.engtap.app.core.training

import com.engtap.app.data.local.dao.VocabWithCategory
import org.json.JSONArray
import kotlin.math.min
import kotlin.random.Random

enum class TrainingMode(val titleRu: String, val subtitleRu: String) {
    SMART_MIX("Умный микс", "Адаптивный подбор заданий"),
    FLASHCARDS("Карточки", "3D-переворот и SRS"),
    QUIZ("Викторина", "Выбор и контекст"),
    LISTENING("Аудирование", "На слух: 1x и 0.7x"),
    WORD_BUILDER("Сборка", "Плитки слов и букв"),
    MATCHING("Найди пары", "Соедини EN ↔ RU"),
    TYPING("Письмо", "Ввод и пропуск в твите")
}

enum class TranslationDirection(val labelRu: String) {
    EN_TO_RU("EN → RU"),
    RU_TO_EN("RU → EN"),
    MIXED("Микс")
}

enum class StudyFilter(val labelRu: String) {
    DUE_REVIEW("На повторение"),
    HARD("Трудные"),
    NEW_ONLY("Новые"),
    ALL("Все слова")
}

enum class AnswerMatchResult {
    EXACT,
    TYPO,
    WRONG
}

data class MatchPair(
    val entryId: Long,
    val english: String,
    val russian: String
)

sealed class TrainingQuestion {
    abstract val primaryEntryId: Long

    data class Flashcard(
        val item: VocabWithCategory,
        val showRussianFirst: Boolean,
        val examples: List<String> = emptyList()
    ) : TrainingQuestion() {
        override val primaryEntryId: Long get() = item.entry.id
    }

    data class Quiz(
        val item: VocabWithCategory,
        val promptText: String,
        val correctAnswer: String,
        val options: List<String>,
        val isEnPrompt: Boolean,
        val contextWithBlank: String? = null,
        val fullContext: String? = null
    ) : TrainingQuestion() {
        override val primaryEntryId: Long get() = item.entry.id
    }

    data class Listening(
        val item: VocabWithCategory,
        val audioText: String,
        val options: List<String>,
        val correctAnswer: String,
        val isTypingVariant: Boolean,
        val isEnOptions: Boolean
    ) : TrainingQuestion() {
        override val primaryEntryId: Long get() = item.entry.id
    }

    data class WordBuilder(
        val item: VocabWithCategory,
        val promptText: String,
        val targetTokens: List<String>,
        val shuffledTiles: List<String>,
        val isLetterMode: Boolean
    ) : TrainingQuestion() {
        override val primaryEntryId: Long get() = item.entry.id
    }

    data class MatchingRound(
        val pairs: List<MatchPair>,
        val rightColumnShuffled: List<MatchPair>
    ) : TrainingQuestion() {
        override val primaryEntryId: Long get() = pairs.firstOrNull()?.entryId ?: 0L
    }

    data class Typing(
        val item: VocabWithCategory,
        val promptText: String,
        val contextWithBlank: String? = null,
        val fullContext: String? = null,
        val expectedAnswer: String
    ) : TrainingQuestion() {
        override val primaryEntryId: Long get() = item.entry.id
    }
}

/**
 * Pure Kotlin adaptive generator for all EngTap training modes (100% unit-testable).
 */
object TrainingSessionBuilder {

    private val fallbackRuDistractors = listOf(
        "влияние", "сделка", "навык", "оттенок", "подход", "привычка",
        "вывод", "повод", "смысл", "опыт", "случай", "усилие"
    )
    private val fallbackEnDistractors = listOf(
        "insight", "approach", "outcome", "pattern", "habit", "issue",
        "effort", "impact", "shift", "claim", "trend", "layer"
    )

    fun buildSession(
        mode: TrainingMode,
        entries: List<VocabWithCategory>,
        allPool: List<VocabWithCategory>,
        direction: TranslationDirection = TranslationDirection.EN_TO_RU,
        maxItems: Int = 10,
        random: Random = Random.Default
    ): List<TrainingQuestion> {
        if (entries.isEmpty()) return emptyList()
        val limit = maxItems.coerceAtLeast(1)
        val pool = if (allPool.isEmpty()) entries else allPool

        val selected = if (mode == TrainingMode.SMART_MIX) {
            selectWithPriorityBuckets(entries, limit, random)
        } else {
            entries.shuffled(random).take(limit)
        }

        return when (mode) {
            TrainingMode.FLASHCARDS -> selected.mapIndexed { idx, item ->
                buildFlashcard(item, isRussianFirst(direction, idx))
            }

            TrainingMode.QUIZ -> selected.mapIndexed { idx, item ->
                buildQuiz(item, pool, isRussianFirst(direction, idx), random)
            }

            TrainingMode.LISTENING -> selected.mapIndexed { idx, item ->
                val isTyping = item.entry.originalText.trim().length <= 24 && idx % 3 == 2
                buildListening(item, pool, isTyping, direction, random)
            }

            TrainingMode.WORD_BUILDER -> selected.map { item ->
                buildWordBuilder(item, random)
            }

            TrainingMode.MATCHING -> {
                val eligible = selected.filter { isSuitableForMatching(it) }
                    .ifEmpty { selected }
                val rounds = mutableListOf<TrainingQuestion.MatchingRound>()
                for (chunk in eligible.chunked(5)) {
                    val pairs = chunk.map {
                        MatchPair(it.entry.id, it.entry.originalText, it.entry.translation)
                    }
                    if (pairs.isNotEmpty()) {
                        rounds.add(
                            TrainingQuestion.MatchingRound(
                                pairs = pairs,
                                rightColumnShuffled = pairs.shuffled(random)
                            )
                        )
                    }
                }
                rounds
            }

            TrainingMode.TYPING -> selected.map { item ->
                buildTyping(item)
            }

            TrainingMode.SMART_MIX -> buildAdaptiveSmartMix(selected, pool, direction, random)
        }
    }

    private fun selectWithPriorityBuckets(
        entries: List<VocabWithCategory>,
        limit: Int,
        random: Random
    ): List<VocabWithCategory> {
        if (entries.size <= limit) return entries.shuffled(random)
        val bucketSize = 4
        return entries
            .chunked(bucketSize)
            .flatMap { it.shuffled(random) }
            .take(limit)
    }

    private fun buildAdaptiveSmartMix(
        selected: List<VocabWithCategory>,
        pool: List<VocabWithCategory>,
        direction: TranslationDirection,
        random: Random
    ): List<TrainingQuestion> {
        val questions = mutableListOf<TrainingQuestion>()
        selected.forEachIndexed { idx, item ->
            val mastery = item.entry.masteryLevel
            val originalLen = item.entry.originalText.trim().length
            val q = when {
                mastery <= 0 -> {
                    if (idx % 2 == 0) {
                        buildFlashcard(item, isRussianFirst(direction, idx))
                    } else {
                        buildQuiz(item, pool, isRussianFirst(direction, idx), random)
                    }
                }

                mastery == 1 -> {
                    if (idx % 2 == 0) {
                        buildQuiz(item, pool, isRussianFirst(direction, idx), random)
                    } else {
                        buildListening(item, pool, isTyping = false, direction = direction, random = random)
                    }
                }

                mastery == 2 -> {
                    when {
                        isSuitableForWordBuilder(item) -> buildWordBuilder(item, random)
                        idx % 2 == 0 -> buildListening(item, pool, isTyping = false, direction = direction, random = random)
                        else -> buildQuiz(item, pool, isRuToEn = true, random = random)
                    }
                }

                else -> {
                    when {
                        originalLen <= 40 -> buildTyping(item)
                        originalLen <= 24 -> buildListening(item, pool, isTyping = true, direction = direction, random = random)
                        else -> buildQuiz(item, pool, isRuToEn = true, random = random)
                    }
                }
            }
            questions.add(q)
        }

        val matchingEligible = selected.filter { isSuitableForMatching(it) }
        if (matchingEligible.size >= 3) {
            val matchSlice = matchingEligible.take(4).map {
                MatchPair(it.entry.id, it.entry.originalText, it.entry.translation)
            }
            questions.add(
                TrainingQuestion.MatchingRound(
                    pairs = matchSlice,
                    rightColumnShuffled = matchSlice.shuffled(random)
                )
            )
        }
        return questions
    }

    fun filterEntries(
        allEntries: List<VocabWithCategory>,
        filter: StudyFilter,
        categoryId: Long?,
        nowMillis: Long = System.currentTimeMillis()
    ): List<VocabWithCategory> {
        val byCategory = if (categoryId == null) {
            allEntries
        } else {
            allEntries.filter { it.category.id == categoryId }
        }
        return when (filter) {
            StudyFilter.ALL -> byCategory
            StudyFilter.NEW_ONLY -> byCategory.filter { it.entry.reviewCount == 0 }
            StudyFilter.HARD -> byCategory
                .filter { SrsScheduler.isHardWord(it.entry) }
                .sortedWith(
                    compareByDescending<VocabWithCategory> { it.entry.lapseCount }
                        .thenBy { it.entry.masteryLevel }
                        .thenBy { it.entry.nextReviewAt }
                )

            StudyFilter.DUE_REVIEW -> byCategory
                .filter { SrsScheduler.isDueForReview(it.entry, nowMillis) }
                .sortedWith(
                    compareBy<VocabWithCategory> { it.entry.nextReviewAt }
                        .thenByDescending { it.entry.lapseCount }
                )
        }
    }

    fun evaluateTypingAnswer(userInput: String, expected: String): AnswerMatchResult {
        val cleanUser = normalizeForCompare(userInput)
        val cleanExpected = normalizeForCompare(expected)
        if (cleanUser.isEmpty() || cleanExpected.isEmpty()) return AnswerMatchResult.WRONG
        if (cleanUser == cleanExpected) return AnswerMatchResult.EXACT

        val dist = levenshteinDistance(cleanUser, cleanExpected)
        return when {
            cleanExpected.length >= 9 && dist <= 2 -> AnswerMatchResult.TYPO
            cleanExpected.length >= 4 && dist == 1 -> AnswerMatchResult.TYPO
            else -> AnswerMatchResult.WRONG
        }
    }

    fun isTypingAnswerCorrect(userInput: String, expected: String): Boolean {
        return evaluateTypingAnswer(userInput, expected) != AnswerMatchResult.WRONG
    }

    fun parseAiExamples(aiExamplesJson: String?): List<String> {
        if (aiExamplesJson.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(aiExamplesJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i, "").trim()
                    if (value.isNotBlank()) add(value)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun extractContextCloze(item: VocabWithCategory): Pair<String, String>? {
        val word = item.entry.originalText.trim()
        if (word.isBlank()) return null

        val candidates = buildList {
            item.entry.contextSentence?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
            addAll(parseAiExamples(item.entry.aiExamplesJson))
        }

        val pattern = Regex(Regex.escape(word), RegexOption.IGNORE_CASE)
        for (sentence in candidates) {
            if (sentence.equals(word, ignoreCase = true)) continue
            if (pattern.containsMatchIn(sentence)) {
                val blanked = sentence.replace(pattern, "_____")
                if (blanked != sentence) {
                    return blanked to sentence
                }
            }
        }
        return null
    }

    fun isSuitableForWordBuilder(item: VocabWithCategory): Boolean {
        val cleaned = item.entry.originalText.trim().replace(Regex("\\s+"), " ")
        if (cleaned.isBlank()) return false
        val words = cleaned.split(" ").filter { it.isNotBlank() }
        return if (words.size >= 2) {
            words.size in 2..8
        } else {
            cleaned.length in 2..12
        }
    }

    fun isSuitableForMatching(item: VocabWithCategory): Boolean {
        return item.entry.originalText.trim().length <= 36 &&
            item.entry.translation.trim().length <= 42
    }

    fun buildRetryQuestion(
        original: TrainingQuestion,
        pool: List<VocabWithCategory>,
        random: Random = Random.Default
    ): TrainingQuestion {
        return when (original) {
            is TrainingQuestion.Flashcard -> original.copy()
            is TrainingQuestion.Quiz -> original.copy(options = original.options.shuffled(random))
            is TrainingQuestion.Listening -> original.copy(options = original.options.shuffled(random))
            is TrainingQuestion.WordBuilder -> original.copy(
                shuffledTiles = shuffleDifferent(original.shuffledTiles, original.targetTokens, random)
            )

            is TrainingQuestion.MatchingRound -> original.copy(
                rightColumnShuffled = original.pairs.shuffled(random)
            )

            is TrainingQuestion.Typing -> buildTyping(original.item)
        }
    }

    fun refreshQuestionWithEntry(
        question: TrainingQuestion,
        updated: VocabWithCategory,
        pool: List<VocabWithCategory>,
        random: Random = Random.Default
    ): TrainingQuestion {
        val updatedPool = pool.map { if (it.entry.id == updated.entry.id) updated else it }
        return when (question) {
            is TrainingQuestion.Flashcard -> {
                if (question.item.entry.id == updated.entry.id) {
                    buildFlashcard(updated, question.showRussianFirst)
                } else question
            }

            is TrainingQuestion.Quiz -> {
                if (question.item.entry.id == updated.entry.id) {
                    buildQuiz(updated, updatedPool, isRuToEn = !question.isEnPrompt, random = random)
                } else question
            }

            is TrainingQuestion.Listening -> {
                if (question.item.entry.id == updated.entry.id) {
                    val dir = if (question.isEnOptions) TranslationDirection.RU_TO_EN else TranslationDirection.EN_TO_RU
                    buildListening(updated, updatedPool, question.isTypingVariant, dir, random)
                } else question
            }

            is TrainingQuestion.WordBuilder -> {
                if (question.item.entry.id == updated.entry.id) {
                    buildWordBuilder(updated, random)
                } else question
            }

            is TrainingQuestion.MatchingRound -> {
                val newPairs = question.pairs.map { p ->
                    if (p.entryId == updated.entry.id) {
                        MatchPair(updated.entry.id, updated.entry.originalText, updated.entry.translation)
                    } else p
                }
                question.copy(
                    pairs = newPairs,
                    rightColumnShuffled = newPairs.shuffled(random)
                )
            }

            is TrainingQuestion.Typing -> {
                if (question.item.entry.id == updated.entry.id) {
                    buildTyping(updated)
                } else question
            }
        }
    }

    private fun buildFlashcard(
        item: VocabWithCategory,
        showRussianFirst: Boolean
    ): TrainingQuestion.Flashcard {
        return TrainingQuestion.Flashcard(
            item = item,
            showRussianFirst = showRussianFirst,
            examples = parseAiExamples(item.entry.aiExamplesJson).take(2)
        )
    }

    private fun buildQuiz(
        item: VocabWithCategory,
        pool: List<VocabWithCategory>,
        isRuToEn: Boolean,
        random: Random
    ): TrainingQuestion.Quiz {
        val promptText = if (isRuToEn) item.entry.translation else item.entry.originalText
        val correctAnswer = if (isRuToEn) item.entry.originalText else item.entry.translation
        val distractors = pickSmartDistractors(
            item = item,
            pool = pool,
            pickEnglish = isRuToEn,
            correctAnswer = correctAnswer,
            random = random
        )
        val cloze = extractContextCloze(item)

        return TrainingQuestion.Quiz(
            item = item,
            promptText = promptText,
            correctAnswer = correctAnswer,
            options = (distractors + correctAnswer).shuffled(random),
            isEnPrompt = !isRuToEn,
            contextWithBlank = if (isRuToEn) cloze?.first else null,
            fullContext = cloze?.second
        )
    }

    private fun buildListening(
        item: VocabWithCategory,
        pool: List<VocabWithCategory>,
        isTyping: Boolean,
        direction: TranslationDirection,
        random: Random
    ): TrainingQuestion.Listening {
        val isEnOptions = direction == TranslationDirection.RU_TO_EN && !isTyping
        val correctAnswer = if (isEnOptions) item.entry.originalText else item.entry.translation
        val options = if (isTyping) {
            emptyList()
        } else {
            val distractors = pickSmartDistractors(
                item = item,
                pool = pool,
                pickEnglish = isEnOptions,
                correctAnswer = correctAnswer,
                random = random
            )
            (distractors + correctAnswer).shuffled(random)
        }
        return TrainingQuestion.Listening(
            item = item,
            audioText = item.entry.originalText.trim(),
            options = options,
            correctAnswer = if (isTyping) item.entry.originalText.trim() else correctAnswer,
            isTypingVariant = isTyping,
            isEnOptions = isEnOptions
        )
    }

    private fun pickSmartDistractors(
        item: VocabWithCategory,
        pool: List<VocabWithCategory>,
        pickEnglish: Boolean,
        correctAnswer: String,
        random: Random
    ): List<String> {
        val targetWordCount = item.entry.originalText.trim().split(Regex("\\s+")).size
        val targetIsSingle = targetWordCount <= 1

        fun valueOf(v: VocabWithCategory): String =
            if (pickEnglish) v.entry.originalText.trim() else v.entry.translation.trim()

        val otherItems = pool.filter { it.entry.id != item.entry.id }
        val sameCategory = otherItems.filter { it.category.id == item.category.id }.shuffled(random)
        val sameLengthBucket = otherItems.filter { other ->
            other.category.id != item.category.id &&
                (other.entry.originalText.trim().split(Regex("\\s+")).size <= 1) == targetIsSingle
        }.shuffled(random)
        val rest = otherItems.filter { other ->
            other.category.id != item.category.id &&
                (other.entry.originalText.trim().split(Regex("\\s+")).size <= 1) != targetIsSingle
        }.shuffled(random)
        val fallbacks = (if (pickEnglish) fallbackEnDistractors else fallbackRuDistractors).shuffled(random)

        val orderedCandidates = buildList {
            sameCategory.forEach { add(valueOf(it)) }
            sameLengthBucket.forEach { add(valueOf(it)) }
            rest.forEach { add(valueOf(it)) }
            addAll(fallbacks)
        }

        val normCorrect = normalizeForCompare(correctAnswer)
        val seen = mutableSetOf(normCorrect)
        val result = mutableListOf<String>()
        for (candidate in orderedCandidates) {
            if (candidate.isBlank()) continue
            val norm = normalizeForCompare(candidate)
            if (norm.isNotEmpty() && seen.add(norm)) {
                result.add(candidate)
                if (result.size == 3) break
            }
        }
        return result
    }

    private fun buildWordBuilder(
        item: VocabWithCategory,
        random: Random
    ): TrainingQuestion.WordBuilder {
        val cleaned = item.entry.originalText.trim().replace(Regex("\\s+"), " ")
        val words = cleaned.split(" ").filter { it.isNotBlank() }

        return if (words.size >= 2) {
            val tokens = if (words.size > 8) {
                // Pair adjacent words into <= 8 tiles so long phrases stay usable
                words.chunked(2).map { it.joinToString(" ") }
            } else {
                words
            }
            TrainingQuestion.WordBuilder(
                item = item,
                promptText = item.entry.translation,
                targetTokens = tokens,
                shuffledTiles = shuffleDifferent(tokens, tokens, random),
                isLetterMode = false
            )
        } else {
            val tokens = if (cleaned.length > 12) {
                cleaned.chunked(2)
            } else {
                cleaned.map { it.toString() }
            }
            TrainingQuestion.WordBuilder(
                item = item,
                promptText = item.entry.translation,
                targetTokens = tokens,
                shuffledTiles = shuffleDifferent(tokens, tokens, random),
                isLetterMode = true
            )
        }
    }

    private fun buildTyping(item: VocabWithCategory): TrainingQuestion.Typing {
        val word = item.entry.originalText.trim()
        val cloze = extractContextCloze(item)
        return TrainingQuestion.Typing(
            item = item,
            promptText = item.entry.translation,
            contextWithBlank = cloze?.first,
            fullContext = cloze?.second,
            expectedAnswer = word
        )
    }

    private fun shuffleDifferent(
        tiles: List<String>,
        target: List<String>,
        random: Random
    ): List<String> {
        if (tiles.size <= 1) return tiles
        val shuffled = tiles.shuffled(random)
        return if (shuffled == target) tiles.reversed() else shuffled
    }

    private fun normalizeForCompare(raw: String): String {
        return raw.trim()
            .lowercase()
            .replace('’', '\'')
            .replace('‘', '\'')
            .replace('`', '\'')
            .replace(Regex("\\s+"), " ")
            .trimStart('.', '!', '?', ',', ';', ':', '"', '«', '»')
            .trimEnd('.', '!', '?', ',', ';', ':', '"', '«', '»')
            .trim()
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length

        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }

    private fun isRussianFirst(direction: TranslationDirection, index: Int): Boolean {
        return when (direction) {
            TranslationDirection.EN_TO_RU -> false
            TranslationDirection.RU_TO_EN -> true
            TranslationDirection.MIXED -> index % 2 == 1
        }
    }
}
