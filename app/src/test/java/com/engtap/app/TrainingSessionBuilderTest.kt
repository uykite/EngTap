package com.engtap.app

import com.engtap.app.core.training.AnswerMatchResult
import com.engtap.app.core.training.StudyFilter
import com.engtap.app.core.training.TrainingMode
import com.engtap.app.core.training.TrainingQuestion
import com.engtap.app.core.training.TrainingSessionBuilder
import com.engtap.app.core.training.TranslationDirection
import com.engtap.app.data.local.dao.VocabWithCategory
import com.engtap.app.data.local.entity.CategoryEntity
import com.engtap.app.data.local.entity.VocabEntryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class TrainingSessionBuilderTest {

    private val catSlang = CategoryEntity(id = 1, name = "Сленг и мемы", iconEmoji = "🔥", colorHex = "#F97316")
    private val catTech = CategoryEntity(id = 2, name = "Технологии", iconEmoji = "💻", colorHex = "#38BDF8")

    private fun entry(
        id: Long,
        en: String,
        ru: String,
        category: CategoryEntity = catSlang,
        mastery: Int = 0,
        reviewCount: Int = 0,
        lapseCount: Int = 0,
        nextReviewAt: Long = 0L,
        context: String? = null,
        aiExamplesJson: String? = null
    ): VocabWithCategory = VocabWithCategory(
        entry = VocabEntryEntity(
            id = id,
            originalText = en,
            normalizedText = en.lowercase(),
            translation = ru,
            categoryId = category.id,
            masteryLevel = mastery,
            reviewCount = reviewCount,
            lapseCount = lapseCount,
            nextReviewAt = nextReviewAt,
            contextSentence = context,
            aiExamplesJson = aiExamplesJson
        ),
        category = category
    )

    @Test
    fun buildSession_quizAlwaysHasFourOptionsEvenWithFewWords() {
        val sample = listOf(entry(1, "friendly", "дружелюбный"))
        val questions = TrainingSessionBuilder.buildSession(
            mode = TrainingMode.QUIZ,
            entries = sample,
            allPool = sample,
            direction = TranslationDirection.EN_TO_RU,
            random = Random(42)
        )
        assertEquals(1, questions.size)
        val quiz = questions[0] as TrainingQuestion.Quiz
        assertEquals(4, quiz.options.size)
        assertTrue(quiz.options.contains("дружелюбный"))
    }

    @Test
    fun buildSession_quizPrioritizesSameCategoryDistractors() {
        val target = entry(1, "vibe", "атмосфера", category = catSlang)
        val pool = listOf(
            target,
            entry(2, "flex", "хвастаться", category = catSlang),
            entry(3, "cringe", "неловкость", category = catSlang),
            entry(4, "ghost", "игнорировать", category = catSlang),
            entry(5, "kernel", "ядро", category = catTech),
            entry(6, "latency", "задержка", category = catTech)
        )
        val quiz = TrainingSessionBuilder.buildSession(
            mode = TrainingMode.QUIZ,
            entries = listOf(target),
            allPool = pool,
            direction = TranslationDirection.EN_TO_RU,
            random = Random(5)
        ).first() as TrainingQuestion.Quiz

        assertTrue(quiz.options.contains("атмосфера"))
        assertTrue(quiz.options.contains("хвастаться"))
        assertTrue(quiz.options.contains("неловкость"))
        assertTrue(quiz.options.contains("игнорировать"))
    }

    @Test
    fun buildSession_wordBuilderSwitchesBetweenWordAndLetterMode() {
        val single = listOf(entry(1, "hello", "привет"))
        val phrase = listOf(entry(2, "spot on", "в точку"))

        val singleQ = TrainingSessionBuilder.buildSession(
            TrainingMode.WORD_BUILDER, single, single, random = Random(1)
        ).first() as TrainingQuestion.WordBuilder
        assertTrue(singleQ.isLetterMode)
        assertEquals(5, singleQ.targetTokens.size)

        val phraseQ = TrainingSessionBuilder.buildSession(
            TrainingMode.WORD_BUILDER, phrase, phrase, random = Random(1)
        ).first() as TrainingQuestion.WordBuilder
        assertFalse(phraseQ.isLetterMode)
        assertEquals(listOf("spot", "on"), phraseQ.targetTokens)
    }

    @Test
    fun evaluateTypingAnswer_handlesExactTypoApostrophesAndWrong() {
        assertEquals(AnswerMatchResult.EXACT, TrainingSessionBuilder.evaluateTypingAnswer("  Spot   on! ", "spot on"))
        assertEquals(AnswerMatchResult.EXACT, TrainingSessionBuilder.evaluateTypingAnswer("don’t", "don't"))
        assertEquals(AnswerMatchResult.TYPO, TrainingSessionBuilder.evaluateTypingAnswer("frendly", "friendly"))
        assertEquals(AnswerMatchResult.WRONG, TrainingSessionBuilder.evaluateTypingAnswer("ct", "cat"))
        assertEquals(AnswerMatchResult.WRONG, TrainingSessionBuilder.evaluateTypingAnswer("completely wrong", "spot on"))
    }

    @Test
    fun adaptiveSmartMix_routesByMasteryLevel() {
        val items = listOf(
            entry(1, "spot on", "в точку", mastery = 0),
            entry(2, "friendly", "дружелюбный", mastery = 1),
            entry(3, "call it a day", "закругляться", mastery = 2),
            entry(4, "insight", "понимание", mastery = 3)
        )
        val mix = TrainingSessionBuilder.buildSession(
            mode = TrainingMode.SMART_MIX,
            entries = items,
            allPool = items,
            direction = TranslationDirection.MIXED,
            random = Random(7)
        )
        val byId = mix.filterNot { it is TrainingQuestion.MatchingRound }.associateBy { it.primaryEntryId }
        assertTrue(byId[1L] is TrainingQuestion.Flashcard || byId[1L] is TrainingQuestion.Quiz)
        assertTrue(byId[2L] is TrainingQuestion.Quiz || byId[2L] is TrainingQuestion.Listening)
        assertTrue(byId[3L] is TrainingQuestion.WordBuilder)
        assertTrue(byId[4L] is TrainingQuestion.Typing)
        assertTrue(mix.any { it is TrainingQuestion.MatchingRound })
    }

    @Test
    fun extractContextCloze_usesContextOrAiExamplesJson() {
        val fromContext = entry(
            id = 1,
            en = "spot on",
            ru = "в точку",
            context = "That prediction was spot on today."
        )
        val cloze1 = TrainingSessionBuilder.extractContextCloze(fromContext)
        assertNotNull(cloze1)
        assertEquals("That prediction was _____ today.", cloze1?.first)

        val fromAi = entry(
            id = 2,
            en = "wrap up",
            ru = "завершить",
            aiExamplesJson = """["Let's wrap up the meeting early."]"""
        )
        val cloze2 = TrainingSessionBuilder.extractContextCloze(fromAi)
        assertNotNull(cloze2)
        assertEquals("Let's _____ the meeting early.", cloze2?.first)
    }

    @Test
    fun suitabilityGuards_filterLongEntries() {
        val normal = entry(1, "spot on", "в точку")
        val longSentence = entry(
            2,
            "This is a very long tweet sentence that should not appear in tight letter builder or matching tiles",
            "Это очень длинное предложение из твита которое не должно попадать в плитки"
        )
        assertTrue(TrainingSessionBuilder.isSuitableForWordBuilder(normal))
        assertTrue(TrainingSessionBuilder.isSuitableForMatching(normal))
        assertFalse(TrainingSessionBuilder.isSuitableForWordBuilder(longSentence))
        assertFalse(TrainingSessionBuilder.isSuitableForMatching(longSentence))
    }

    @Test
    fun filterEntries_handlesDueReviewAndHardAccurately() {
        val now = 1_000_000L
        val brandNew = entry(1, "new", "новое", reviewCount = 0, nextReviewAt = now + 500_000L)
        val futureMastered = entry(2, "done", "готово", mastery = 4, reviewCount = 5, nextReviewAt = now + 500_000L)
        val hardLapsed = entry(3, "hard", "трудное", mastery = 1, reviewCount = 3, lapseCount = 2, nextReviewAt = now + 500_000L)
        val overdue = entry(4, "due", "пора", mastery = 2, reviewCount = 2, nextReviewAt = now - 1_000L)
        val all = listOf(brandNew, futureMastered, hardLapsed, overdue)

        val due = TrainingSessionBuilder.filterEntries(all, StudyFilter.DUE_REVIEW, null, now)
        assertEquals(listOf(4L, 1L), due.map { it.entry.id })

        val hard = TrainingSessionBuilder.filterEntries(all, StudyFilter.HARD, null, now)
        assertEquals(listOf(3L), hard.map { it.entry.id })
    }
}
