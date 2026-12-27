package com.engtap.app.overlay

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.engtap.app.data.local.entity.CategoryEntity
import com.engtap.app.data.local.entity.EntryType

/**
 * Tactile Duolingo-Dark translation card for the AccessibilityService overlay.
 * Includes Google Translate dictionary alternatives + on-device Gemini Nano "✨ ИИ-разбор" button.
 */
class OverlayTranslationCardController(
    private val context: Context,
    private val onSpeak: (String) -> Unit,
    private val onSave: (CategoryEntity) -> Unit,
    private val onRequestAiExplain: () -> Unit,
    private val onSelectFullSentence: () -> Unit,
    private val onClearSelection: () -> Unit,
    private val onClose: () -> Unit
) {
    private val density = context.resources.displayMetrics.density
    private fun dp(value: Float): Int = (value * density).toInt()
    private fun dpF(value: Float): Float = value * density

    private val surfaceBg = Color.parseColor("#FF141A22")
    private val surfaceLip = Color.parseColor("#FF0B0F14")
    private val surfaceElevated = Color.parseColor("#FF1E2631")
    private val borderColor = Color.parseColor("#1AFFFFFF")
    private val textPrimary = Color.parseColor("#FFF1F5F9")
    private val textSecondary = Color.parseColor("#FF94A3B8")
    private val emerald = Color.parseColor("#FF22C55E")
    private val emeraldLip = Color.parseColor("#FF15803D")
    private val emeraldDark = Color.parseColor("#FF052E16")
    private val sky = Color.parseColor("#FF38BDF8")
    private val violet = Color.parseColor("#FFA78BFA")

    private var selectedCategory: CategoryEntity? = null
    private var currentCategories: List<CategoryEntity> = emptyList()
    private val chipViews = mutableListOf<Pair<Long, TextView>>()
    private var currentOriginalText: String = ""
    private var wasVisible = false

    private val typeBadgeView: TextView
    private val countBadgeView: TextView
    private val engineBadgeView: TextView
    private val originalTextView: TextView
    private val speakButton: TextView
    private val translationSkeletonView: View
    private var skeletonAnimator: ObjectAnimator? = null
    private val translationTextView: TextView
    private val alternativesTextView: TextView
    private val errorHintView: TextView
    private val aiExplainContainer: LinearLayout
    private val aiExplainTextView: TextView
    private val aiExplainButton: TextView
    private val contextContainer: LinearLayout
    private val contextTextView: TextView
    private val chipsRow: LinearLayout
    private val saveButton: TextView
    private val fullSentenceButton: TextView
    private val clearButton: TextView
    private val closeButton: TextView

    val rootView: LinearLayout

    init {
        rootView = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(14f), dp(16f), dp(16f))
            background = create3DBackground(surfaceBg, surfaceLip, borderColor, 24f, 4f)
            elevation = dpF(16f)
        }

        // Row 1: Badges + speak button
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        typeBadgeView = createPillBadge(
            text = EntryType.WORD.labelRu,
            bgColor = Color.parseColor("#FF143524"),
            txtColor = Color.parseColor("#FF6EE7B7")
        )
        countBadgeView = createPillBadge(
            text = "1 сл.",
            bgColor = Color.parseColor("#FF2A2145"),
            txtColor = Color.parseColor("#FFC4B5FD")
        ).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(6f) }
        }
        engineBadgeView = createPillBadge(
            text = "Google",
            bgColor = Color.parseColor("#FF153244"),
            txtColor = sky
        ).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(6f) }
        }

        val spacer = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }

        speakButton = TextView(context).apply {
            text = "🔊"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
            background = create3DBackground(surfaceElevated, Color.parseColor("#FF121820"), borderColor, 14f, 2f)
            setOnClickListener {
                if (currentOriginalText.isNotBlank()) onSpeak(currentOriginalText)
            }
        }

        headerRow.addView(typeBadgeView)
        headerRow.addView(countBadgeView)
        headerRow.addView(engineBadgeView)
        headerRow.addView(spacer)
        headerRow.addView(speakButton)
        rootView.addView(headerRow)

        // Selected English text
        originalTextView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(textPrimary)
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(9f) }
        }
        rootView.addView(originalTextView)

        // Translation row
        val translationRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(5f) }
        }

        translationSkeletonView = View(context).apply {
            visibility = View.GONE
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF26303D"))
                cornerRadius = dpF(6f)
            }
            layoutParams = LinearLayout.LayoutParams(dp(140f), dp(18f)).apply { marginEnd = dp(8f) }
        }

        translationTextView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.parseColor("#FF86EFAC"))
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        translationRow.addView(translationSkeletonView)
        translationRow.addView(translationTextView)
        rootView.addView(translationRow)

        // Dictionary alternative meanings (from Google Translate)
        alternativesTextView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.parseColor("#FFCBD5E1"))
            visibility = View.GONE
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4f) }
        }
        rootView.addView(alternativesTextView)

        errorHintView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.parseColor("#FFFBBF24"))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4f) }
        }
        rootView.addView(errorHintView)

        // AI Explanation card (shown when user taps "✨ ИИ-разбор")
        aiExplainContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(10f), dp(8f), dp(10f), dp(8f))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF241C3B"))
                cornerRadius = dpF(12f)
                setStroke(dp(1f), Color.parseColor("#FF6D28D9"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8f) }
        }
        aiExplainTextView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(Color.parseColor("#FFEDE9FE"))
            maxLines = 5
            ellipsize = TextUtils.TruncateAt.END
        }
        aiExplainContainer.addView(aiExplainTextView)
        rootView.addView(aiExplainContainer)

        // Context quote box
        contextContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
            background = GradientDrawable().apply {
                setColor(surfaceElevated)
                cornerRadius = dpF(12f)
                setStroke(dp(1f), borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8f) }
        }
        contextTextView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(Typeface.DEFAULT, Typeface.ITALIC)
            setTextColor(Color.parseColor("#FFCBD5E1"))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        contextContainer.addView(contextTextView)
        rootView.addView(contextContainer)

        // Quick helper row: "✨ ИИ-разбор" + "Всё предложение" + "Сброс"
        val helpersRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8f) }
        }
        aiExplainButton = createSmallActionButton("✨ ИИ-разбор", Color.parseColor("#FF2A2145"), violet) {
            onRequestAiExplain()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply {
                marginEnd = dp(5f)
            }
        }
        fullSentenceButton = createSmallActionButton("Всё предл.", Color.parseColor("#FF153244"), sky) {
            onSelectFullSentence()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f).apply {
                marginEnd = dp(5f)
            }
        }
        clearButton = createSmallActionButton("Сброс", surfaceElevated, textSecondary) {
            onClearSelection()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.72f)
        }
        helpersRow.addView(aiExplainButton)
        helpersRow.addView(fullSentenceButton)
        helpersRow.addView(clearButton)
        rootView.addView(helpersRow)

        // Category strip with horizontal edge fade
        val chipScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            isHorizontalFadingEdgeEnabled = true
            setFadingEdgeLength(dp(24f))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8f) }
        }
        chipsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        chipScroll.addView(chipsRow)
        rootView.addView(chipScroll)

        // Primary 3D Save + Close row
        val ctaRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10f) }
        }

        saveButton = TextView(context).apply {
            text = "+ В СЛОВАРЬ"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(emeraldDark)
            setPadding(dp(16f), dp(12f), dp(16f), dp(14f))
            background = create3DBackground(emerald, emeraldLip, null, 16f, 4f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8f)
            }
            setOnClickListener {
                val cat = selectedCategory ?: currentCategories.firstOrNull() ?: return@setOnClickListener
                onSave(cat)
            }
        }

        closeButton = TextView(context).apply {
            text = "Закрыть"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(textPrimary)
            setPadding(dp(14f), dp(12f), dp(14f), dp(14f))
            background = create3DBackground(surfaceElevated, Color.parseColor("#FF10151B"), borderColor, 16f, 4f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener { onClose() }
        }

        ctaRow.addView(saveButton)
        ctaRow.addView(closeButton)
        rootView.addView(ctaRow)
    }

    private fun startSkeletonPulse() {
        translationSkeletonView.visibility = View.VISIBLE
        if (skeletonAnimator == null) {
            skeletonAnimator = ObjectAnimator.ofFloat(translationSkeletonView, View.ALPHA, 0.35f, 0.85f).apply {
                duration = 650L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
            }
        }
        if (skeletonAnimator?.isRunning != true) {
            skeletonAnimator?.start()
        }
    }

    private fun stopSkeletonPulse() {
        skeletonAnimator?.cancel()
        translationSkeletonView.visibility = View.GONE
        translationSkeletonView.alpha = 1f
    }

    fun animateShow() {
        if (!wasVisible) {
            wasVisible = true
            rootView.visibility = View.VISIBLE
            rootView.alpha = 0f
            rootView.translationY = dpF(16f)
            rootView.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(200L)
                .setInterpolator(DecelerateInterpolator(1.8f))
                .start()
        } else {
            rootView.visibility = View.VISIBLE
        }
    }

    fun hide() {
        wasVisible = false
        stopSkeletonPulse()
        rootView.visibility = View.GONE
    }

    fun showLoading(
        originalText: String,
        selectedWordCount: Int,
        entryType: EntryType,
        contextSentence: String?,
        categories: List<CategoryEntity>,
        defaultCategoryId: Long?
    ) {
        animateShow()
        currentOriginalText = originalText
        originalTextView.text = originalText
        typeBadgeView.text = entryType.labelRu
        countBadgeView.text = "$selectedWordCount сл."
        engineBadgeView.text = "Перевод…"
        startSkeletonPulse()
        translationTextView.visibility = View.GONE
        translationTextView.text = "Перевожу…"
        translationTextView.setTextColor(textSecondary)
        alternativesTextView.visibility = View.GONE
        errorHintView.visibility = View.GONE
        aiExplainContainer.visibility = View.GONE
        aiExplainButton.isEnabled = false
        aiExplainButton.alpha = 0.55f
        aiExplainButton.text = "✨ ИИ-разбор"

        if (!contextSentence.isNullOrBlank()) {
            contextContainer.visibility = View.VISIBLE
            contextTextView.text = "«$contextSentence»"
        } else {
            contextContainer.visibility = View.GONE
        }

        if (currentCategories.isEmpty() || selectedCategory == null) {
            populateCategories(categories, defaultCategoryId)
        }
        setSaveState(enabled = false, text = "Подождите…", isSaved = false)
    }

    fun showTranslated(
        translatedText: String,
        engineLabel: String,
        alternatives: List<String>,
        fallbackNote: String?,
        alreadyInDictionary: Boolean
    ) {
        stopSkeletonPulse()
        translationTextView.visibility = View.VISIBLE
        translationTextView.text = translatedText
        translationTextView.setTextColor(Color.parseColor("#FF86EFAC"))
        engineBadgeView.text = engineLabel

        if (alternatives.isNotEmpty()) {
            alternativesTextView.visibility = View.VISIBLE
            alternativesTextView.text = alternatives.joinToString("\n")
        } else {
            alternativesTextView.visibility = View.GONE
        }

        if (!fallbackNote.isNullOrBlank()) {
            errorHintView.visibility = View.VISIBLE
            errorHintView.text = fallbackNote
        } else {
            errorHintView.visibility = View.GONE
        }

        aiExplainButton.isEnabled = true
        aiExplainButton.alpha = 1f

        if (alreadyInDictionary) {
            setSaveState(enabled = false, text = "✓ УЖЕ В СЛОВАРЕ", isSaved = true)
        } else {
            setSaveState(enabled = true, text = "+ В СЛОВАРЬ", isSaved = false)
        }
    }

    fun showAiLoading() {
        aiExplainButton.isEnabled = false
        aiExplainButton.alpha = 0.6f
        aiExplainButton.text = "Думаю…"
        aiExplainContainer.visibility = View.VISIBLE
        aiExplainTextView.text = "Gemini Nano анализирует слово и контекст…"
        aiExplainTextView.setTextColor(Color.parseColor("#FFDDD6FE"))
    }

    fun showAiResult(explanation: String, suggestedCategoryName: String, suggestedType: EntryType) {
        aiExplainButton.isEnabled = true
        aiExplainButton.alpha = 1f
        aiExplainButton.text = "✨ ИИ-разбор"
        aiExplainContainer.visibility = View.VISIBLE
        aiExplainTextView.text = "✨ $explanation"
        aiExplainTextView.setTextColor(Color.parseColor("#FFEDE9FE"))
        typeBadgeView.text = suggestedType.labelRu
        selectCategoryByName(suggestedCategoryName)
    }

    fun showAiError(message: String) {
        aiExplainButton.isEnabled = true
        aiExplainButton.alpha = 1f
        aiExplainButton.text = "✨ ИИ-разбор"
        aiExplainContainer.visibility = View.VISIBLE
        aiExplainTextView.text = "⚠️ $message"
        aiExplainTextView.setTextColor(Color.parseColor("#FFFBBF24"))
    }

    fun selectCategoryByName(name: String) {
        val needle = name.trim().lowercase()
        val match = currentCategories.firstOrNull { it.name.lowercase() == needle }
            ?: currentCategories.firstOrNull { it.name.lowercase().contains(needle) || needle.contains(it.name.lowercase()) }
        if (match != null) {
            selectedCategory = match
            updateChipStyles()
        }
    }

    fun showError(message: String) {
        stopSkeletonPulse()
        translationTextView.visibility = View.VISIBLE
        translationTextView.text = "Не удалось перевести"
        translationTextView.setTextColor(Color.parseColor("#FFF87171"))
        engineBadgeView.text = "Ошибка"
        alternativesTextView.visibility = View.GONE
        errorHintView.visibility = View.VISIBLE
        errorHintView.text = message
        setSaveState(enabled = false, text = "+ В СЛОВАРЬ", isSaved = false)
    }

    fun markSaved(autoSaved: Boolean = false) {
        val label = if (autoSaved) "✓ АВТОСОХРАНЕНО" else "✓ В СЛОВАРЕ"
        setSaveState(enabled = false, text = label, isSaved = true)
    }

    fun markAlreadyExists() {
        setSaveState(enabled = false, text = "✓ УЖЕ В СЛОВАРЕ", isSaved = true)
    }

    private fun setSaveState(enabled: Boolean, text: String, isSaved: Boolean) {
        saveButton.isEnabled = enabled
        saveButton.text = text
        saveButton.alpha = if (enabled || isSaved) 1f else 0.55f
        saveButton.background = if (isSaved) {
            create3DBackground(Color.parseColor("#FF143524"), Color.parseColor("#FF0B1F15"), emerald, 16f, 3f)
        } else {
            create3DBackground(emerald, emeraldLip, null, 16f, 4f)
        }
        saveButton.setTextColor(if (isSaved) Color.parseColor("#FF6EE7B7") else emeraldDark)
    }

    private fun populateCategories(categories: List<CategoryEntity>, defaultCategoryId: Long?) {
        currentCategories = categories
        val preferred = categories.find { it.id == defaultCategoryId } ?: categories.lastOrNull()
        selectedCategory = preferred
        chipsRow.removeAllViews()
        chipViews.clear()

        for (cat in categories) {
            val chip = TextView(context).apply {
                text = "${cat.iconEmoji} ${cat.name}"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(11f), dp(6f), dp(11f), dp(6f))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6f) }
                setOnClickListener {
                    selectedCategory = cat
                    updateChipStyles()
                }
            }
            chipViews.add(cat.id to chip)
            chipsRow.addView(chip)
        }
        updateChipStyles()
    }

    private fun updateChipStyles() {
        val selectedId = selectedCategory?.id
        for ((id, view) in chipViews) {
            val isSelected = id == selectedId
            view.background = GradientDrawable().apply {
                setColor(if (isSelected) Color.parseColor("#FF143524") else surfaceElevated)
                cornerRadius = dpF(12f)
                setStroke(dp(1f), if (isSelected) emerald else borderColor)
            }
            view.setTextColor(if (isSelected) Color.parseColor("#FF6EE7B7") else textSecondary)
        }
    }

    private fun createPillBadge(text: String, bgColor: Int, txtColor: Int): TextView {
        return TextView(context).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(txtColor)
            setPadding(dp(8f), dp(4f), dp(8f), dp(4f))
            background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = dpF(9f)
            }
        }
    }

    private fun createSmallActionButton(text: String, bgColor: Int, txtColor: Int, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            this.text = text
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(txtColor)
            setPadding(dp(8f), dp(7f), dp(8f), dp(9f))
            background = create3DBackground(bgColor, Color.parseColor("#FF0F141A"), borderColor, 12f, 2f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setOnClickListener { onClick() }
        }
    }

    private fun create3DBackground(
        faceColor: Int,
        lipColor: Int,
        strokeColor: Int?,
        radiusDp: Float,
        lipDp: Float
    ): LayerDrawable {
        val lip = GradientDrawable().apply {
            setColor(lipColor)
            cornerRadius = dpF(radiusDp)
        }
        val face = GradientDrawable().apply {
            setColor(faceColor)
            cornerRadius = dpF(radiusDp)
            if (strokeColor != null) setStroke(dp(1f), strokeColor)
        }
        return LayerDrawable(arrayOf(lip, face)).apply {
            setLayerInset(1, 0, 0, 0, dp(lipDp))
        }
    }
}
