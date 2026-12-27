package com.engtap.app

import com.engtap.app.core.training.ReviewGrade
import com.engtap.app.core.training.SrsScheduler
import com.engtap.app.data.local.entity.VocabEntryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SrsSchedulerTest {

    private fun entry(
        mastery: Int = 0,
        stability: Float = 0f,
        difficulty: Float = 5f,
        reviewCount: Int = 0,
        lapseCount: Int = 0,
        nextReviewAt: Long = 0L
    ) = VocabEntryEntity(
        id = 1L,
        originalText = "spot on",
        normalizedText = "spot on",
        translation = "в точку",
        categoryId = 1L,
        masteryLevel = mastery,
        srsStability = stability,
        srsDifficulty = difficulty,
        reviewCount = reviewCount,
        lapseCount = lapseCount,
        nextReviewAt = nextReviewAt
    )

    @Test
    fun initialReview_assignsExpectedIntervalsAndMastery() {
        val now = 1_000_000L
        val e = entry()

        val again = SrsScheduler.calculateNext(e, ReviewGrade.AGAIN, now)
        assertEquals(0, again.masteryLevel)
        assertEquals(10L * SrsScheduler.MINUTE_MS, again.intervalMillis)
        assertEquals(1, again.lapseCount)

        val hard = SrsScheduler.calculateNext(e, ReviewGrade.HARD, now)
        assertEquals(1, hard.masteryLevel)
        assertEquals(12L * SrsScheduler.HOUR_MS, hard.intervalMillis)
        assertEquals(0, hard.lapseCount)

        val good = SrsScheduler.calculateNext(e, ReviewGrade.GOOD, now)
        assertEquals(1, good.masteryLevel)
        assertEquals(SrsScheduler.DAY_MS, good.intervalMillis)

        val easy = SrsScheduler.calculateNext(e, ReviewGrade.EASY, now)
        assertEquals(2, easy.masteryLevel)
        assertEquals(4L * SrsScheduler.DAY_MS, easy.intervalMillis)
    }

    @Test
    fun subsequentReviews_growOnGoodAndEasyAndDecayOnAgain() {
        val now = 5_000_000L
        val learned = entry(mastery = 2, stability = 4f, difficulty = 5f, reviewCount = 3, lapseCount = 0)

        val good = SrsScheduler.calculateNext(learned, ReviewGrade.GOOD, now)
        assertTrue(good.srsStability > learned.srsStability)
        assertEquals(3, good.masteryLevel)
        assertTrue(good.intervalMillis > 4L * SrsScheduler.DAY_MS)

        val easy = SrsScheduler.calculateNext(learned, ReviewGrade.EASY, now)
        assertTrue(easy.srsStability > good.srsStability)
        assertEquals(4, easy.masteryLevel)

        val again = SrsScheduler.calculateNext(learned, ReviewGrade.AGAIN, now)
        assertTrue(again.srsStability < learned.srsStability)
        assertEquals(1, again.masteryLevel)
        assertEquals(1, again.lapseCount)
        assertEquals(10L * SrsScheduler.MINUTE_MS, again.intervalMillis)
    }

    @Test
    fun markAsMastered_setsMaxMasteryAndThirtyDayInterval() {
        val now = 10_000L
        val update = SrsScheduler.markAsMastered(entry(), now)
        assertEquals(4, update.masteryLevel)
        assertEquals(30L * SrsScheduler.DAY_MS, update.intervalMillis)
        assertEquals(now + 30L * SrsScheduler.DAY_MS, update.nextReviewAt)
        assertEquals(1, update.reviewCount)
    }

    @Test
    fun formatIntervalRu_formatsMinutesHoursDaysWeeksMonths() {
        assertEquals("10 мин", SrsScheduler.formatIntervalRu(10L * SrsScheduler.MINUTE_MS))
        assertEquals("12 ч", SrsScheduler.formatIntervalRu(12L * SrsScheduler.HOUR_MS))
        assertEquals("1 д", SrsScheduler.formatIntervalRu(1L * SrsScheduler.DAY_MS))
        assertEquals("4 д", SrsScheduler.formatIntervalRu(4L * SrsScheduler.DAY_MS))
        assertEquals("2 нед", SrsScheduler.formatIntervalRu(15L * SrsScheduler.DAY_MS))
        assertEquals("2 мес", SrsScheduler.formatIntervalRu(65L * SrsScheduler.DAY_MS))
    }

    @Test
    fun isHardWord_andIsDueForReview_behaveAccurately() {
        val now = 100_000L
        val brandNew = entry(reviewCount = 0, nextReviewAt = now + 999_999L)
        assertFalse(SrsScheduler.isHardWord(brandNew))
        assertTrue(SrsScheduler.isDueForReview(brandNew, now))

        val lapsed = entry(mastery = 3, reviewCount = 4, lapseCount = 1, nextReviewAt = now + 999_999L)
        assertTrue(SrsScheduler.isHardWord(lapsed))
        assertFalse(SrsScheduler.isDueForReview(lapsed, now))

        val overdue = entry(mastery = 2, reviewCount = 3, lapseCount = 0, nextReviewAt = now - 10L)
        assertFalse(SrsScheduler.isHardWord(overdue))
        assertTrue(SrsScheduler.isDueForReview(overdue, now))
    }
}
