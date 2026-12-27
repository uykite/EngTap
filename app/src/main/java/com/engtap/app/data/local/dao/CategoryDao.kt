package com.engtap.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.engtap.app.data.local.entity.CategoryEntity
import kotlinx.coroutines.flow.Flow

data class CategoryWithCount(
    val id: Long,
    val name: String,
    val iconEmoji: String,
    val colorHex: String,
    val isDefault: Boolean,
    val sortOrder: Int,
    val wordCount: Int
)

@Dao
interface CategoryDao {

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, name ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, name ASC")
    suspend fun getAll(): List<CategoryEntity>

    @Query(
        """
        SELECT c.id, c.name, c.iconEmoji, c.colorHex, c.isDefault, c.sortOrder,
               COUNT(v.id) AS wordCount
        FROM categories c
        LEFT JOIN vocab_entries v ON v.categoryId = c.id
        GROUP BY c.id
        ORDER BY c.sortOrder ASC, c.name ASC
        """
    )
    fun observeWithCounts(): Flow<List<CategoryWithCount>>

    @Query("SELECT * FROM categories WHERE name = :name LIMIT 1")
    suspend fun findByName(name: String): CategoryEntity?

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): CategoryEntity?

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(categories: List<CategoryEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(category: CategoryEntity): Long

    @Update
    suspend fun update(category: CategoryEntity)

    @Delete
    suspend fun delete(category: CategoryEntity)

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM categories")
    suspend fun maxSortOrder(): Int
}
