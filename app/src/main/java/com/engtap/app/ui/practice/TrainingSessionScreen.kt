package com.engtap.app.ui.practice

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.engtap.app.core.training.AnswerMatchResult
import com.engtap.app.core.training.ReviewGrade
import com.engtap.app.core.training.SrsScheduler
import com.engtap.app.core.training.SrsUpdate
import com.engtap.app.core.training.TrainingQuestion
import com.engtap.app.core.training.TrainingSessionBuilder
import com.engtap.app.data.local.dao.VocabWithCategory
import com.engtap.app.data.local.entity.VocabEntryEntity
import com.engtap.app.ui.components.AiSparkOrb
import com.engtap.app.ui.components.EngTapBadge
import com.engtap.app.ui.components.MasteryBar
import com.engtap.app.ui.components.SparkMood
import com.engtap.app.ui.components.TactileButton
import com.engtap.app.ui.components.TactileCard
import com.engtap.app.ui.theme.EngTapAmber
import com.engtap.app.ui.theme.EngTapBgDark
import com.engtap.app.ui.theme.EngTapError
import com.engtap.app.ui.theme.EngTapPrimary
import com.engtap.app.ui.theme.EngTapSecondary
import com.engtap.app.ui.theme.EngTapTertiary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class SessionQueueItem(
    val uid: Long,
    val question: TrainingQuestion,
    val isRetry: Boolean = false,
    val retryCount: Int = 0
)

private enum class WordSessionStatus(val labelRu: String, val color: Color) {
    CORRECT("Верно", EngTapPrimary),
    TYPO("Опечатка", EngTapAmber),
    MISSED("Была ошибка", EngTapError),
    MASTERED("Выучено", EngTapSecondary)
}

private data class WordSessionSummaryItem(
    val entryId: Long,
    val originalText: String,
    val translation: String,
    val status: WordSessionStatus,
    val masteryLevel: Int,
    val nextReviewLabel: String
)

@Composable
fun TrainingSessionScreen(
    sessionTitle: String,
    initialQuestions: List<TrainingQuestion>,
    pool: List<VocabWithCategory>,
    autoSpeak: Boolean,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onSpeak: (text: String, slow: Boolean) -> Unit,
    onGradeWord: suspend (entryId: Long, grade: ReviewGrade) -> SrsUpdate?,
    onMarkMastered: suspend (entryId: Long) -> SrsUpdate?,
    onEditEntry: (entry: VocabEntryEntity, newOriginal: String, newTranslation: String, newContext: String?) -> Unit,
    onExplainMistake: suspend (prompt: String, userAnswer: String, correctAnswer: String, contextSentence: String?) -> Result<String>,
    onRestartRound: (xpEarned: Int) -> Unit,
    onPracticeMissed: (xpEarned: Int, missedIds: List<Long>) -> Unit,
    onSessionFinished: (xpEarned: Int) -> Unit,
    onClose: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val queue = remember {
        mutableStateListOf<SessionQueueItem>().apply {
            initialQuestions.forEachIndexed { idx, q ->
                add(SessionQueueItem(uid = idx.toLong(), question = q))
            }
        }
    }
    var nextUid by remember { mutableIntStateOf(initialQuestions.size + 1) }

    // Keep queue synced when an entry is edited inline
    LaunchedEffect(initialQuestions) {
        val byEntryId = initialQuestions.associateBy { it.primaryEntryId }
        for (i in queue.indices) {
            val item = queue[i]
            val q = item.question
            if (q is TrainingQuestion.MatchingRound) {
                val updatedRound = initialQuestions.filterIsInstance<TrainingQuestion.MatchingRound>()
                    .firstOrNull { round ->
                        round.pairs.map { it.entryId }.toSet() == q.pairs.map { it.entryId }.toSet()
                    }
                if (updatedRound != null && updatedRound != q) {
                    queue[i] = item.copy(question = updatedRound)
                }
            } else {
                val refreshed = byEntryId[q.primaryEntryId]
                if (refreshed != null && refreshed::class == q::class && refreshed != q) {
                    queue[i] = item.copy(question = refreshed)
                }
            }
        }
    }

    var currentIndex by remember { mutableIntStateOf(0) }
    var firstTryCorrectCount by remember { mutableIntStateOf(0) }
    var answeredPrimaryCount by remember { mutableIntStateOf(0) }
    var combo by remember { mutableIntStateOf(0) }
    var bestCombo by remember { mutableIntStateOf(0) }
    var xpEarned by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }

    val wordOutcomes = remember { mutableStateMapOf<Long, WordSessionSummaryItem>() }

    var pendingFeedback by remember(currentIndex) { mutableStateOf<ExerciseAnswerEvent?>(null) }
    var autoAdvancing by remember(currentIndex) { mutableStateOf(false) }
    var advancedGuard by remember(currentIndex) { mutableStateOf(false) }

    var showExitConfirm by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<VocabEntryEntity?>(null) }

    var aiExplanationText by remember(currentIndex) { mutableStateOf<String?>(null) }
    var aiExplanationLoading by remember(currentIndex) { mutableStateOf(false) }
    var aiExplanationError by remember(currentIndex) { mutableStateOf<String?>(null) }

    BackHandler(enabled = !finished) {
        if (currentIndex > 0 || answeredPrimaryCount > 0) {
            showExitConfirm = true
        } else {
            onClose()
        }
    }

    val currentItem = queue.getOrNull(currentIndex)

    fun recordOutcome(
        entry: VocabEntryEntity,
        grade: ReviewGrade,
        status: WordSessionStatus,
        isRetry: Boolean,
        overrideMastered: Boolean = false
    ) {
        scope.launch {
            val srsUpdate = when {
                overrideMastered -> onMarkMastered(entry.id)
                !isRetry -> onGradeWord(entry.id, grade)
                else -> null
            }
            val existing = wordOutcomes[entry.id]
            val finalStatus = when {
                overrideMastered -> WordSessionStatus.MASTERED
                existing != null && existing.status == WordSessionStatus.MISSED -> WordSessionStatus.MISSED
                existing != null && existing.status == WordSessionStatus.TYPO && status == WordSessionStatus.CORRECT -> WordSessionStatus.TYPO
                else -> status
            }
            val nextLabel = srsUpdate?.let { "через ${SrsScheduler.formatIntervalRu(it.intervalMillis)}" }
                ?: existing?.nextReviewLabel
                ?: "повторено"
            val newMastery = srsUpdate?.masteryLevel ?: existing?.masteryLevel ?: entry.masteryLevel

            wordOutcomes[entry.id] = WordSessionSummaryItem(
                entryId = entry.id,
                originalText = entry.originalText,
                translation = entry.translation,
                status = finalStatus,
                masteryLevel = newMastery,
                nextReviewLabel = nextLabel
            )
        }
    }

    fun moveNext(addRetryItem: SessionQueueItem? = null) {
        if (advancedGuard) return
        advancedGuard = true
        if (addRetryItem != null) {
            queue.add(addRetryItem)
        }
        pendingFeedback = null
        autoAdvancing = false
        if (currentIndex + 1 >= queue.size) {
            xpEarned += 15
            finished = true
        } else {
            currentIndex++
        }
    }

    fun findCurrentEntry(q: TrainingQuestion?): VocabEntryEntity? {
        return when (q) {
            is TrainingQuestion.Flashcard -> q.item.entry
            is TrainingQuestion.Quiz -> q.item.entry
            is TrainingQuestion.Listening -> q.item.entry
            is TrainingQuestion.WordBuilder -> q.item.entry
            is TrainingQuestion.Typing -> q.item.entry
            is TrainingQuestion.MatchingRound -> null
            null -> null
        }
    }

    fun completeExercise(
        item: SessionQueueItem,
        grade: ReviewGrade,
        status: WordSessionStatus,
        xpBonus: Int
    ) {
        val entry = findCurrentEntry(item.question)
        if (!item.isRetry) {
            answeredPrimaryCount++
        }
        if (grade != ReviewGrade.AGAIN) {
            if (!item.isRetry) {
                firstTryCorrectCount++
            }
            combo++
            if (combo > bestCombo) bestCombo = combo
            xpEarned += if (item.isRetry) 5 else xpBonus
        } else {
            combo = 0
        }

        if (entry != null) {
            recordOutcome(entry, grade, status, item.isRetry)
        }

        val retryItem = if (grade == ReviewGrade.AGAIN && item.retryCount < 1) {
            SessionQueueItem(
                uid = (nextUid++).toLong(),
                question = TrainingSessionBuilder.buildRetryQuestion(item.question, pool),
                isRetry = true,
                retryCount = item.retryCount + 1
            )
        } else null

        moveNext(retryItem)
    }

    // Auto-speak on question entry
    LaunchedEffect(currentItem?.uid, autoSpeak, finished) {
        if (finished || currentItem == null) return@LaunchedEffect
        val q = currentItem.question
        val shouldSpeak = when (q) {
            is TrainingQuestion.Listening -> true
            is TrainingQuestion.Flashcard -> !q.showRussianFirst && autoSpeak
            is TrainingQuestion.Quiz -> q.isEnPrompt && autoSpeak
            else -> false
        }
        if (shouldSpeak) {
            val text = when (q) {
                is TrainingQuestion.Listening -> q.audioText
                is TrainingQuestion.Flashcard -> q.item.entry.originalText
                is TrainingQuestion.Quiz -> q.item.entry.originalText
                else -> ""
            }
            if (text.isNotBlank()) {
                delay(220L)
                onSpeak(text, false)
            }
        }
    }

    // Auto-advance timer on exact correct answer
    LaunchedEffect(autoAdvancing, pendingFeedback) {
        if (autoAdvancing && pendingFeedback?.matchResult == AnswerMatchResult.EXACT && currentItem != null) {
            delay(850L)
            completeExercise(currentItem, ReviewGrade.GOOD, WordSessionStatus.CORRECT, xpBonus = 12)
        }
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            containerColor = Color(0xFF161C24),
            title = { Text("Выйти из тренировки?", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    "Прогресс по уже пройденным словам сохранится.",
                    color = Color(0xFFCBD5E1)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showExitConfirm = false
                    onClose()
                }) {
                    Text("Выйти", color = EngTapError, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirm = false }) {
                    Text("Продолжить", color = EngTapPrimary, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    editingEntry?.let { entry ->
        EditEntryInSessionDialog(
            entry = entry,
            onDismiss = { editingEntry = null },
            onSave = { newOrig, newTrans, newCtx ->
                onEditEntry(entry, newOrig, newTrans, newCtx)
                editingEntry = null
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EngTapBgDark)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        // Top header bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (!finished && (currentIndex > 0 || answeredPrimaryCount > 0)) {
                        showExitConfirm = true
                    } else {
                        onClose()
                    }
                },
                modifier = Modifier.size(38.dp)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = Color(0xFF94A3B8))
            }
            Spacer(Modifier.width(4.dp))
            SessionProgressStepper(
                total = queue.size,
                currentIndex = currentIndex,
                finished = finished,
                retryStartIndex = initialQuestions.size,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(6.dp))

            if (combo >= 2 && !finished) {
                Surface(shape = RoundedCornerShape(10.dp), color = EngTapError.copy(alpha = 0.16f)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = EngTapError,
                            modifier = Modifier.size(14.dp)
                        )
                        Text("${combo}x", color = EngTapError, fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp)
                    }
                }
                Spacer(Modifier.width(4.dp))
            }

            Surface(shape = RoundedCornerShape(10.dp), color = EngTapAmber.copy(alpha = 0.16f)) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Bolt, null, tint = EngTapAmber, modifier = Modifier.size(14.dp))
                    Text("$xpEarned", color = EngTapAmber, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                }
            }

            if (!finished) {
                IconButton(
                    onClick = { onToggleAutoSpeak(!autoSpeak) },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (autoSpeak) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = "Авто-озвучка",
                        tint = if (autoSpeak) EngTapSecondary else Color(0xFF64748B),
                        modifier = Modifier.size(20.dp)
                    )
                }
                Box {
                    IconButton(
                        onClick = { showOverflowMenu = true },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            contentDescription = "Действия",
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    val currentEntry = findCurrentEntry(currentItem?.question)
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                        containerColor = Color(0xFF1A222D)
                    ) {
                        if (currentEntry != null) {
                            DropdownMenuItem(
                                text = { Text("Уже знаю (в архив на 30 д)") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.CheckCircle, null, tint = EngTapPrimary)
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    recordOutcome(
                                        entry = currentEntry,
                                        grade = ReviewGrade.EASY,
                                        status = WordSessionStatus.MASTERED,
                                        isRetry = currentItem?.isRetry == true,
                                        overrideMastered = true
                                    )
                                    xpEarned += 5
                                    moveNext()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Поправить перевод") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Edit, null, tint = EngTapSecondary)
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    editingEntry = currentEntry
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Пропустить") },
                            leadingIcon = {
                                Icon(Icons.Rounded.SkipNext, null, tint = Color(0xFF94A3B8))
                            },
                            onClick = {
                                showOverflowMenu = false
                                moveNext()
                            }
                        )
                    }
                }
            }
        }

        if (finished || currentItem == null) {
            val summaryItems = wordOutcomes.values.toList()
            val missedIds = summaryItems.filter { it.status == WordSessionStatus.MISSED }.map { it.entryId }
            val totalChecked = answeredPrimaryCount.coerceAtLeast(1)
            val accuracy = if (answeredPrimaryCount == 0) 100 else ((firstTryCorrectCount * 100) / totalChecked).coerceIn(0, 100)

            TrainingSummaryView(
                sessionTitle = sessionTitle,
                xpEarned = xpEarned,
                accuracy = accuracy,
                wordsCount = summaryItems.size,
                bestCombo = bestCombo,
                summaryItems = summaryItems,
                missedIds = missedIds,
                onSpeak = { onSpeak(it, false) },
                onPracticeMissed = { onPracticeMissed(xpEarned, missedIds) },
                onRestartRound = { onRestartRound(xpEarned) },
                onFinish = { onSessionFinished(xpEarned) }
            )
            return@Column
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "${currentIndex + 1} из ${queue.size} • $sessionTitle",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF94A3B8)
            )
            if (currentItem.isRetry) {
                EngTapBadge(text = "Работа над ошибками", color = EngTapAmber)
            }
        }
        Spacer(Modifier.height(10.dp))

        Box(modifier = Modifier.weight(1f)) {
            AnimatedContent(
                targetState = currentItem.uid,
                transitionSpec = {
                    (fadeIn(tween(190, easing = FastOutSlowInEasing)) +
                        slideInHorizontally(tween(190, easing = FastOutSlowInEasing)) { it / 12 }) togetherWith
                        (fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                            slideOutHorizontally(tween(140, easing = FastOutSlowInEasing)) { -it / 12 })
                },
                label = "training_question_transition",
                modifier = Modifier.fillMaxSize()
            ) { targetUid ->
                val item = queue.firstOrNull { it.uid == targetUid } ?: return@AnimatedContent
                val feedback = pendingFeedback
                val isAnswered = feedback != null
                when (val q = item.question) {
                    is TrainingQuestion.Flashcard -> SwipeFlashcardView(
                        question = q,
                        onSpeak = onSpeak,
                        onGrade = { grade ->
                            val status = when (grade) {
                                ReviewGrade.AGAIN -> WordSessionStatus.MISSED
                                ReviewGrade.HARD -> WordSessionStatus.TYPO
                                ReviewGrade.GOOD, ReviewGrade.EASY -> WordSessionStatus.CORRECT
                            }
                            completeExercise(item, grade, status, xpBonus = 10)
                        }
                    )

                    is TrainingQuestion.Quiz -> QuizQuestionView(
                        question = q,
                        answered = isAnswered,
                        onSpeak = onSpeak,
                        onSubmit = { event ->
                            pendingFeedback = event
                            if (event.matchResult == AnswerMatchResult.EXACT) {
                                autoAdvancing = true
                            }
                        }
                    )

                    is TrainingQuestion.Listening -> ListeningQuestionView(
                        question = q,
                        answered = isAnswered,
                        onSpeak = onSpeak,
                        onSubmit = { event ->
                            pendingFeedback = event
                            if (event.matchResult == AnswerMatchResult.EXACT) {
                                autoAdvancing = true
                            }
                        }
                    )

                    is TrainingQuestion.WordBuilder -> WordBuilderQuestionView(
                        question = q,
                        answered = isAnswered,
                        isCorrectResult = feedback?.matchResult == AnswerMatchResult.EXACT,
                        onSpeak = onSpeak,
                        onSubmit = { event ->
                            pendingFeedback = event
                            if (event.matchResult == AnswerMatchResult.EXACT) {
                                autoAdvancing = true
                            }
                        }
                    )

                    is TrainingQuestion.MatchingRound -> MatchingRoundView(
                        round = q,
                        onSpeak = onSpeak,
                        onPairResolved = { entryId, hadMistake ->
                            val entry = pool.firstOrNull { it.entry.id == entryId }?.entry ?: return@MatchingRoundView
                            recordOutcome(
                                entry = entry,
                                grade = if (hadMistake) ReviewGrade.HARD else ReviewGrade.GOOD,
                                status = if (hadMistake) WordSessionStatus.TYPO else WordSessionStatus.CORRECT,
                                isRetry = item.isRetry
                            )
                        },
                        onComplete = { mistakes ->
                            if (!item.isRetry) answeredPrimaryCount++
                            if (mistakes == 0) {
                                if (!item.isRetry) firstTryCorrectCount++
                                combo++
                                if (combo > bestCombo) bestCombo = combo
                            } else {
                                combo = 0
                            }
                            xpEarned += if (mistakes == 0) 25 else 15
                            moveNext()
                        }
                    )

                    is TrainingQuestion.Typing -> TypingQuestionView(
                        question = q,
                        answered = isAnswered,
                        onSpeak = onSpeak,
                        onSubmit = { event ->
                            pendingFeedback = event
                            if (event.matchResult == AnswerMatchResult.EXACT) {
                                autoAdvancing = true
                            }
                        }
                    )
                }
            }
        }

        // Smart pacing feedback bar / detailed error sheet
        val activeFeedback = pendingFeedback
        AnimatedVisibility(
            visible = activeFeedback != null,
            enter = fadeIn(tween(180)) + expandVertically(tween(220, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(120))
        ) {
            if (activeFeedback != null) {
                when (activeFeedback.matchResult) {
                    AnswerMatchResult.EXACT -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF143524),
                            border = BorderStroke(1.5.dp, EngTapPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 4.dp)
                                .clickable {
                                    completeExercise(currentItem, ReviewGrade.GOOD, WordSessionStatus.CORRECT, xpBonus = 12)
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.CheckCircle, null, tint = EngTapPrimary)
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = if (currentItem.isRetry) "Исправлено! +5 XP" else "Верно! +12 XP",
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF86EFAC),
                                        fontSize = 15.sp
                                    )
                                }
                                Text(
                                    text = "Дальше →",
                                    fontSize = 12.sp,
                                    color = EngTapPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    AnswerMatchResult.TYPO -> {
                        ExerciseFeedbackSheet(
                            event = activeFeedback,
                            isTypo = true,
                            aiText = null,
                            aiLoading = false,
                            aiError = null,
                            onSpeak = { onSpeak(activeFeedback.correctAnswer, false) },
                            onAskAi = null,
                            onOverrideAccept = null,
                            onContinue = {
                                completeExercise(currentItem, ReviewGrade.HARD, WordSessionStatus.TYPO, xpBonus = 8)
                            }
                        )
                    }

                    AnswerMatchResult.WRONG -> {
                        ExerciseFeedbackSheet(
                            event = activeFeedback,
                            isTypo = false,
                            aiText = aiExplanationText,
                            aiLoading = aiExplanationLoading,
                            aiError = aiExplanationError,
                            onSpeak = { onSpeak(activeFeedback.correctAnswer, false) },
                            onAskAi = {
                                if (!aiExplanationLoading) {
                                    scope.launch {
                                        aiExplanationLoading = true
                                        aiExplanationError = null
                                        onExplainMistake(
                                            activeFeedback.promptText,
                                            activeFeedback.userAnswer,
                                            activeFeedback.correctAnswer,
                                            activeFeedback.contextSentence
                                        ).onSuccess { reply ->
                                            aiExplanationText = reply
                                        }.onFailure { err ->
                                            aiExplanationError = err.message ?: "Gemini Nano недоступен"
                                        }
                                        aiExplanationLoading = false
                                    }
                                }
                            },
                            onOverrideAccept = if (activeFeedback.allowOverrideAccept) {
                                {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    completeExercise(currentItem, ReviewGrade.GOOD, WordSessionStatus.CORRECT, xpBonus = 10)
                                }
                            } else null,
                            onContinue = {
                                completeExercise(currentItem, ReviewGrade.AGAIN, WordSessionStatus.MISSED, xpBonus = 0)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseFeedbackSheet(
    event: ExerciseAnswerEvent,
    isTypo: Boolean,
    aiText: String?,
    aiLoading: Boolean,
    aiError: String?,
    onSpeak: () -> Unit,
    onAskAi: (() -> Unit)?,
    onOverrideAccept: (() -> Unit)?,
    onContinue: () -> Unit
) {
    val accent = if (isTypo) EngTapAmber else EngTapError
    val bg = if (isTypo) Color(0xFF282012) else Color(0xFF2C161A)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = bg,
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isTypo) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isTypo) "Почти идеально — опечатка!" else "Правильный ответ:",
                        fontWeight = FontWeight.ExtraBold,
                        color = accent,
                        fontSize = 14.sp
                    )
                }
                RoundSpeakButton(onClick = onSpeak)
            }

            Text(
                text = event.correctAnswer,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )

            if (!event.contextSentence.isNullOrBlank()) {
                Text(
                    text = "«${event.contextSentence}»",
                    fontSize = 12.5.sp,
                    fontStyle = FontStyle.Italic,
                    color = Color(0xFFCBD5E1),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!event.aiExplanation.isNullOrBlank()) {
                Text(
                    text = "✨ ${event.aiExplanation}",
                    fontSize = 12.sp,
                    color = Color(0xFFDDD6FE),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (aiLoading) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = EngTapTertiary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Gemini Nano разбирает ошибку…", fontSize = 12.sp, color = EngTapTertiary)
                }
            } else if (!aiText.isNullOrBlank()) {
                Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFF241C3B)) {
                    Text(
                        text = "🤖 $aiText",
                        fontSize = 12.sp,
                        color = Color(0xFFEDE9FE),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            } else if (!aiError.isNullOrBlank()) {
                Text(
                    text = aiError,
                    fontSize = 11.5.sp,
                    color = Color(0xFF94A3B8)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onAskAi != null && aiText == null && !aiLoading) {
                    TextButton(onClick = onAskAi) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = EngTapTertiary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Объяснить с ИИ", color = EngTapTertiary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (onOverrideAccept != null) {
                    TextButton(onClick = onOverrideAccept) {
                        Text("Засчитать", color = EngTapPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            TactileButton(
                text = if (isTypo) "ДАЛЬШЕ" else "ПОНЯТНО, ДАЛЬШЕ",
                containerColor = accent,
                contentColor = if (isTypo) Color(0xFF2D1900) else Color(0xFF2A0A0D),
                modifier = Modifier.fillMaxWidth(),
                height = 46.dp,
                onClick = onContinue
            )
        }
    }
}

@Composable
private fun TrainingSummaryView(
    sessionTitle: String,
    xpEarned: Int,
    accuracy: Int,
    wordsCount: Int,
    bestCombo: Int,
    summaryItems: List<WordSessionSummaryItem>,
    missedIds: List<Long>,
    onSpeak: (String) -> Unit,
    onPracticeMissed: () -> Unit,
    onRestartRound: () -> Unit,
    onFinish: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 8.dp)
    ) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AiSparkOrb(size = 96.dp, mood = SparkMood.CELEBRATE)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Тренировка завершена!",
                        style = MaterialTheme.typography.headlineSmall,
                        color = EngTapPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = sessionTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF94A3B8)
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SummaryStatCard("НАГРАДА", "+$xpEarned", EngTapAmber, Modifier.weight(1f))
                        SummaryStatCard("ТОЧНОСТЬ", "$accuracy%", EngTapPrimary, Modifier.weight(1f))
                        SummaryStatCard("СЛОВ", "$wordsCount", EngTapSecondary, Modifier.weight(1f))
                        if (bestCombo >= 2) {
                            SummaryStatCard("СЕРИЯ", "${bestCombo}x", EngTapTertiary, Modifier.weight(1f))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }

            if (summaryItems.isNotEmpty()) {
                item {
                    Text(
                        text = "Разбор слов",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                items(summaryItems, key = { it.entryId }) { item ->
                    TactileCard(
                        containerColor = Color(0xFF151C25),
                        borderColor = item.status.color.copy(alpha = 0.28f),
                        lipHeight = 2.dp,
                        cornerRadius = 16.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = item.originalText,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    EngTapBadge(text = item.status.labelRu, color = item.status.color)
                                }
                                Text(
                                    text = item.translation,
                                    fontSize = 12.5.sp,
                                    color = Color(0xFFCBD5E1),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MasteryBar(masteryLevel = item.masteryLevel, activeColor = item.status.color)
                                    Text(
                                        text = item.nextReviewLabel,
                                        fontSize = 11.sp,
                                        color = Color(0xFF94A3B8)
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            RoundSpeakButton { onSpeak(item.originalText) }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(6.dp)) }
        }

        Column(
            modifier = Modifier.padding(top = 8.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (missedIds.isNotEmpty()) {
                TactileButton(
                    text = "ПОВТОРИТЬ ОШИБКИ (${missedIds.size})",
                    leadingIcon = Icons.Rounded.Replay,
                    containerColor = EngTapAmber,
                    contentColor = Color(0xFF2D1900),
                    modifier = Modifier.fillMaxWidth(),
                    height = 48.dp,
                    onClick = onPracticeMissed
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TactileButton(
                    text = "ЕЩЁ РАУНД",
                    containerColor = Color(0xFF1F2732),
                    lipColor = Color(0xFF12171E),
                    contentColor = EngTapSecondary,
                    modifier = Modifier.weight(1f),
                    height = 48.dp,
                    onClick = onRestartRound
                )
                TactileButton(
                    text = "ГОТОВО",
                    modifier = Modifier.weight(1f),
                    height = 48.dp,
                    onClick = onFinish
                )
            }
        }
    }
}

@Composable
private fun SummaryStatCard(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    TactileCard(
        modifier = modifier,
        borderColor = color.copy(alpha = 0.45f),
        lipHeight = 2.dp,
        cornerRadius = 15.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(value, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1)
        }
    }
}

@Composable
private fun EditEntryInSessionDialog(
    entry: VocabEntryEntity,
    onDismiss: () -> Unit,
    onSave: (String, String, String?) -> Unit
) {
    var original by remember(entry) { mutableStateOf(entry.originalText) }
    var translation by remember(entry) { mutableStateOf(entry.translation) }
    var context by remember(entry) { mutableStateOf(entry.contextSentence.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF161C24),
        title = { Text("Поправить карточку", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = original,
                    onValueChange = { original = it },
                    label = { Text("Слово / фраза (EN)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = translation,
                    onValueChange = { translation = it },
                    label = { Text("Перевод (RU)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = context,
                    onValueChange = { context = it },
                    label = { Text("Контекст (необязательно)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = original.isNotBlank() && translation.isNotBlank(),
                onClick = { onSave(original, translation, context) }
            ) {
                Text("Сохранить", color = EngTapPrimary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = Color(0xFF94A3B8))
            }
        }
    )
}

@Composable
private fun SessionProgressStepper(
    total: Int,
    currentIndex: Int,
    finished: Boolean,
    retryStartIndex: Int,
    modifier: Modifier = Modifier
) {
    if (total in 1..16) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (i in 0 until total) {
                val isRetrySeg = i >= retryStartIndex
                val color by animateColorAsState(
                    targetValue = when {
                        finished || i < currentIndex -> if (isRetrySeg) EngTapAmber else EngTapPrimary
                        i == currentIndex -> if (isRetrySeg) EngTapAmber.copy(alpha = 0.7f) else EngTapSecondary
                        else -> if (isRetrySeg) Color(0xFF3A2D18) else Color(0xFF1F2732)
                    },
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    label = "stepper_seg_$i"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(color)
                )
            }
        }
    } else {
        val ratio = if (finished) 1f else (currentIndex.toFloat() / total.coerceAtLeast(1).toFloat())
        Box(
            modifier = modifier
                .height(8.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Color(0xFF1F2732))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(ratio.coerceIn(0.05f, 1f))
                    .height(8.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(EngTapPrimary)
            )
        }
    }
}
