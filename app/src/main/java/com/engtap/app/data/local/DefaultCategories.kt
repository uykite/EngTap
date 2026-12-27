package com.engtap.app.data.local

import com.engtap.app.data.local.entity.CategoryEntity

object DefaultCategories {
    const val GENERAL_NAME = "Общее"

    val list: List<CategoryEntity> = listOf(
        CategoryEntity(name = "Политика и общество", iconEmoji = "🏛️", colorHex = "#EF4444", isDefault = true, sortOrder = 1),
        CategoryEntity(name = "IT и технологии", iconEmoji = "💻", colorHex = "#3B82F6", isDefault = true, sortOrder = 2),
        CategoryEntity(name = "ИИ и наука", iconEmoji = "🤖", colorHex = "#8B5CF6", isDefault = true, sortOrder = 3),
        CategoryEntity(name = "Финансы и крипта", iconEmoji = "📈", colorHex = "#10B981", isDefault = true, sortOrder = 4),
        CategoryEntity(name = "Бизнес и карьера", iconEmoji = "💼", colorHex = "#6366F1", isDefault = true, sortOrder = 5),
        CategoryEntity(name = "Сленг и мемы", iconEmoji = "🔥", colorHex = "#F97316", isDefault = true, sortOrder = 6),
        CategoryEntity(name = "Игры", iconEmoji = "🎮", colorHex = "#EC4899", isDefault = true, sortOrder = 7),
        CategoryEntity(name = "Кино и сериалы", iconEmoji = "🎬", colorHex = "#EAB308", isDefault = true, sortOrder = 8),
        CategoryEntity(name = "Музыка и культура", iconEmoji = "🎵", colorHex = "#D946EF", isDefault = true, sortOrder = 9),
        CategoryEntity(name = "Спорт и здоровье", iconEmoji = "⚡", colorHex = "#22C55E", isDefault = true, sortOrder = 10),
        CategoryEntity(name = "Хобби и творчество", iconEmoji = "🎨", colorHex = "#F43F5E", isDefault = true, sortOrder = 11),
        CategoryEntity(name = "Повседневное общение", iconEmoji = "💬", colorHex = "#06B6D4", isDefault = true, sortOrder = 12),
        CategoryEntity(name = "Новости и медиа", iconEmoji = "📰", colorHex = "#64748B", isDefault = true, sortOrder = 13),
        CategoryEntity(name = "Путешествия и еда", iconEmoji = "✈️", colorHex = "#14B8A6", isDefault = true, sortOrder = 14),
        CategoryEntity(name = "Психология и отношения", iconEmoji = "🧠", colorHex = "#A78BFA", isDefault = true, sortOrder = 15),
        CategoryEntity(name = GENERAL_NAME, iconEmoji = "📌", colorHex = "#94A3B8", isDefault = true, sortOrder = 16)
    )
}
