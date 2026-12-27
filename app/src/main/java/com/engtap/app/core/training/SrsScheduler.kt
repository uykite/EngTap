package com.engtap.app.core.training

import com.engtap.app.data.local.entity.VocabEntryEntity

enum class ReviewGrade(val labelRu: String) {
    AGAIN("Снова"),
    HARD("Трудно"),
    GOOD("Хорошо"),
    EASY("Легко")
}

data class SrsUpdate(
    val masteryLevel: Int,
    val srsStability: Float,
    val srsDifficulty: Float,
    val nextReviewAt: Long,
    val reviewCount: Int,
    val lapseCount: Int,
    val intervalMillis: Long
)

/**
 * Pure Kotlin FSRS-inspired spaced repetition scheduler reusing existing VocabEntryEntity fields.
 */
object SrsScheduler {
    const val MINUTE_MS = 60_000L
    const val HOUR_MS = 3_600_000L
    const val DAY_MS = 86_400_000L

    fun calculateNext(
        entry: VocabEntryEntity,
        grade: ReviewGrade,
        nowMillis: Long = System.currentTimeMillis()
    ): SrsUpdate {
        val currentDifficulty = entry.srsDifficulty.coerceIn(1f, 10f)
        val currentStability = entry.srsStability
        val isInitial = entry.reviewCount == 0 || currentStability <= 0f

        if (isInitial) {
            return when (grade) {
                ReviewGrade.AGAIN -> SrsUpdate(
                    masteryLevel = 0,
                    srsStability = 0.007f,
                    srsDifficulty = (currentDifficulty + 0.8f).coerceIn(1f, 10f),
                    nextReviewAt = nowMillis + 10L * MINUTE_MS,
                    reviewCount = entry.reviewCount + 1,
                    lapseCount = entry.lapseCount + 1,
                    intervalMillis = 10L * MINUTE_MS
                )

                ReviewGrade.HARD -> SrsUpdate(
                    masteryLevel = 1,
                    srsStability = 0.5f,
                    srsDifficulty = (currentDifficulty + 0.3f).coerceIn(1f, 10f),
                    nextReviewAt = nowMillis + 12L * HOUR_MS,
                    reviewCount = entry.reviewCount + 1,
                    lapseCount = entry.lapseCount,
                    intervalMillis = 12L * HOUR_MS
                )

                ReviewGrade.GOOD -> SrsUpdate(
                    masteryLevel = 1,
                    srsStability = 1.0f,
                    srsDifficulty = currentDifficulty,
                    nextReviewAt = nowMillis + DAY_MS,
                    reviewCount = entry.reviewCount + 1,
                    lapseCount = entry.lapseCount,
                    intervalMillis = DAY_MS
                )

                ReviewGrade.EASY -> SrsUpdate(
                    masteryLevel = 2,
                    srsStability = 4.0f,
                    srsDifficulty = (currentDifficulty - 0.5f).coerceIn(1f, 10f),
                    nextReviewAt = nowMillis + 4L * DAY_MS,
                    reviewCount = entry.reviewCount + 1,
                    lapseCount = entry.lapseCount,
                    intervalMillis = 4L * DAY_MS
                )
            }
        }

        return when (grade) {
            ReviewGrade.AGAIN -> {
                val newS = (currentStability * 0.25f).coerceIn(0.007f, 0.5f)
                val interval = 10L * MINUTE_MS
                SrsUpdate(
                    masteryLevel = (entry.masteryLevel - 1).coerceAtLeast(0),
                    srsStability = newS,
                    srsDifficulty = (currentDifficulty + 1.0f).coerceIn(1f, 10f),
                    nextReviewAt = nowMillis + interval,
                    reviewCount = entry.reviewCount + 1,
                    lapseCount = entry.lapseCount + 1,
                    intervalMillis = interval
                )
            }

            ReviewGrade.HARD -> {
                val newS = maxOf(0.5f, currentStability * 1.2f).coerceAtMost(120f)
                val interval = (newS * DAY_MS).toLong()
                SrsUpdate(
                    masteryLevel = if (entry.masteryLevel == 0) 1 else entry.masteryLevel,
                    srsStability = newS,
                    srsDifficulty = (currentDifficulty + 0.35f).coerceIn(1f, 10f),
                    nextReviewAt = nowMillis + interval,
                    reviewCount = entry.reviewCount + 1,
                    lapseCount = entry.lapseCount,
                    intervalMillis = interval
                )
            }

            ReviewGrade.GOOD -> {
                val mult = (1.6f + (10f - currentDifficulty) * 0.14f).coerceIn(1.5f, 2.8f)
                val newS = (maxOf(1f, currentStability) * mult).coerceAtMost(180f)
                val interval = (newS * DAY_MS).toLong()
                SrsUpdate(
                    masteryLevel = (entry.masteryLevel + 1).coerceAtMost(4),
                    srsStability = newS,
                    srsDifficulty = (currentDifficulty - 0.1f).coerceIn(1f, 10f),
                    nextReviewAt = nowMillis + interval,
                    reviewCount = entry.reviewCount + 1,
                    lapseCount = entry.lapseCount,
                    intervalMillis = interval
                )
            }

            ReviewGrade.EASY -> {
                val mult = (2.3f + (10f - currentDifficulty) * 0.18f).coerceIn(2.2f, 3.6f)
                val newS = (maxOf(2f, currentStability) * mult).coerceAtMost(365f)
                val interval = (newS * DAY_MS).toLong()
                SrsUpdate(
                    masteryLevel = (entry.masteryLevel + 2).coerceAtMost(4),
                    srsStability = newS,
                    srsDifficulty = (currentDifficulty - 0.5f).coerceIn(1f, 10f),
                    nextReviewAt = nowMillis + interval,
                    reviewCount = entry.reviewCount + 1,
                    lapseCount = entry.lapseCount,
                    intervalMillis = interval
                )
            }
        }
    }

    fun markAsMastered(
        entry: VocabEntryEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): SrsUpdate {
        val interval = 30L * DAY_MS
        return SrsUpdate(
            masteryLevel = 4,
            srsStability = maxOf(entry.srsStability, 30f),
            srsDifficulty = (entry.srsDifficulty - 1f).coerceAtLeast(1f),
            nextReviewAt = nowMillis + interval,
            reviewCount = entry.reviewCount + 1,
            lapseCount = entry.lapseCount,
            intervalMillis = interval
        )
    }

    fun previewIntervals(
        entry: VocabEntryEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Map<ReviewGrade, String> {
        return ReviewGrade.entries.associateWith { grade ->
            formatIntervalRu(calculateNext(entry, grade, nowMillis).intervalMillis)
        }
    }

    fun formatIntervalRu(intervalMillis: Long): String {
        if (intervalMillis <= 0L) return "сейчас"
        val minutes = intervalMillis / MINUTE_MS
        if (minutes < 60L) {
            return "${minutes.coerceAtLeast(1L)} мин"
        }
        val hours = intervalMillis / HOUR_MS
        if (hours < 24L) {
            return "$hours ч"
        }
        val days = (intervalMillis.toDouble() / DAY_MS.toDouble()).let {
            kotlin.math.round(it).toLong().coerceAtLeast(1L)
        }
        return when {
            days < 14L -> "$days д"
            days < 60L -> "${kotlin.math.round(days / 7.0).toLong().coerceAtLeast(2L)} нед"
            days < 365L -> "${kotlin.math.round(days / 30.0).toLong().coerceAtLeast(2L)} мес"
            else -> "1 год"
        }
    }

    fun isHardWord(entry: VocabEntryEntity): Boolean {
        return entry.lapseCount > 0 || (entry.reviewCount > 0 && entry.masteryLevel <= 1)
    }

    fun isDueForReview(
        entry: VocabEntryEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        return entry.reviewCount == 0 || entry.nextReviewAt <= nowMillis
    }
}
