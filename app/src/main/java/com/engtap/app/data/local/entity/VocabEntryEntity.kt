package com.engtap.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class EntryType(val labelRu: String) {
    WORD("Слово"),
    PHRASE("Фраза"),
    IDIOM("Идиома"),
    SLANG("Сленг"),
    SENTENCE("Предложение")
}

@Entity(
    tableName = "vocab_entries",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["normalizedText"]),
        Index(value = ["categoryId"]),
        Index(value = ["nextReviewAt"])
    ]
)
data class VocabEntryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val originalText: String,
    val normalizedText: String,
    val translation: String,
    val contextSentence: String? = null,
    val entryType: String = EntryType.WORD.name,
    val categoryId: Long,
    val aiExplanation: String? = null,
    val aiExamplesJson: String? = null,
    val aiEnriched: Boolean = false,
    val sourceApp: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    // SRS / FSRS columns ready for Stage 3 trainer
    val masteryLevel: Int = 0,
    val srsStability: Float = 0f,
    val srsDifficulty: Float = 5f,
    val nextReviewAt: Long = System.currentTimeMillis(),
    val reviewCount: Int = 0,
    val lapseCount: Int = 0
)
