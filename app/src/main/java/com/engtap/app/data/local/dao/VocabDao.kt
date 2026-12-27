package com.engtap.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import com.engtap.app.data.local.entity.CategoryEntity
import com.engtap.app.data.local.entity.VocabEntryEntity
import kotlinx.coroutines.flow.Flow

data class VocabWithCategory(
    @Embedded val entry: VocabEntryEntity,
    @Relation(
        parentColumn = "categoryId",
        entityColumn = "id"
    )
    val category: CategoryEntity
)

@Dao
interface VocabDao {

    @Transaction
    @Query("SELECT * FROM vocab_entries ORDER BY createdAt DESC")
    fun observeAllWithCategory(): Flow<List<VocabWithCategory>>

    @Transaction
    @Query(
        """
        SELECT * FROM vocab_entries
        WHERE (:categoryId IS NULL OR categoryId = :categoryId)
          AND (:entryType IS NULL OR entryType = :entryType)
          AND (
              :query = '' OR
              originalText LIKE '%' || :query || '%' OR
              translation LIKE '%' || :query || '%' OR
              COALESCE(contextSentence, '') LIKE '%' || :query || '%'
          )
        ORDER BY createdAt DESC
        """
    )
    fun observeFiltered(
        query: String,
        categoryId: Long?,
        entryType: String?
    ): Flow<List<VocabWithCategory>>

    @Query("SELECT * FROM vocab_entries WHERE normalizedText = :normalized LIMIT 1")
    suspend fun findByNormalized(normalized: String): VocabEntryEntity?

    @Query("SELECT * FROM vocab_entries WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): VocabEntryEntity?

    @Query("SELECT COUNT(*) FROM vocab_entries")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM vocab_entries WHERE createdAt >= :sinceMillis")
    fun observeCountSince(sinceMillis: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM vocab_entries WHERE aiEnriched = 0")
    fun observePendingAiCount(): Flow<Int>

    @Query("SELECT * FROM vocab_entries WHERE aiEnriched = 0 ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getPendingAiEntries(limit: Int = 20): List<VocabEntryEntity>

    @Query("SELECT COUNT(*) FROM vocab_entries WHERE categoryId = :categoryId")
    suspend fun countByCategory(categoryId: Long): Int

    @Query("UPDATE vocab_entries SET categoryId = :newCategoryId, updatedAt = :now WHERE categoryId = :oldCategoryId")
    suspend fun reassignCategory(oldCategoryId: Long, newCategoryId: Long, now: Long = System.currentTimeMillis())

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: VocabEntryEntity): Long

    @Update
    suspend fun update(entry: VocabEntryEntity)

    @Delete
    suspend fun delete(entry: VocabEntryEntity)

    @Query("DELETE FROM vocab_entries WHERE id = :id")
    suspend fun deleteById(id: Long)
}
