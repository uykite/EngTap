package com.engtap.app.overlay

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.engtap.app.EngTapApplication
import com.engtap.app.core.ai.AiEnrichmentResult
import com.engtap.app.core.ocr.AccessibilityTextNode
import com.engtap.app.core.ocr.MlKitOcrRecognizer
import com.engtap.app.core.ocr.OcrRect
import com.engtap.app.core.ocr.OcrSelectionResult
import com.engtap.app.core.ocr.OcrTextCorrector
import com.engtap.app.core.text.TextUtils
import com.engtap.app.data.local.entity.CategoryEntity
import com.engtap.app.data.local.entity.EntryType
import com.engtap.app.data.preferences.DEFAULT_ALLOWED_OVERLAY_PACKAGES
import com.engtap.app.data.preferences.OverlayVisibilityMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import kotlin.math.hypot

/**
 * System-wide AccessibilityService powering:
 * - Smart auto-show/hide floating spark pill (default: only X / Twitter, configurable in Settings)
 * - Accessibility text tree snapshot + dark-mode contrast ML Kit OCR reconciliation
 * - Tap-to-build sequential word clicking + Google Translate / Gemini Nano / DeepL + "✨ ИИ-разбор"
 */
class EngTapAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var windowManager: WindowManager
    private lateinit var ocrRecognizer: MlKitOcrRecognizer
    private lateinit var app: EngTapApplication

    private var bubbleView: OverlaySparkPillView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var captureRoot: FrameLayout? = null
    private var selectionCanvas: OverlaySelectionCanvasView? = null
    private var cardController: OverlayTranslationCardController? = null
    private var statusPillText: TextView? = null
    private var statusPillSpinner: ProgressBar? = null
    private var resetPillButton: TextView? = null

    private var currentScreenshot: Bitmap? = null
    private var currentForegroundPackage: String? = null
    private var activeOcrJob: Job? = null
    private var activeTranslateJob: Job? = null
    private var activeAiJob: Job? = null

    private var pendingSelection: OcrSelectionResult? = null
    private var pendingTranslation: String? = null
    private var pendingEntryType: EntryType = EntryType.WORD
    private var pendingAiEnrichment: AiEnrichmentResult? = null
    private var isCaptureShowing = false

    private var overlayEnabledPref = true
    private var visibilityModePref = OverlayVisibilityMode.SELECTED_APPS
    private var allowedPackagesPref: Set<String> = DEFAULT_ALLOWED_OVERLAY_PACKAGES

    private var lastContentRecheckUptimeMs = 0L
    private val settleRecheck250 = Runnable {
        refreshForegroundPackage(eventPackageName = null, allowEventPackageFallback = false)
    }
    private val settleRecheck650 = Runnable {
        refreshForegroundPackage(eventPackageName = null, allowEventPackageFallback = false)
    }

    private val density by lazy { resources.displayMetrics.density }
    private fun dp(value: Float): Int = (value * density).toInt()
    private fun dpF(value: Float): Float = value * density

    companion object {
        private const val TAG = "EngTapOverlay"
        private const val CONTENT_RECHECK_THROTTLE_MS = 300L
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        app = application as EngTapApplication
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        ocrRecognizer = MlKitOcrRecognizer()
        OverlayStateHolder.setServiceRunning(true)

        setupFloatingBubble()
        refreshForegroundPackage(eventPackageName = null, allowEventPackageFallback = false)
        updateBubbleVisibility()

        serviceScope.launch {
            app.settingsRepository.settingsFlow.collect { settings ->
                overlayEnabledPref = settings.overlayEnabledInApp
                visibilityModePref = settings.overlayVisibilityMode
                allowedPackagesPref = settings.overlayAllowedPackages
                refreshForegroundPackage(eventPackageName = null, allowEventPackageFallback = false)
                updateBubbleVisibility()
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val ev = event ?: return
        when (ev.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                refreshForegroundPackage(
                    eventPackageName = ev.packageName?.toString(),
                    allowEventPackageFallback = true
                )
                scheduleSettleRechecks()
            }

            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> {
                refreshForegroundPackage(
                    eventPackageName = null,
                    allowEventPackageFallback = false
                )
                scheduleSettleRechecks()
            }

            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                val pkg = ev.packageName?.toString()
                if (
                    pkg.isNullOrBlank() ||
                    pkg == currentForegroundPackage ||
                    OverlayVisibilityResolver.isOwnOrTransientPackage(pkg, packageName)
                ) {
                    return
                }
                val now = SystemClock.uptimeMillis()
                if (now - lastContentRecheckUptimeMs < CONTENT_RECHECK_THROTTLE_MS) {
                    return
                }
                lastContentRecheckUptimeMs = now
                refreshForegroundPackage(
                    eventPackageName = pkg,
                    allowEventPackageFallback = false
                )
            }
        }
    }

    private fun scheduleSettleRechecks() {
        mainHandler.removeCallbacks(settleRecheck250)
        mainHandler.removeCallbacks(settleRecheck650)
        mainHandler.postDelayed(settleRecheck250, 250L)
        mainHandler.postDelayed(settleRecheck650, 650L)
    }

    private fun snapshotWindowCandidates(): List<OverlayVisibilityResolver.WindowCandidate> {
        val allWindows = runCatching { windows }.getOrNull() ?: return emptyList()
        return allWindows.map { info ->
            OverlayVisibilityResolver.WindowCandidate(
                packageName = runCatching { info.root?.packageName?.toString() }.getOrNull(),
                isApplicationWindow = info.type == AccessibilityWindowInfo.TYPE_APPLICATION,
                isActive = info.isActive,
                isFocused = info.isFocused,
                isPictureInPicture = info.isInPictureInPictureMode,
                layer = info.layer
            )
        }
    }

    private fun refreshForegroundPackage(
        eventPackageName: String?,
        allowEventPackageFallback: Boolean
    ) {
        val candidates = snapshotWindowCandidates()
        val rootPkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
        val resolved = OverlayVisibilityResolver.resolveForegroundPackage(
            windows = candidates,
            rootInActiveWindowPackage = rootPkg,
            eventPackageName = eventPackageName,
            allowEventPackageFallback = allowEventPackageFallback,
            ownPackage = packageName,
            previousForegroundPackage = currentForegroundPackage
        )
        if (resolved != currentForegroundPackage) {
            Log.d(TAG, "Foreground package changed: $currentForegroundPackage -> $resolved (root=$rootPkg, event=$eventPackageName)")
            currentForegroundPackage = resolved
            updateBubbleVisibility()
        }
    }

    override fun onInterrupt() {
        dismissCaptureOverlay()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(settleRecheck250)
        mainHandler.removeCallbacks(settleRecheck650)
        dismissCaptureOverlay()
        removeFloatingBubble()
        if (::ocrRecognizer.isInitialized) {
            ocrRecognizer.close()
        }
        serviceScope.cancel()
        OverlayStateHolder.setServiceRunning(false)
        super.onDestroy()
    }

    private fun updateBubbleVisibility() {
        val shouldShow = OverlayVisibilityResolver.shouldShowBubble(
            overlayEnabledInApp = overlayEnabledPref,
            isCaptureShowing = isCaptureShowing,
            mode = visibilityModePref,
            allowedPackages = allowedPackagesPref,
            currentForegroundPackage = currentForegroundPackage
        )
        if (shouldShow && bubbleView == null) {
            setupFloatingBubble()
        }
        val view = bubbleView ?: return
        val targetVisibility = if (shouldShow) View.VISIBLE else View.GONE
        if (view.visibility != targetVisibility) {
            view.visibility = targetVisibility
            if (shouldShow) {
                view.requestLayout()
                view.invalidate()
            }
            Log.d(
                TAG,
                "Bubble visibility -> ${if (shouldShow) "VISIBLE" else "GONE"} (pkg=$currentForegroundPackage, mode=$visibilityModePref, enabled=$overlayEnabledPref)"
            )
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupFloatingBubble() {
        if (bubbleView != null) return

        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels
        val bubbleSize = dp(52f)

        val view = OverlaySparkPillView(this).apply {
            alpha = 0.88f
            elevation = dpF(10f)
            visibility = View.GONE
        }

        val params = WindowManager.LayoutParams(
            bubbleSize,
            bubbleSize,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screenW - bubbleSize - dp(8f)
            y = (screenH * 0.45f).toInt()
        }

        serviceScope.launch {
            val settings = app.settingsRepository.getSettings()
            val curScreenW = resources.displayMetrics.widthPixels
            val curScreenH = resources.displayMetrics.heightPixels
            params.x = if (settings.overlayBubbleOnRight) {
                curScreenW - bubbleSize - dp(8f)
            } else {
                dp(8f)
            }
            params.y = (curScreenH * settings.overlayBubbleYRatio).toInt()
            if (bubbleView === view && view.isAttachedToWindow) {
                runCatching { windowManager.updateViewLayout(view, params) }
                    .onFailure { Log.w(TAG, "Failed to restore bubble position", it) }
            }
        }

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop.toFloat()
        var initialX = 0
        var initialY = 0
        var downRawX = 0f
        var downRawY = 0f
        var isDrag = false

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.alpha = 1f
                    v.scaleX = 0.94f
                    v.scaleY = 0.94f
                    initialX = params.x
                    initialY = params.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    isDrag = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!isDrag && hypot(dx, dy) >= touchSlop) {
                        isDrag = true
                    }
                    if (isDrag) {
                        val maxH = resources.displayMetrics.heightPixels - bubbleSize
                        params.x = initialX + dx.toInt()
                        params.y = (initialY + dy.toInt()).coerceIn(dp(48f), maxH - dp(48f))
                        runCatching { windowManager.updateViewLayout(v, params) }
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.alpha = 0.88f
                    v.scaleX = 1f
                    v.scaleY = 1f
                    if (isDrag) {
                        val curW = resources.displayMetrics.widthPixels
                        val curH = resources.displayMetrics.heightPixels
                        val onRight = (params.x + bubbleSize / 2) >= curW / 2
                        params.x = if (onRight) curW - bubbleSize - dp(8f) else dp(8f)
                        runCatching { windowManager.updateViewLayout(v, params) }
                        val yRatio = params.y.toFloat() / curH.toFloat().coerceAtLeast(1f)
                        serviceScope.launch {
                            app.settingsRepository.setOverlayBubblePosition(yRatio, onRight)
                        }
                    } else if (event.actionMasked == MotionEvent.ACTION_UP) {
                        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        captureScreenAndOpenOverlay()
                    }
                    true
                }

                else -> false
            }
        }

        runCatching {
            windowManager.addView(view, params)
            bubbleView = view
            bubbleParams = params
        }.onFailure { err ->
            Log.e(TAG, "Failed to add floating bubble view", err)
        }
    }

    private fun removeFloatingBubble() {
        bubbleView?.let { runCatching { windowManager.removeView(it) } }
        bubbleView = null
        bubbleParams = null
    }

    private fun snapshotAccessibilityTextNodes(): List<AccessibilityTextNode> {
        val result = mutableListOf<AccessibilityTextNode>()
        val tempRect = Rect()
        var visited = 0
        val maxNodes = 350

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 24 || visited >= maxNodes) return
            visited++

            val pkg = node.packageName?.toString()
            if (!OverlayVisibilityResolver.isOwnOrTransientPackage(pkg, packageName)) {
                val text = node.text?.toString()?.trim()
                    ?: node.contentDescription?.toString()?.trim()
                if (!text.isNullOrBlank() && node.isVisibleToUser) {
                    node.getBoundsInScreen(tempRect)
                    if (tempRect.width() > 4 && tempRect.height() > 4) {
                        result.add(
                            AccessibilityTextNode(
                                text = text,
                                bounds = OcrRect(
                                    left = tempRect.left.toFloat(),
                                    top = tempRect.top.toFloat(),
                                    right = tempRect.right.toFloat(),
                                    bottom = tempRect.bottom.toFloat()
                                )
                            )
                        )
                    }
                }
            }

            val count = node.childCount
            for (i in 0 until count) {
                if (visited >= maxNodes) break
                val child = runCatching { node.getChild(i) }.getOrNull()
                if (child != null) walk(child, depth + 1)
            }
        }

        val allWindows = runCatching { windows }.getOrNull()
        if (!allWindows.isNullOrEmpty()) {
            for (window in allWindows) {
                if (visited >= maxNodes) break
                val root = runCatching { window.root }.getOrNull()
                val pkg = root?.packageName?.toString()
                if (root != null && !OverlayVisibilityResolver.isOwnOrTransientPackage(pkg, packageName)) {
                    walk(root, 0)
                }
            }
        } else {
            walk(runCatching { rootInActiveWindow }.getOrNull(), 0)
        }
        return result
    }

    private fun captureScreenAndOpenOverlay() {
        if (isCaptureShowing) return
        val accessibilityNodes = runCatching { snapshotAccessibilityTextNodes() }.getOrDefault(emptyList())
        bubbleView?.visibility = View.INVISIBLE

        mainHandler.postDelayed({
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val softwareBitmap = try {
                            val hwBuffer = screenshot.hardwareBuffer
                            val wrapped = Bitmap.wrapHardwareBuffer(hwBuffer, screenshot.colorSpace)
                            val copy = wrapped?.copy(Bitmap.Config.ARGB_8888, false)
                            wrapped?.recycle()
                            hwBuffer.close()
                            copy
                        } catch (t: Throwable) {
                            null
                        }

                        if (softwareBitmap == null) {
                            showToast("Не удалось обработать снимок экрана")
                            updateBubbleVisibility()
                            return
                        }

                        showCaptureOverlay(softwareBitmap, accessibilityNodes)
                    }

                    override fun onFailure(errorCode: Int) {
                        showToast("Ошибка захвата экрана (код $errorCode)")
                        updateBubbleVisibility()
                    }
                }
            )
        }, 70L)
    }

    private fun showCaptureOverlay(
        bitmap: Bitmap,
        accessibilityNodes: List<AccessibilityTextNode>
    ) {
        dismissCaptureOverlay(restoreBubbleAfter = false)
        currentScreenshot = bitmap
        isCaptureShowing = true

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        val canvasView = OverlaySelectionCanvasView(
            context = this,
            onSelectionChanged = { selection, count, _ ->
                handleSelectionChanged(selection, count)
            }
        ).apply {
            setScreenshot(bitmap)
        }
        root.addView(
            canvasView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14f), dp(8f), dp(8f), dp(8f))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EB141A22"))
                cornerRadius = dpF(20f)
                setStroke(dp(1f), Color.parseColor("#FF2E3846"))
            }
            elevation = dpF(12f)
        }

        val spinner = ProgressBar(this).apply {
            isIndeterminate = true
            layoutParams = LinearLayout.LayoutParams(dp(18f), dp(18f)).apply { marginEnd = dp(8f) }
        }
        val statusText = TextView(this).apply {
            text = "Распознаю текст…"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(Color.parseColor("#FFF1F5F9"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val resetBtn = TextView(this).apply {
            text = "Сброс"
            visibility = View.GONE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(Color.parseColor("#FF38BDF8"))
            setPadding(dp(10f), dp(4f), dp(10f), dp(4f))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF153244"))
                cornerRadius = dpF(12f)
            }
            setOnClickListener { selectionCanvas?.clearSelection() }
        }
        val closeIcon = TextView(this).apply {
            text = "✕"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(Color.parseColor("#FFCBD5E1"))
            setPadding(dp(10f), dp(2f), dp(10f), dp(2f))
            setOnClickListener { dismissCaptureOverlay() }
        }
        topBar.addView(spinner)
        topBar.addView(statusText)
        topBar.addView(resetBtn)
        topBar.addView(closeIcon)

        val topBarParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP
        ).apply {
            topMargin = dp(44f)
            marginStart = dp(14f)
            marginEnd = dp(14f)
        }
        root.addView(topBar, topBarParams)

        val controller = OverlayTranslationCardController(
            context = this,
            onSpeak = { text -> app.ttsManager.speak(text) },
            onSave = { category -> saveCurrentSelection(category) },
            onRequestAiExplain = { requestAiAnalysisForCurrent() },
            onSelectFullSentence = { selectionCanvas?.selectFullSentence() },
            onClearSelection = { selectionCanvas?.clearSelection() },
            onClose = { dismissCaptureOverlay() }
        )
        controller.hide()

        val cardParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        ).apply {
            bottomMargin = dp(26f)
            marginStart = dp(12f)
            marginEnd = dp(12f)
        }
        root.addView(controller.rootView, cardParams)

        captureRoot = root
        selectionCanvas = canvasView
        cardController = controller
        statusPillText = statusText
        statusPillSpinner = spinner
        resetPillButton = resetBtn

        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        runCatching { windowManager.addView(root, layoutParams) }

        activeOcrJob?.cancel()
        activeOcrJob = serviceScope.launch {
            val result = ocrRecognizer.recognize(bitmap)
            result.onSuccess { rawDoc ->
                val correctedDoc = if (accessibilityNodes.isNotEmpty()) {
                    OcrTextCorrector.reconcile(rawDoc, accessibilityNodes)
                } else {
                    rawDoc
                }
                selectionCanvas?.setOcrDocument(correctedDoc)
                statusPillSpinner?.visibility = View.GONE
                statusPillText?.text = if (correctedDoc.allWords.isEmpty()) {
                    "Текст не найден. Нажми ✕"
                } else {
                    "Тапай по словам, чтобы собрать фразу"
                }
            }.onFailure { err ->
                statusPillSpinner?.visibility = View.GONE
                statusPillText?.text = "Ошибка OCR: ${err.message ?: "неизвестно"}"
            }
        }
    }

    private fun handleSelectionChanged(selection: OcrSelectionResult?, selectedCount: Int) {
        activeTranslateJob?.cancel()
        activeAiJob?.cancel()
        pendingAiEnrichment = null
        val controller = cardController ?: return

        if (selection == null || selectedCount == 0) {
            pendingSelection = null
            pendingTranslation = null
            resetPillButton?.visibility = View.GONE
            statusPillText?.text = "Тапай по словам, чтобы собрать фразу"
            controller.hide()
            return
        }

        resetPillButton?.visibility = View.VISIBLE
        statusPillText?.text = if (selectedCount == 1) {
            "Выбрано 1 слово — тапай ещё для фразы"
        } else {
            "Собрано слов: $selectedCount (тапни снова, чтобы убрать)"
        }

        pendingSelection = selection
        pendingTranslation = null
        pendingEntryType = TextUtils.detectEntryType(selection.selectedText)
        captureRoot?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

        activeTranslateJob = serviceScope.launch {
            val categories = app.vocabRepository.getAllCategories()
            val defaultCatId = app.vocabRepository.getDefaultCategoryId()
            controller.showLoading(
                originalText = selection.selectedText,
                selectedWordCount = selectedCount,
                entryType = pendingEntryType,
                contextSentence = selection.contextSentence,
                categories = categories,
                defaultCategoryId = defaultCatId
            )

            if (selectedCount > 1) {
                delay(240L)
            }

            val existing = app.vocabRepository.findByNormalized(selection.selectedText)
            val translateResult = app.hybridTranslator.translate(
                text = selection.selectedText,
                contextSentence = selection.contextSentence
            )

            translateResult.onSuccess { tr ->
                pendingTranslation = tr.translatedText
                val engineLabel = if (tr.isFallback) "${tr.engineUsed.displayName} (фолбэк)" else tr.engineUsed.displayName
                val fallbackHint = if (tr.isFallback) {
                    "Использован ${tr.engineUsed.displayName}: ${tr.fallbackReason ?: "резерв"}"
                } else null
                controller.showTranslated(
                    translatedText = tr.translatedText,
                    engineLabel = engineLabel,
                    alternatives = tr.alternatives,
                    fallbackNote = fallbackHint,
                    alreadyInDictionary = existing != null
                )

                val autoSave = app.settingsRepository.getSettings().autoSaveOverlay
                if (autoSave && selectedCount == 1 && existing == null) {
                    val saveRes = app.vocabRepository.saveEntry(
                        originalText = selection.selectedText,
                        translation = tr.translatedText,
                        contextSentence = selection.contextSentence,
                        categoryId = defaultCatId,
                        entryType = pendingEntryType,
                        sourceApp = currentForegroundPackage
                    )
                    if (!saveRes.alreadyExisted) controller.markSaved(autoSaved = true)
                    else controller.markAlreadyExists()
                }
            }.onFailure { err ->
                controller.showError(err.message ?: "Нет сети и не загружена модель ML Kit")
            }
        }
    }

    private fun requestAiAnalysisForCurrent() {
        val selection = pendingSelection ?: return
        val translation = pendingTranslation ?: return
        val controller = cardController ?: return

        activeAiJob?.cancel()
        controller.showAiLoading()
        activeAiJob = serviceScope.launch {
            val categories = app.vocabRepository.getAllCategories()
            val catNames = categories.map { it.name }
            app.aiTeacherEngine.classifyAndExplain(
                selectedText = selection.selectedText,
                translation = translation,
                contextSentence = selection.contextSentence,
                availableCategories = catNames
            ).onSuccess { enrichment ->
                pendingAiEnrichment = enrichment
                pendingEntryType = enrichment.suggestedEntryType
                controller.showAiResult(
                    explanation = enrichment.combinedExplanation,
                    suggestedCategoryName = enrichment.suggestedCategoryName,
                    suggestedType = enrichment.suggestedEntryType
                )
            }.onFailure { err ->
                controller.showAiError(err.message ?: "Gemini Nano недоступен")
            }
        }
    }

    private fun saveCurrentSelection(category: CategoryEntity) {
        val selection = pendingSelection ?: return
        val translation = pendingTranslation ?: return
        val controller = cardController ?: return
        val ai = pendingAiEnrichment

        serviceScope.launch {
            val examplesJson = ai?.generatedExamples?.takeIf { it.isNotEmpty() }?.let { list ->
                JSONArray().apply { list.forEach { put(it) } }.toString()
            }
            val result = app.vocabRepository.saveEntry(
                originalText = selection.selectedText,
                translation = translation,
                contextSentence = selection.contextSentence,
                categoryId = category.id,
                entryType = ai?.suggestedEntryType ?: pendingEntryType,
                sourceApp = currentForegroundPackage,
                aiExplanation = ai?.combinedExplanation,
                aiExamplesJson = examplesJson,
                aiEnriched = ai != null
            )
            captureRoot?.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            if (result.alreadyExisted) {
                controller.markAlreadyExists()
            } else {
                controller.markSaved(autoSaved = false)
            }
        }
    }

    private fun dismissCaptureOverlay(restoreBubbleAfter: Boolean = true) {
        activeOcrJob?.cancel()
        activeTranslateJob?.cancel()
        activeAiJob?.cancel()
        activeOcrJob = null
        activeTranslateJob = null
        activeAiJob = null
        pendingSelection = null
        pendingTranslation = null
        pendingAiEnrichment = null

        selectionCanvas?.releaseBitmap()
        captureRoot?.let { runCatching { windowManager.removeView(it) } }
        captureRoot = null
        selectionCanvas = null
        cardController = null
        statusPillText = null
        statusPillSpinner = null
        resetPillButton = null

        currentScreenshot?.let {
            if (!it.isRecycled) it.recycle()
        }
        currentScreenshot = null
        isCaptureShowing = false

        if (restoreBubbleAfter) {
            updateBubbleVisibility()
        }
    }

    private fun showToast(message: String) {
        mainHandler.post {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }
    }
}
