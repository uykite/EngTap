package com.engtap.app.core.text

import com.engtap.app.data.local.entity.EntryType

object TextUtils {

    private val whitespaceRegex = Regex("\\s+")
    private val leadingEdgePunctuation = Regex("^[^\\p{L}\\p{N}]+")
    private val trailingEdgePunctuation = Regex("[^\\p{L}\\p{N}]+$")

    /**
     * Normalizes text for duplicate detection and lookup:
     * - lowercases
     * - collapses whitespace
     * - strips surrounding punctuation while keeping internal apostrophes/hyphens (e.g. "don't", "well-known")
     */
    fun normalizeText(raw: String): String {
        val collapsed = raw.trim().replace(whitespaceRegex, " ")
        if (collapsed.isBlank()) return ""
        val stripped = collapsed
            .replace(leadingEdgePunctuation, "")
            .replace(trailingEdgePunctuation, "")
        return stripped.lowercase()
    }

    /**
     * Cleans a single OCR word token for display/translation while keeping contractions and hyphenated terms.
     */
    fun cleanSelectedWord(raw: String): String {
        val collapsed = raw.trim().replace(whitespaceRegex, " ")
        if (collapsed.isBlank()) return ""
        return collapsed
            .replace(leadingEdgePunctuation, "")
            .replace(trailingEdgePunctuation, "")
            .ifBlank { collapsed }
    }

    /**
     * Classifies an English snippet as WORD, PHRASE, or SENTENCE based on token count and terminal punctuation.
     */
    fun detectEntryType(raw: String): EntryType {
        val trimmed = raw.trim().replace(whitespaceRegex, " ")
        if (trimmed.isBlank()) return EntryType.WORD
        val tokens = trimmed.split(" ").filter { it.isNotBlank() }
        val endsLikeSentence = trimmed.endsWith(".") || trimmed.endsWith("!") || trimmed.endsWith("?")
        return when {
            tokens.size <= 1 -> EntryType.WORD
            tokens.size >= 5 || (endsLikeSentence && tokens.size >= 3) -> EntryType.SENTENCE
            else -> EntryType.PHRASE
        }
    }

    fun pluralRu(count: Int, one: String, few: String, many: String): String {
        val abs = kotlin.math.abs(count) % 100
        val mod10 = abs % 10
        val word = when {
            abs in 11..19 -> many
            mod10 == 1 -> one
            mod10 in 2..4 -> few
            else -> many
        }
        return "$count $word"
    }

    fun pluralWords(count: Int): String = pluralRu(count, "слово", "слова", "слов")
    fun pluralEntries(count: Int): String = pluralRu(count, "запись", "записи", "записей")
    fun pluralThemes(count: Int): String = pluralRu(count, "тема", "темы", "тем")
}
