package com.engtap.app.ui.practice

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.engtap.app.core.text.TextUtils
import com.engtap.app.core.training.StudyFilter
import com.engtap.app.core.training.TrainingMode
import com.engtap.app.core.training.TranslationDirection
import com.engtap.app.ui.components.AiSparkOrb
import com.engtap.app.ui.components.EngTapBadge
import com.engtap.app.ui.components.EngTapFilterChip
import com.engtap.app.ui.components.EngTapSegmentedControl
import com.engtap.app.ui.components.SparkMood
import com.engtap.app.ui.components.TactileButton
import com.engtap.app.ui.components.TactileCard
import com.engtap.app.ui.components.darken
import com.engtap.app.ui.components.dotGridOverlay
import com.engtap.app.ui.components.meshGradientSurface
import com.engtap.app.ui.components.staggeredEntrance
import com.engtap.app.ui.theme.EngTapAmber
import com.engtap.app.ui.theme.EngTapError
import com.engtap.app.ui.theme.EngTapPrimary
import com.engtap.app.ui.theme.EngTapSecondary
import com.engtap.app.ui.theme.EngTapTertiary

private data class ModeCardSpec(
    val mode: TrainingMode,
    val icon: ImageVector,
    val accent: Color,
    val emoji: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PracticeScreen(
    viewModel: PracticeViewModel,
    onSessionActiveChanged: (Boolean) -> Unit = {},
    onNavigateToDictionary: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activeSession by viewModel.activeSession.collectAsStateWithLifecycle()

    LaunchedEffect(activeSession != null) {
        onSessionActiveChanged(activeSession != null)
    }

    DisposableEffect(Unit) {
        onDispose { onSessionActiveChanged(false) }
    }

    DisposableEffect(lifecycleOwner, context) {
        viewModel.refreshSetupStatus(context)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSetupStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    activeSession?.let { session ->
        key(session.sessionId) {
            TrainingSessionScreen(
                sessionTitle = session.title,
                initialQuestions = session.questions,
                pool = session.pool,
                autoSpeak = state.autoSpeak,
                onToggleAutoSpeak = { viewModel.toggleAutoSpeak(it) },
                onSpeak = { text, slow -> viewModel.speak(text, slow) },
                onGradeWord = { id, grade -> viewModel.recordWordGrade(id, grade) },
                onMarkMastered = { id -> viewModel.markWordMastered(id) },
                onEditEntry = { entry, orig, trans, ctx ->
                    viewModel.updateEntryInSession(entry, orig, trans, ctx)
                },
                onExplainMistake = { prompt, userAns, correctAns, ctx ->
                    viewModel.explainMistake(prompt, userAns, correctAns, ctx)
                },
                onRestartRound = { xp -> viewModel.restartCurrentModeAfterFinish(xp) },
                onPracticeMissed = { xp, missedIds -> viewModel.practiceMissedAfterFinish(xp, missedIds) },
                onSessionFinished = { xp -> viewModel.finishSession(xp) },
                onClose = { viewModel.closeSession() }
            )
        }
        return
    }

    val modeCards = listOf(
        ModeCardSpec(TrainingMode.FLASHCARDS, Icons.Rounded.Style, EngTapPrimary, "🃏"),
        ModeCardSpec(TrainingMode.QUIZ, Icons.Rounded.Quiz, EngTapSecondary, "🎯"),
        ModeCardSpec(TrainingMode.LISTENING, Icons.Rounded.GraphicEq, EngTapTertiary, "🎧"),
        ModeCardSpec(TrainingMode.WORD_BUILDER, Icons.Rounded.Extension, Color(0xFF14B8A6), "🧩"),
        ModeCardSpec(TrainingMode.MATCHING, Icons.Rounded.Link, EngTapAmber, "🔗"),
        ModeCardSpec(TrainingMode.TYPING, Icons.Rounded.Keyboard, Color(0xFFEC4899), "✍️")
    )

    var mlKitBannerDismissed by remember { mutableStateOf(false) }
    var showConfigSheet by remember { mutableStateOf(false) }
    val showSetupBanner = !state.isOverlayEnabled || (!state.isMlKitReady && !mlKitBannerDismissed)

    val selectedCategory = state.categoriesWithWords.firstOrNull { it.id == state.selectedCategoryId }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Top Game HUD Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HudPill(Icons.Rounded.LocalFireDepartment, EngTapAmber, "${state.stats.currentStreak}", Modifier.weight(0.95f))
                HudPill(Icons.Rounded.Bolt, EngTapSecondary, "${state.stats.totalXp} XP", Modifier.weight(1.2f))
                HudPill(Icons.Rounded.TrackChanges, EngTapPrimary, "${state.dueCount} к повт.", Modifier.weight(1.3f))
            }
        }

        // 2. Dictionary Mastery Progress Card
        if (state.totalWords > 0) {
            item {
                MasteryProgressCard(
                    mastered = state.masteredWordsCount,
                    learning = state.learningWordsCount,
                    newWords = state.newWordsCount,
                    total = state.totalWords
                )
            }
        }

        // 3. Setup Status Banner (dismissible when only optional ML Kit is missing)
        if (showSetupBanner) {
            item {
                val requiredMissing = !state.isOverlayEnabled
                TactileCard(
                    borderColor = if (requiredMissing) EngTapAmber.copy(alpha = 0.45f) else EngTapSecondary.copy(alpha = 0.35f),
                    containerColor = Color(0xFF161C24)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Подготовка", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                                EngTapBadge(
                                    text = if (requiredMissing) "Требуется" else "Опционально",
                                    color = if (requiredMissing) EngTapAmber else EngTapSecondary
                                )
                            }
                            if (!requiredMissing) {
                                IconButton(
                                    onClick = { mlKitBannerDismissed = true },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Скрыть",
                                        tint = Color(0xFF94A3B8),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        SetupStepRow(
                            done = state.isOverlayEnabled,
                            title = "Оверлей Accessibility",
                            subtitle = if (state.isOverlayEnabled) "Авто-показ в X активен" else "Включи EngTap в спецвозможностях",
                            buttonText = "Включить",
                            busy = false,
                            onAction = {
                                val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }
                        )
                        SetupStepRow(
                            done = state.isMlKitReady,
                            title = "Запасной офлайн ML Kit",
                            subtitle = state.modelMessage
                                ?: if (state.isMlKitReady) "Готов на случай без сети" else "Необязательно, ~30 МБ",
                            buttonText = "Скачать",
                            busy = state.isDownloadingModel,
                            onAction = { viewModel.downloadMlKitModel() }
                        )
                    }
                }
            }
        }

        // 4. Hero Smart Training Card with Compact Config Strip
        item {
            val readyCount = if (state.filteredCount > 0) state.filteredCount else state.totalWords
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .meshGradientSurface(
                        colors = listOf(EngTapPrimary, EngTapSecondary, EngTapTertiary),
                        baseColor = Color(0xFF111A22)
                    )
                    .dotGridOverlay(
                        spacing = 20.dp,
                        dotRadius = 1.dp,
                        color = Color.White.copy(alpha = 0.055f)
                    )
                    .border(BorderStroke(1.dp, EngTapPrimary.copy(alpha = 0.35f)), RoundedCornerShape(24.dp))
                    .padding(18.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            EngTapBadge(text = "РЕКОМЕНДУЕМ", color = EngTapPrimary)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Умная тренировка",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (state.totalWords > 0) {
                                    "Адаптивный микс • ${TextUtils.pluralWords(readyCount)}"
                                } else {
                                    "Зайди в X и тапни по искре ✦, чтобы добавить первые слова"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFCBD5E1),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        AiSparkOrb(
                            size = 68.dp,
                            mood = if (state.wordsToday >= state.stats.dailyGoalWords) SparkMood.CELEBRATE else SparkMood.IDLE
                        )
                    }

                    if (state.totalWords > 0) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                ConfigPill(text = selectedCategory?.let { "${it.iconEmoji} ${it.name}" } ?: state.selectedFilter.labelRu)
                                ConfigPill(text = "${state.sessionLength} сл.")
                                ConfigPill(text = state.selectedDirection.labelRu)
                            }
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF1A2530),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                                modifier = Modifier.clickable { showConfigSheet = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.Tune,
                                        contentDescription = "Настроить",
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Настроить",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    TactileButton(
                        text = if (state.totalWords > 0) "НАЧАТЬ ТРЕНИРОВКУ" else "ОТКРЫТЬ СЛОВАРЬ",
                        leadingIcon = Icons.Rounded.PlayArrow,
                        containerColor = EngTapPrimary,
                        modifier = Modifier.fillMaxWidth(),
                        height = 50.dp,
                        onClick = {
                            if (state.totalWords > 0) viewModel.startMode(TrainingMode.SMART_MIX)
                            else onNavigateToDictionary()
                        }
                    )
                }
            }
        }

        // 5. Conditional "Hard Words" Quick Card
        if (state.hardWordsCount > 0) {
            item {
                TactileCard(
                    containerColor = Color(0xFF281D14),
                    borderColor = EngTapAmber.copy(alpha = 0.55f),
                    lipColor = Color(0xFF17110B),
                    cornerRadius = 18.dp,
                    lipHeight = 3.dp,
                    onClick = {
                        viewModel.startMode(TrainingMode.SMART_MIX, overrideFilter = StudyFilter.HARD)
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(EngTapError.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = EngTapAmber,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Трудные слова",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = "${TextUtils.pluralWords(state.hardWordsCount)} с ошибками — быстрый разбор",
                                fontSize = 12.sp,
                                color = Color(0xFFFDE68A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            Icons.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = EngTapAmber,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 6. Symmetrical 2×3 Bento Grid of Individual Learning Modes
        item {
            Text(
                text = "Отдельные режимы",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                modeCards.chunked(2).forEachIndexed { rowIdx, rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEachIndexed { colIdx, spec ->
                            ModeCard(
                                spec = spec,
                                enabled = state.totalWords > 0,
                                modifier = Modifier
                                    .weight(1f)
                                    .staggeredEntrance(index = rowIdx * 2 + colIdx),
                                onClick = { viewModel.startMode(spec.mode) }
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(10.dp)) }
    }

    if (showConfigSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showConfigSheet = false },
            sheetState = sheetState,
            containerColor = Color(0xFF131922)
        ) {
            TrainingConfigBottomSheet(
                state = state,
                onSelectFilter = { viewModel.selectFilter(it) },
                onSelectCategory = { viewModel.selectCategory(it) },
                onSelectLength = { viewModel.selectSessionLength(it) },
                onSelectDirection = { viewModel.selectDirection(it) },
                onToggleAutoSpeak = { viewModel.toggleAutoSpeak(it) },
                onDone = { showConfigSheet = false }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrainingConfigBottomSheet(
    state: PracticeUiState,
    onSelectFilter: (StudyFilter) -> Unit,
    onSelectCategory: (Long?) -> Unit,
    onSelectLength: (Int) -> Unit,
    onSelectDirection: (TranslationDirection) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onDone: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Настройка тренировки",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Какие слова брать", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF94A3B8))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudyFilter.entries.forEach { filter ->
                    EngTapFilterChip(
                        label = filter.labelRu,
                        selected = state.selectedFilter == filter,
                        accent = EngTapPrimary,
                        showClearIcon = false,
                        onClick = { onSelectFilter(filter) }
                    )
                }
            }
        }

        if (state.categoriesWithWords.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Тема (необязательно)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF94A3B8))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.categoriesWithWords.forEach { cat ->
                        EngTapFilterChip(
                            label = "${cat.iconEmoji} ${cat.name} (${cat.wordCount})",
                            selected = state.selectedCategoryId == cat.id,
                            accent = EngTapSecondary,
                            showClearIcon = true,
                            onClick = { onSelectCategory(cat.id) }
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Длина урока", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF94A3B8))
            EngTapSegmentedControl(
                options = listOf(5, 10, 15),
                selected = state.sessionLength.let { if (it in listOf(5, 10, 15)) it else 10 },
                label = { "$it слов" },
                onSelect = onSelectLength,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Направление перевода", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF94A3B8))
            EngTapSegmentedControl(
                options = TranslationDirection.entries,
                selected = state.selectedDirection,
                label = { it.labelRu },
                onSelect = onSelectDirection,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Авто-озвучка слов", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("Озвучивать английские слова при показе", fontSize = 12.sp, color = Color(0xFF94A3B8))
            }
            Switch(
                checked = state.autoSpeak,
                onCheckedChange = onToggleAutoSpeak,
                colors = SwitchDefaults.colors(checkedTrackColor = EngTapPrimary)
            )
        }

        TactileButton(
            text = "ГОТОВО",
            modifier = Modifier.fillMaxWidth(),
            height = 48.dp,
            onClick = onDone
        )
    }
}

@Composable
private fun MasteryProgressCard(
    mastered: Int,
    learning: Int,
    newWords: Int,
    total: Int
) {
    val safeTotal = total.coerceAtLeast(1).toFloat()
    val masteredWeight = (mastered / safeTotal).coerceAtLeast(0f)
    val learningWeight = (learning / safeTotal).coerceAtLeast(0f)
    val newWeight = (newWords / safeTotal).coerceAtLeast(0f)

    TactileCard(
        containerColor = Color(0xFF141B24),
        borderColor = Color.White.copy(alpha = 0.08f),
        cornerRadius = 18.dp,
        lipHeight = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Прогресс словаря",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Text(
                    text = "Всего $total",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF94A3B8)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(9.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(0xFF232C38)),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (masteredWeight > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(masteredWeight)
                            .height(9.dp)
                            .background(EngTapPrimary)
                    )
                }
                if (learningWeight > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(learningWeight)
                            .height(9.dp)
                            .background(EngTapSecondary)
                    )
                }
                if (newWeight > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(newWeight)
                            .height(9.dp)
                            .background(Color(0xFF3A4656))
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MasteryLegendDot(EngTapPrimary, "Выучены", mastered)
                MasteryLegendDot(EngTapSecondary, "В процессе", learning)
                MasteryLegendDot(Color(0xFF64748B), "Новые", newWords)
            }
        }
    }
}

@Composable
private fun MasteryLegendDot(color: Color, label: String, count: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = "$label: $count",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFFCBD5E1)
        )
    }
}

@Composable
private fun ConfigPill(text: String) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = Color.White.copy(alpha = 0.08f)
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFE2E8F0),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ModeCard(
    spec: ModeCardSpec,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = if (enabled) spec.accent.copy(alpha = 0.13f) else Color(0xFF151B22)
    val border = if (enabled) spec.accent.copy(alpha = 0.45f) else Color(0xFF283240)
    TactileCard(
        modifier = modifier,
        containerColor = bg,
        borderColor = border,
        lipColor = if (enabled) spec.accent.darken(0.35f) else Color(0xFF0A0E13),
        cornerRadius = 20.dp,
        lipHeight = 4.dp,
        onClick = if (enabled) onClick else null
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(spec.accent.copy(alpha = if (enabled) 0.22f else 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(spec.emoji, fontSize = 20.sp)
                }
                Icon(
                    imageVector = spec.icon,
                    contentDescription = null,
                    tint = if (enabled) spec.accent else Color(0xFF475569),
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = spec.mode.titleRu,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (enabled) Color.White else Color(0xFF64748B),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = spec.mode.subtitleRu,
                fontSize = 12.sp,
                color = if (enabled) Color(0xFFCBD5E1) else Color(0xFF475569),
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HudPill(icon: ImageVector, color: Color, value: String, modifier: Modifier = Modifier) {
    TactileCard(
        modifier = modifier,
        containerColor = Color(0xFF151B23),
        borderColor = Color.White.copy(alpha = 0.08f),
        cornerRadius = 15.dp,
        lipHeight = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(4.dp))
            Text(text = value, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1)
        }
    }
}

@Composable
private fun SetupStepRow(
    done: Boolean,
    title: String,
    subtitle: String,
    buttonText: String,
    busy: Boolean,
    onAction: () -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (done) EngTapPrimary else Color(0xFF64748B),
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
            Text(subtitle, fontSize = 12.sp, color = Color(0xFF94A3B8))
        }
        if (!done) {
            Spacer(Modifier.width(10.dp))
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp, color = EngTapPrimary)
            } else {
                TactileButton(
                    text = buttonText,
                    onClick = onAction,
                    height = 36.dp,
                    lipHeight = 3.dp,
                    cornerRadius = 12.dp,
                    leadingIcon = if (buttonText == "Скачать") Icons.Rounded.Download else null
                )
            }
        }
    }
}
