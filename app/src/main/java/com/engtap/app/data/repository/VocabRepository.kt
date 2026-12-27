package com.engtap.app.data.repository

import com.engtap.app.core.text.TextUtils
import com.engtap.app.core.training.ReviewGrade
import com.engtap.app.core.training.SrsScheduler
import com.engtap.app.core.training.SrsUpdate
import com.engtap.app.data.local.DefaultCategories
import com.engtap.app.data.local.EngTapDatabase
import com.engtap.app.data.local.dao.CategoryWithCount
import com.engtap.app.data.local.dao.VocabWithCategory
import com.engtap.app.data.local.entity.CategoryEntity
import com.engtap.app.data.local.entity.EntryType
import com.engtap.app.data.local.entity.UserStatsEntity
import com.engtap.app.data.local.entity.VocabEntryEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class SaveResult(
    val entryId: Long,
    val alreadyExisted: Boolean
)

class VocabRepository(private val db: EngTapDatabase) {

    private val seedMutex = Mutex()
    private val categoryDao = db.categoryDao()
    private val vocabDao = db.vocabDao()
    private val statsDao = db.userStatsDao()

    suspend fun ensureSeeded() = seedMutex.withLock {
        if (categoryDao.count() == 0) {
            categoryDao.insertAll(DefaultCategories.list)
        } else {
            // Ensure General category always exists
            if (categoryDao.findByName(DefaultCategories.GENERAL_NAME) == null) {
                categoryDao.insert(DefaultCategories.list.last())
            }
        }
        if (statsDao.getStats() == null) {
            statsDao.insertDefault(UserStatsEntity())
        }
    }

    fun observeCategories(): Flow<List<CategoryEntity>> = categoryDao.observeAll()

    fun observeCategoriesWithCounts(): Flow<List<CategoryWithCount>> = categoryDao.observeWithCounts()

    fun observeFilteredEntries(
        query: String,
        categoryId: Long?,
        entryType: EntryType?
    ): Flow<List<VocabWithCategory>> = vocabDao.observeFiltered(
        query = query.trim(),
        categoryId = categoryId,
        entryType = entryType?.name
    )

    fun observeAllEntries(): Flow<List<VocabWithCategory>> = vocabDao.observeAllWithCategory()

    fun observeTotalCount(): Flow<Int> = vocabDao.observeTotalCount()

    fun observeTodayCount(): Flow<Int> = vocabDao.observeCountSince(startOfTodayMillis())

    fun observePendingAiCount(): Flow<Int> = vocabDao.observePendingAiCount()

    fun observeStats(): Flow<UserStatsEntity?> = statsDao.observeStats()

    suspend fun getAllCategories(): List<CategoryEntity> {
        ensureSeeded()
        return categoryDao.getAll()
    }

    suspend fun getDefaultCategoryId(): Long {
        ensureSeeded()
        return categoryDao.findByName(DefaultCategories.GENERAL_NAME)?.id
            ?: categoryDao.getAll().first().id
    }

    suspend fun findByNormalized(rawText: String): VocabEntryEntity? {
        val norm = TextUtils.normalizeText(rawText)
        if (norm.isBlank()) return null
        return vocabDao.findByNormalized(norm)
    }

    suspend fun saveEntry(
        originalText: String,
        translation: String,
        contextSentence: String?,
        categoryId: Long? = null,
        entryType: EntryType = TextUtils.detectEntryType(originalText),
        sourceApp: String? = null,
        aiExplanation: String? = null,
        aiExamplesJson: String? = null,
        aiEnriched: Boolean = false
    ): SaveResult {
        ensureSeeded()
        val cleaned = originalText.trim().replace(Regex("\\s+"), " ")
        val normalized = TextUtils.normalizeText(cleaned)
        val existing = vocabDao.findByNormalized(normalized)
        if (existing != null) {
            return SaveResult(entryId = existing.id, alreadyExisted = true)
        }
        val targetCategoryId = categoryId ?: getDefaultCategoryId()
        val now = System.currentTimeMillis()
        val cleanContext = contextSentence?.trim()?.takeIf {
            it.isNotBlank() && !it.equals(cleaned, ignoreCase = true)
        }
        val entity = VocabEntryEntity(
            originalText = cleaned,
            normalizedText = normalized,
            translation = translation.trim(),
            contextSentence = cleanContext,
            entryType = entryType.name,
            categoryId = targetCategoryId,
            aiExplanation = aiExplanation?.trim()?.takeIf { it.isNotBlank() },
            aiExamplesJson = aiExamplesJson,
            aiEnriched = aiEnriched,
            sourceApp = sourceApp,
            createdAt = now,
            updatedAt = now,
            nextReviewAt = now
        )
        val id = vocabDao.insert(entity)
        return SaveResult(entryId = id, alreadyExisted = false)
    }

    suspend fun getPendingAiEntries(limit: Int = 20): List<VocabEntryEntity> {
        return vocabDao.getPendingAiEntries(limit)
    }

    suspend fun applyAiEnrichment(
        entryId: Long,
        categoryId: Long?,
        entryType: EntryType?,
        explanation: String,
        examplesJson: String?
    ) {
        val entry = vocabDao.findById(entryId) ?: return
        vocabDao.update(
            entry.copy(
                categoryId = categoryId ?: entry.categoryId,
                entryType = entryType?.name ?: entry.entryType,
                aiExplanation = explanation.trim().takeIf { it.isNotBlank() },
                aiExamplesJson = examplesJson,
                aiEnriched = true,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateEntry(entry: VocabEntryEntity) {
        val normalized = TextUtils.normalizeText(entry.originalText)
        vocabDao.update(
            entry.copy(
                originalText = entry.originalText.trim().replace(Regex("\\s+"), " "),
                normalizedText = normalized,
                translation = entry.translation.trim(),
                contextSentence = entry.contextSentence?.trim()?.takeIf { it.isNotBlank() },
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteEntry(entry: VocabEntryEntity) {
        vocabDao.delete(entry)
    }

    suspend fun restoreEntry(entry: VocabEntryEntity) {
        vocabDao.insert(entry)
    }

    suspend fun deleteEntryById(id: Long) {
        vocabDao.deleteById(id)
    }

    suspend fun addCustomCategory(name: String, emoji: String, colorHex: String = "#38BDF8"): Result<Long> {
        ensureSeeded()
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Название категории не может быть пустым"))
        }
        if (categoryDao.findByName(cleanName) != null) {
            return Result.failure(IllegalArgumentException("Категория «$cleanName» уже существует"))
        }
        val nextSort = categoryDao.maxSortOrder() + 1
        val id = categoryDao.insert(
            CategoryEntity(
                name = cleanName,
                iconEmoji = emoji.trim().ifBlank { "🏷️" },
                colorHex = colorHex,
                isDefault = false,
                sortOrder = nextSort
            )
        )
        return Result.success(id)
    }

    suspend fun deleteCustomCategory(category: CategoryEntity): Result<Unit> {
        if (category.isDefault) {
            return Result.failure(IllegalArgumentException("Стандартную категорию нельзя удалить"))
        }
        val fallbackId = getDefaultCategoryId()
        if (category.id == fallbackId) {
            return Result.failure(IllegalArgumentException("Нельзя удалить категорию «Общее»"))
        }
        vocabDao.reassignCategory(category.id, fallbackId)
        categoryDao.delete(category)
        return Result.success(Unit)
    }

    suspend fun recordWordReviewResult(entryId: Long, remembered: Boolean) {
        recordWordReviewGrade(entryId, if (remembered) ReviewGrade.GOOD else ReviewGrade.AGAIN)
    }

    suspend fun recordWordReviewGrade(entryId: Long, grade: ReviewGrade): SrsUpdate? {
        val entry = vocabDao.findById(entryId) ?: return null
        val now = System.currentTimeMillis()
        val update = SrsScheduler.calculateNext(entry, grade, now)
        vocabDao.update(
            entry.copy(
                masteryLevel = update.masteryLevel,
                srsStability = update.srsStability,
                srsDifficulty = update.srsDifficulty,
                nextReviewAt = update.nextReviewAt,
                reviewCount = update.reviewCount,
                lapseCount = update.lapseCount,
                updatedAt = now
            )
        )
        return update
    }

    suspend fun markEntryAsMastered(entryId: Long): SrsUpdate? {
        val entry = vocabDao.findById(entryId) ?: return null
        val now = System.currentTimeMillis()
        val update = SrsScheduler.markAsMastered(entry, now)
        vocabDao.update(
            entry.copy(
                masteryLevel = update.masteryLevel,
                srsStability = update.srsStability,
                srsDifficulty = update.srsDifficulty,
                nextReviewAt = update.nextReviewAt,
                reviewCount = update.reviewCount,
                lapseCount = update.lapseCount,
                updatedAt = now
            )
        )
        return update
    }

    suspend fun recordLessonCompleted(xpEarned: Int): UserStatsEntity {
        ensureSeeded()
        val current = statsDao.getStats() ?: UserStatsEntity()
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val today = fmt.format(Date())
        val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val yesterday = fmt.format(yesterdayCal.time)

        val newStreak = when (current.lastPracticeDate) {
            today -> current.currentStreak.coerceAtLeast(1)
            yesterday -> current.currentStreak + 1
            else -> 1
        }
        val updated = current.copy(
            currentStreak = newStreak,
            longestStreak = maxOf(current.longestStreak, newStreak),
            totalXp = current.totalXp + xpEarned.coerceAtLeast(0),
            lastPracticeDate = today
        )
        statsDao.update(updated)
        return updated
    }

    private fun startOfTodayMillis(): Long {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}
