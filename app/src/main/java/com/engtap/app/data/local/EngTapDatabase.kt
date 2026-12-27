package com.engtap.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.engtap.app.data.local.dao.CategoryDao
import com.engtap.app.data.local.dao.UserStatsDao
import com.engtap.app.data.local.dao.VocabDao
import com.engtap.app.data.local.entity.CategoryEntity
import com.engtap.app.data.local.entity.UserStatsEntity
import com.engtap.app.data.local.entity.VocabEntryEntity

@Database(
    entities = [
        CategoryEntity::class,
        VocabEntryEntity::class,
        UserStatsEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class EngTapDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun vocabDao(): VocabDao
    abstract fun userStatsDao(): UserStatsDao

    companion object {
        @Volatile
        private var instance: EngTapDatabase? = null

        fun getInstance(context: Context): EngTapDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    EngTapDatabase::class.java,
                    "engtap.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
