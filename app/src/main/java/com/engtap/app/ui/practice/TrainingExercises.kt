package com.engtap.app.ui.practice

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.engtap.app.core.training.AnswerMatchResult
import com.engtap.app.core.training.ReviewGrade
import com.engtap.app.core.training.SrsScheduler
import com.engtap.app.core.training.TrainingQuestion
import com.engtap.app.core.training.TrainingSessionBuilder
import com.engtap.app.ui.components.TactileButton
import com.engtap.app.ui.components.TactileCard
import com.engtap.app.ui.components.darken
import com.engtap.app.ui.components.parseCategoryColor
import com.engtap.app.ui.theme.EngTapAmber
import com.engtap.app.ui.theme.EngTapError
import com.engtap.app.ui.theme.EngTapPrimary
import com.engtap.app.ui.theme.EngTapSecondary
import com.engtap.app.ui.theme.EngTapSurfaceDark
import com.engtap.app.ui.theme.EngTapTertiary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Result payload emitted by exercises to the session feedback controller.
 */
data class ExerciseAnswerEvent(
    val matchResult: AnswerMatchResult,
    val userAnswer: String,
    val correctAnswer: String,
    val promptText: String,
    val contextSentence: String?,
    val aiExplanation: String?,
    val examples: List<String> = emptyList(),
    val allowOverrideAccept: Boolean = false
)

@Composable
fun SwipeFlashcardView(
    question: TrainingQuestion.Flashcard,
    onSpeak: (String, Boolean) -> Unit,
    onGrade: (ReviewGrade) -> Unit
) {
    var flipped by remember(question) { mutableStateOf(false) }
    val dragX = remember(question) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 120.dp.toPx() }
    val maxDragVisualPx = with(density) { 140.dp.toPx() }

    val flipAngle by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "flashcard_flip_3d"
    )

    val accent = parseCategoryColor(question.item.category.colorHex, EngTapPrimary)
    val intervals = remember(question.item.entry) {
        SrsScheduler.previewIntervals(question.item.entry)
    }

    val knowAlpha = (dragX.value / maxDragVisualPx).coerceIn(0f, 1f)
    val repeatAlpha = (-dragX.value / maxDragVisualPx).coerceIn(0f, 1f)
    val rotationZVal = (dragX.value / with(density) { 20.dp.toPx() }).coerceIn(-11f, 11f)

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = if (flipped) "Насколько легко вспомнилось?" else "Вспомни перевод",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = if (flipped) "Выбери оценку или свайпни карточку" else "Нажми на карточку, чтобы перевернуть",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF94A3B8)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(dragX.value.roundToInt(), 0) }
                    .graphicsLayer {
                        rotationZ = rotationZVal
                        rotationY = flipAngle
                        cameraDistance = 12f * density.density
                    }
                    .pointerInput(question) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                when {
                                    dragX.value > swipeThresholdPx -> scope.launch {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        dragX.animateTo(1100f, tween(160, easing = FastOutSlowInEasing))
                                        onGrade(ReviewGrade.GOOD)
                                    }

                                    dragX.value < -swipeThresholdPx -> scope.launch {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        dragX.animateTo(-1100f, tween(160, easing = FastOutSlowInEasing))
                                        onGrade(ReviewGrade.AGAIN)
                                    }

                                    else -> scope.launch {
                                        dragX.animateTo(
                                            0f,
                                            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    dragX.animateTo(
                                        0f,
                                        spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
                                    )
                                }
                            },
                            onHorizontalDrag = { _, delta ->
                                scope.launch { dragX.snapTo(dragX.value + delta) }
                            }
                        )
                    }
            ) {
                val showBack = flipAngle > 90f
                val showRu = if (question.showRussianFirst) !showBack else showBack

                Box(
                    modifier = Modifier.graphicsLayer {
                        if (showBack) rotationY = 180f
                    }
                ) {
                    TactileCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = if (showBack) Color(0xFF131F1B) else EngTapSurfaceDark,
                        borderColor = when {
                            knowAlpha > 0.25f -> EngTapPrimary
                            repeatAlpha > 0.25f -> EngTapError
                            showBack -> accent
                            else -> Color(0xFF2E3846)
                        },
                        lipColor = if (showBack) Color(0xFF0B1411) else Color(0xFF0A0E13),
                        lipHeight = 5.dp,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val willFlipToBack = !flipped
                            flipped = willFlipToBack
                            if (willFlipToBack && question.showRussianFirst) {
                                onSpeak(question.item.entry.originalText, false)
                            }
                        }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 270.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = accent.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "${question.item.category.iconEmoji} ${question.item.category.name}",
                                        fontSize = 12.sp,
                                        color = accent,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                                RoundSpeakButton { onSpeak(question.item.entry.originalText, false) }
                            }

                            Spacer(Modifier.height(24.dp))

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (showRu) question.item.entry.translation else question.item.entry.originalText,
                                    fontSize = 26.sp,
                                    lineHeight = 33.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = TextAlign.Center,
                                    color = if (showBack) EngTapPrimary else Color.White
                                )

                                if (showBack) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = if (showRu) question.item.entry.originalText else question.item.entry.translation,
                                        fontSize = 15.sp,
                                        color = Color(0xFF94A3B8),
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                if (!showRu && !showBack && !question.item.entry.contextSentence.isNullOrBlank()) {
                                    Spacer(Modifier.height(14.dp))
                                    Text(
                                        text = "«${question.item.entry.contextSentence}»",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                        color = Color(0xFF94A3B8),
                                        textAlign = TextAlign.Center,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (showBack) {
                                    if (!question.item.entry.contextSentence.isNullOrBlank()) {
                                        Spacer(Modifier.height(14.dp))
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color(0xFF192430),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "«${question.item.entry.contextSentence}»",
                                                style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                                color = Color(0xFFCBD5E1),
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                            )
                                        }
                                    }
                                    if (!question.item.entry.aiExplanation.isNullOrBlank()) {
                                        Spacer(Modifier.height(10.dp))
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = Color(0xFF241C3B),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "✨ ${question.item.entry.aiExplanation}",
                                                fontSize = 12.sp,
                                                lineHeight = 16.sp,
                                                color = Color(0xFFDDD6FE),
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                            )
                                        }
                                    }
                                    if (question.examples.isNotEmpty()) {
                                        Spacer(Modifier.height(10.dp))
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            question.examples.forEach { ex ->
                                                Text(
                                                    text = "• $ex",
                                                    fontSize = 12.sp,
                                                    color = Color(0xFF94A3B8),
                                                    textAlign = TextAlign.Start
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(24.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "← Снова",
                                    fontSize = 12.sp,
                                    color = EngTapError.copy(alpha = 0.35f + repeatAlpha * 0.65f),
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Хорошо →",
                                    fontSize = 12.sp,
                                    color = EngTapPrimary.copy(alpha = 0.35f + knowAlpha * 0.65f),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!flipped) {
            TactileButton(
                text = "ПОКАЗАТЬ ПЕРЕВОД",
                leadingIcon = Icons.Rounded.Visibility,
                containerColor = EngTapSecondary,
                contentColor = Color(0xFF082F49),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                height = 52.dp,
                onClick = {
                    flipped = true
                    if (question.showRussianFirst) {
                        onSpeak(question.item.entry.originalText, false)
                    }
                }
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SrsGradeButton(
                    grade = ReviewGrade.AGAIN,
                    intervalLabel = intervals[ReviewGrade.AGAIN] ?: "10 мин",
                    color = EngTapError,
                    containerBg = Color(0xFF33191D),
                    modifier = Modifier.weight(1f),
                    onClick = { onGrade(ReviewGrade.AGAIN) }
                )
                SrsGradeButton(
                    grade = ReviewGrade.HARD,
                    intervalLabel = intervals[ReviewGrade.HARD] ?: "12 ч",
                    color = EngTapAmber,
                    containerBg = Color(0xFF2D2315),
                    modifier = Modifier.weight(1f),
                    onClick = { onGrade(ReviewGrade.HARD) }
                )
                SrsGradeButton(
                    grade = ReviewGrade.GOOD,
                    intervalLabel = intervals[ReviewGrade.GOOD] ?: "1 д",
                    color = EngTapPrimary,
                    containerBg = Color(0xFF143123),
                    modifier = Modifier.weight(1f),
                    onClick = { onGrade(ReviewGrade.GOOD) }
                )
                SrsGradeButton(
                    grade = ReviewGrade.EASY,
                    intervalLabel = intervals[ReviewGrade.EASY] ?: "4 д",
                    color = EngTapSecondary,
                    containerBg = Color(0xFF142D3D),
                    modifier = Modifier.weight(1f),
                    onClick = { onGrade(ReviewGrade.EASY) }
                )
            }
        }
    }
}

@Composable
private fun SrsGradeButton(
    grade: ReviewGrade,
    intervalLabel: String,
    color: Color,
    containerBg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    TactileCard(
        modifier = modifier,
        containerColor = containerBg,
        borderColor = color.copy(alpha = 0.55f),
        lipColor = containerBg.darken(0.55f),
        cornerRadius = 14.dp,
        lipHeight = 3.dp,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = grade.labelRu,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = color,
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = intervalLabel,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = color.copy(alpha = 0.8f),
                maxLines = 1
            )
        }
    }
}

@Composable
fun QuizQuestionView(
    question: TrainingQuestion.Quiz,
    answered: Boolean,
    onSpeak: (String, Boolean) -> Unit,
    onSubmit: (ExerciseAnswerEvent) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var chosen by remember(question) { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            text = if (question.isEnPrompt) "Выбери перевод" else "Как это будет по-английски?",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(14.dp))

        TactileCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = EngTapSecondary.copy(alpha = 0.45f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (question.isEnPrompt) {
                        RoundSpeakButton { onSpeak(question.item.entry.originalText, false) }
                        Spacer(Modifier.width(14.dp))
                    }
                    Text(
                        text = question.promptText,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (!question.contextWithBlank.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    HighlightedClozeText(
                        text = question.contextWithBlank,
                        highlightColor = EngTapSecondary
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            question.options.forEach { option ->
                val isThisChosen = chosen == option
                val isThisRight = option == question.correctAnswer
                val bg = when {
                    answered && isThisRight -> Color(0xFF143524)
                    answered && isThisChosen && !isThisRight -> Color(0xFF3A1A1E)
                    else -> EngTapSurfaceDark
                }
                val border = when {
                    answered && isThisRight -> EngTapPrimary
                    answered && isThisChosen && !isThisRight -> EngTapError
                    else -> Color(0xFF2E3846)
                }
                val textColor = when {
                    answered && isThisRight -> Color(0xFF86EFAC)
                    answered && isThisChosen && !isThisRight -> EngTapError
                    else -> Color(0xFFF1F5F9)
                }

                TactileCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = bg,
                    borderColor = border,
                    lipColor = bg.darken(0.58f),
                    onClick = if (!answered) {
                        {
                            chosen = option
                            val correct = option == question.correctAnswer
                            if (correct) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (!question.isEnPrompt) {
                                    onSpeak(question.item.entry.originalText, false)
                                }
                            } else {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            onSubmit(
                                ExerciseAnswerEvent(
                                    matchResult = if (correct) AnswerMatchResult.EXACT else AnswerMatchResult.WRONG,
                                    userAnswer = option,
                                    correctAnswer = question.correctAnswer,
                                    promptText = question.promptText,
                                    contextSentence = question.fullContext ?: question.item.entry.contextSentence,
                                    aiExplanation = question.item.entry.aiExplanation,
                                    examples = TrainingSessionBuilder.parseAiExamples(question.item.entry.aiExamplesJson)
                                )
                            )
                        }
                    } else null
                ) {
                    Text(
                        text = option,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun ListeningQuestionView(
    question: TrainingQuestion.Listening,
    answered: Boolean,
    onSpeak: (String, Boolean) -> Unit,
    onSubmit: (ExerciseAnswerEvent) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var chosen by remember(question) { mutableStateOf<String?>(null) }
    var input by remember(question) { mutableStateOf("") }

    val pulseTransition = rememberInfiniteTransition(label = "listen_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.09f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "listen_scale"
    )

    fun submitTyping() {
        if (answered || input.isBlank()) return
        val result = TrainingSessionBuilder.evaluateTypingAnswer(input, question.correctAnswer)
        if (result == AnswerMatchResult.EXACT) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        onSubmit(
            ExerciseAnswerEvent(
                matchResult = result,
                userAnswer = input.trim(),
                correctAnswer = question.correctAnswer,
                promptText = "Аудирование: ${question.audioText}",
                contextSentence = question.item.entry.contextSentence,
                aiExplanation = question.item.entry.aiExplanation,
                examples = TrainingSessionBuilder.parseAiExamples(question.item.entry.aiExamplesJson),
                allowOverrideAccept = result == AnswerMatchResult.WRONG
            )
        )
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(
                text = if (question.isTypingVariant) "Напиши то, что слышишь" else "Послушай и выбери ответ",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(14.dp))

            TactileCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = Color(0xFF131B26),
                borderColor = EngTapTertiary.copy(alpha = 0.45f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 22.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .graphicsLayer {
                                    scaleX = pulseScale
                                    scaleY = pulseScale
                                }
                                .clip(CircleShape)
                                .background(EngTapTertiary.copy(alpha = 0.14f))
                        )
                        Box(
                            modifier = Modifier
                                .size(74.dp)
                                .clip(CircleShape)
                                .background(EngTapTertiary.copy(alpha = 0.25f))
                                .border(2.dp, EngTapTertiary.copy(alpha = 0.7f), CircleShape)
                                .clickable { onSpeak(question.audioText, false) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = "Послушать 1x",
                                tint = EngTapTertiary,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EngTapSecondary.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, EngTapSecondary.copy(alpha = 0.45f)),
                            modifier = Modifier.clickable { onSpeak(question.audioText, false) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = null,
                                    tint = EngTapSecondary,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("1x", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = EngTapSecondary)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EngTapAmber.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, EngTapAmber.copy(alpha = 0.45f)),
                            modifier = Modifier.clickable { onSpeak(question.audioText, true) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.SlowMotionVideo,
                                    contentDescription = null,
                                    tint = EngTapAmber,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("0.7x Медленно", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = EngTapAmber)
                            }
                        }
                    }

                    if (answered) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = question.audioText,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            if (question.isTypingVariant) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { if (!answered) input = it },
                    enabled = !answered,
                    label = { Text("Услышанное слово или фраза") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitTyping() }),
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    question.options.forEach { option ->
                        val isThisChosen = chosen == option
                        val isThisRight = option == question.correctAnswer
                        val bg = when {
                            answered && isThisRight -> Color(0xFF143524)
                            answered && isThisChosen && !isThisRight -> Color(0xFF3A1A1E)
                            else -> EngTapSurfaceDark
                        }
                        val border = when {
                            answered && isThisRight -> EngTapPrimary
                            answered && isThisChosen && !isThisRight -> EngTapError
                            else -> Color(0xFF2E3846)
                        }
                        val textColor = when {
                            answered && isThisRight -> Color(0xFF86EFAC)
                            answered && isThisChosen && !isThisRight -> EngTapError
                            else -> Color(0xFFF1F5F9)
                        }

                        TactileCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = bg,
                            borderColor = border,
                            lipColor = bg.darken(0.58f),
                            onClick = if (!answered) {
                                {
                                    chosen = option
                                    val correct = option == question.correctAnswer
                                    if (correct) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } else {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    onSubmit(
                                        ExerciseAnswerEvent(
                                            matchResult = if (correct) AnswerMatchResult.EXACT else AnswerMatchResult.WRONG,
                                            userAnswer = option,
                                            correctAnswer = question.correctAnswer,
                                            promptText = "Аудирование: ${question.audioText}",
                                            contextSentence = question.item.entry.contextSentence,
                                            aiExplanation = question.item.entry.aiExplanation,
                                            examples = TrainingSessionBuilder.parseAiExamples(question.item.entry.aiExamplesJson)
                                        )
                                    )
                                }
                            } else null
                        ) {
                            Text(
                                text = option,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = textColor,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        if (question.isTypingVariant && !answered) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            ) {
                TactileButton(
                    text = "Буква",
                    leadingIcon = Icons.Rounded.Lightbulb,
                    containerColor = Color(0xFF28313D),
                    lipColor = Color(0xFF161C24),
                    contentColor = EngTapAmber,
                    modifier = Modifier.weight(0.85f),
                    onClick = {
                        input = revealNextMatchingLetter(input, question.correctAnswer)
                    }
                )
                TactileButton(
                    text = "ПРОВЕРИТЬ",
                    enabled = input.isNotBlank(),
                    modifier = Modifier.weight(1.25f),
                    onClick = { submitTyping() }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordBuilderQuestionView(
    question: TrainingQuestion.WordBuilder,
    answered: Boolean,
    isCorrectResult: Boolean,
    onSpeak: (String, Boolean) -> Unit,
    onSubmit: (ExerciseAnswerEvent) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val selectedIndices = remember(question) { mutableStateListOf<Int>() }

    val builtString = selectedIndices.joinToString(if (question.isLetterMode) "" else " ") {
        question.shuffledTiles[it]
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(
                text = if (question.isLetterMode) "Собери слово из букв" else "Собери фразу из слов",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(12.dp))

            TactileCard(modifier = Modifier.fillMaxWidth(), borderColor = EngTapSecondary.copy(alpha = 0.4f)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RoundSpeakButton { onSpeak(question.item.entry.originalText, false) }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = question.promptText,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Flexible answer slot that grows cleanly instead of clipping
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF10151C),
                border = BorderStroke(
                    1.5.dp,
                    when {
                        answered && isCorrectResult -> EngTapPrimary
                        answered && !isCorrectResult -> EngTapError
                        else -> Color(0xFF283342)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 96.dp)
            ) {
                Box(modifier = Modifier.padding(12.dp)) {
                    if (selectedIndices.isEmpty()) {
                        Text(
                            text = "Нажимай на плитки ниже…",
                            color = Color(0xFF64748B),
                            fontSize = 14.sp,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    } else {
                        Column {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(if (question.isLetterMode) 5.dp else 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                selectedIndices.forEach { tileIdx ->
                                    TileChip(
                                        label = question.shuffledTiles[tileIdx],
                                        color = if (answered && !isCorrectResult) Color(0xFF3A1A1E) else Color(0xFF1F3B2F),
                                        textColor = if (answered && !isCorrectResult) EngTapError else Color(0xFF86EFAC),
                                        onClick = {
                                            if (!answered) selectedIndices.remove(tileIdx)
                                        }
                                    )
                                }
                            }
                            if (!answered) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    IconButton(
                                        onClick = { selectedIndices.removeLastOrNull() },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Backspace,
                                            contentDescription = "Убрать последнюю",
                                            tint = Color(0xFF94A3B8),
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { selectedIndices.clear() },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Clear,
                                            contentDescription = "Очистить всё",
                                            tint = Color(0xFF94A3B8),
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Tile bank
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(if (question.isLetterMode) 6.dp else 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                question.shuffledTiles.forEachIndexed { idx, token ->
                    val used = idx in selectedIndices
                    TileChip(
                        label = token,
                        color = if (used) Color(0xFF141920) else Color(0xFF1F2732),
                        textColor = if (used) Color(0xFF334155) else Color.White,
                        onClick = {
                            if (!answered && !used) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedIndices.add(idx)
                            }
                        }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (!answered) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            ) {
                TactileButton(
                    text = "Подсказка",
                    leadingIcon = Icons.Rounded.Lightbulb,
                    containerColor = Color(0xFF28313D),
                    lipColor = Color(0xFF161C24),
                    contentColor = EngTapAmber,
                    modifier = Modifier.weight(0.9f),
                    onClick = {
                        // Trim any wrong suffix before placing the next correct tile
                        var matchPrefix = 0
                        while (
                            matchPrefix < selectedIndices.size &&
                            matchPrefix < question.targetTokens.size &&
                            question.shuffledTiles[selectedIndices[matchPrefix]]
                                .equals(question.targetTokens[matchPrefix], ignoreCase = true)
                        ) {
                            matchPrefix++
                        }
                        while (selectedIndices.size > matchPrefix) {
                            selectedIndices.removeLastOrNull()
                        }
                        if (matchPrefix < question.targetTokens.size) {
                            val target = question.targetTokens[matchPrefix]
                            val matchIdx = question.shuffledTiles.indices.firstOrNull { i ->
                                i !in selectedIndices && question.shuffledTiles[i].equals(target, ignoreCase = true)
                            }
                            if (matchIdx != null) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedIndices.add(matchIdx)
                            }
                        }
                    }
                )
                TactileButton(
                    text = "ПРОВЕРИТЬ",
                    enabled = selectedIndices.size == question.targetTokens.size,
                    modifier = Modifier.weight(1.2f),
                    onClick = {
                        val expected = question.item.entry.originalText
                        val eval = TrainingSessionBuilder.evaluateTypingAnswer(builtString, expected)
                        val strictOk = eval == AnswerMatchResult.EXACT
                        onSpeak(expected, false)
                        onSubmit(
                            ExerciseAnswerEvent(
                                matchResult = if (strictOk) AnswerMatchResult.EXACT else AnswerMatchResult.WRONG,
                                userAnswer = builtString,
                                correctAnswer = expected,
                                promptText = question.promptText,
                                contextSentence = question.item.entry.contextSentence,
                                aiExplanation = question.item.entry.aiExplanation,
                                examples = TrainingSessionBuilder.parseAiExamples(question.item.entry.aiExamplesJson)
                            )
                        )
                    }
                )
            }
        }
    }
}

@Composable
fun MatchingRoundView(
    round: TrainingQuestion.MatchingRound,
    onSpeak: (String, Boolean) -> Unit,
    onPairResolved: (entryId: Long, hadMistake: Boolean) -> Unit,
    onComplete: (mistakes: Int) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var selectedLeft by remember(round) { mutableStateOf<Long?>(null) }
    var selectedRight by remember(round) { mutableStateOf<Long?>(null) }
    val matchedIds = remember(round) { mutableStateListOf<Long>() }
    val mistakenEntryIds = remember(round) { mutableStateMapOf<Long, Boolean>() }
    var mismatchPair by remember(round) { mutableStateOf<Pair<Long, Long>?>(null) }
    var mistakes by remember(round) { mutableIntStateOf(0) }
    var completedTriggered by remember(round) { mutableStateOf(false) }

    val shakeX = remember(round) { Animatable(0f) }

    LaunchedEffect(mismatchPair) {
        if (mismatchPair != null) {
            launch {
                val offsets = listOf(-14f, 14f, -10f, 10f, -5f, 0f)
                offsets.forEach { target ->
                    shakeX.animateTo(target, tween(45))
                }
            }
            delay(450L)
            mismatchPair = null
            selectedLeft = null
            selectedRight = null
        }
    }

    val allMatched = matchedIds.size >= round.pairs.size

    LaunchedEffect(allMatched) {
        if (allMatched && !completedTriggered) {
            completedTriggered = true
            delay(650L)
            onComplete(mistakes)
        }
    }

    fun tryMatch(leftId: Long?, rightId: Long?) {
        if (leftId == null || rightId == null || mismatchPair != null) return
        if (leftId == rightId) {
            matchedIds.add(leftId)
            val pair = round.pairs.firstOrNull { it.entryId == leftId }
            if (pair != null) onSpeak(pair.english, false)
            onPairResolved(leftId, mistakenEntryIds[leftId] == true)
            selectedLeft = null
            selectedRight = null
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else {
            mistakes++
            mistakenEntryIds[leftId] = true
            mistakenEntryIds[rightId] = true
            mismatchPair = leftId to rightId
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            Text(
                text = "Соедини пары",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Найдено ${matchedIds.size} из ${round.pairs.size}" +
                    if (mistakes > 0) " • промахов: $mistakes" else "",
                style = MaterialTheme.typography.bodyMedium,
                color = if (mistakes > 0) EngTapAmber else Color(0xFF94A3B8)
            )
            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(shakeX.value.roundToInt(), 0) },
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    round.pairs.forEach { pair ->
                        val isMatched = pair.entryId in matchedIds
                        val isSelected = selectedLeft == pair.entryId
                        val isError = mismatchPair?.first == pair.entryId
                        MatchTile(
                            text = pair.english,
                            isMatched = isMatched,
                            isSelected = isSelected,
                            isError = isError,
                            onClick = {
                                if (!isMatched && mismatchPair == null) {
                                    selectedLeft = pair.entryId
                                    tryMatch(pair.entryId, selectedRight)
                                }
                            }
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    round.rightColumnShuffled.forEach { pair ->
                        val isMatched = pair.entryId in matchedIds
                        val isSelected = selectedRight == pair.entryId
                        val isError = mismatchPair?.second == pair.entryId
                        MatchTile(
                            text = pair.russian,
                            isMatched = isMatched,
                            isSelected = isSelected,
                            isError = isError,
                            onClick = {
                                if (!isMatched && mismatchPair == null) {
                                    selectedRight = pair.entryId
                                    tryMatch(selectedLeft, pair.entryId)
                                }
                            }
                        )
                    }
                }
            }
        }

        if (allMatched) {
            TactileButton(
                text = if (mistakes == 0) "ИДЕАЛЬНО! ДАЛЬШЕ" else "ОТЛИЧНО! ДАЛЬШЕ",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                onClick = {
                    if (!completedTriggered) {
                        completedTriggered = true
                        onComplete(mistakes)
                    }
                }
            )
        }
    }
}

@Composable
private fun MatchTile(
    text: String,
    isMatched: Boolean,
    isSelected: Boolean,
    isError: Boolean,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = when {
            isMatched -> Color(0xFF143524)
            isError -> Color(0xFF3A1A1E)
            isSelected -> Color(0xFF153244)
            else -> EngTapSurfaceDark
        },
        animationSpec = tween(140),
        label = "match_bg"
    )
    val border by animateColorAsState(
        targetValue = when {
            isMatched -> EngTapPrimary
            isError -> EngTapError
            isSelected -> EngTapSecondary
            else -> Color(0xFF2E3846)
        },
        animationSpec = tween(140),
        label = "match_border"
    )

    TactileCard(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isMatched) 0.42f else 1f),
        containerColor = bg,
        borderColor = border,
        lipColor = bg.darken(0.55f),
        cornerRadius = 15.dp,
        lipHeight = 3.dp,
        onClick = if (!isMatched) onClick else null
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = when {
                    isMatched -> Color(0xFF86EFAC)
                    isError -> EngTapError
                    else -> Color.White
                },
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TypingQuestionView(
    question: TrainingQuestion.Typing,
    answered: Boolean,
    onSpeak: (String, Boolean) -> Unit,
    onSubmit: (ExerciseAnswerEvent) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var input by remember(question) { mutableStateOf("") }

    fun submit() {
        if (answered || input.isBlank()) return
        val result = TrainingSessionBuilder.evaluateTypingAnswer(input, question.expectedAnswer)
        if (result == AnswerMatchResult.EXACT) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        onSpeak(question.expectedAnswer, false)
        onSubmit(
            ExerciseAnswerEvent(
                matchResult = result,
                userAnswer = input.trim(),
                correctAnswer = question.expectedAnswer,
                promptText = question.promptText,
                contextSentence = question.fullContext ?: question.item.entry.contextSentence,
                aiExplanation = question.item.entry.aiExplanation,
                examples = TrainingSessionBuilder.parseAiExamples(question.item.entry.aiExamplesJson),
                allowOverrideAccept = result == AnswerMatchResult.WRONG
            )
        )
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(
                text = if (question.contextWithBlank != null) "Впиши пропущенное слово" else "Напиши на английском",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(12.dp))

            TactileCard(modifier = Modifier.fillMaxWidth(), borderColor = EngTapSecondary.copy(alpha = 0.45f)) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RoundSpeakButton { onSpeak(question.expectedAnswer, false) }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Перевод", fontSize = 11.sp, color = Color(0xFF94A3B8), fontWeight = FontWeight.Bold)
                            Text(
                                text = question.promptText,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                    }
                    if (!question.contextWithBlank.isNullOrBlank()) {
                        Spacer(Modifier.height(12.dp))
                        HighlightedClozeText(
                            text = question.contextWithBlank,
                            highlightColor = EngTapAmber
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = input,
                onValueChange = { if (!answered) input = it },
                enabled = !answered,
                label = { Text("Ответ на английском") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
        }

        if (!answered) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            ) {
                TactileButton(
                    text = "Буква",
                    leadingIcon = Icons.Rounded.Lightbulb,
                    containerColor = Color(0xFF28313D),
                    lipColor = Color(0xFF161C24),
                    contentColor = EngTapAmber,
                    modifier = Modifier.weight(0.85f),
                    onClick = {
                        input = revealNextMatchingLetter(input, question.expectedAnswer)
                    }
                )
                TactileButton(
                    text = "ПРОВЕРИТЬ",
                    enabled = input.isNotBlank(),
                    modifier = Modifier.weight(1.25f),
                    onClick = { submit() }
                )
            }
        }
    }
}

private fun revealNextMatchingLetter(current: String, expected: String): String {
    if (expected.isEmpty()) return current
    var matchLen = 0
    while (
        matchLen < current.length &&
        matchLen < expected.length &&
        current[matchLen].equals(expected[matchLen], ignoreCase = true)
    ) {
        matchLen++
    }
    val nextLen = (matchLen + 1).coerceAtMost(expected.length)
    return expected.take(nextLen)
}

@Composable
private fun HighlightedClozeText(
    text: String,
    highlightColor: Color
) {
    val annotated = buildAnnotatedString {
        val parts = text.split("_____")
        parts.forEachIndexed { idx, part ->
            append(part)
            if (idx < parts.lastIndex) {
                withStyle(
                    SpanStyle(
                        color = highlightColor,
                        fontWeight = FontWeight.ExtraBold,
                        background = highlightColor.copy(alpha = 0.14f)
                    )
                ) {
                    append("  _____  ")
                }
            }
        }
    }
    Text(
        text = "«$annotated»",
        style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
        color = Color(0xFFCBD5E1)
    )
}

@Composable
fun TileChip(
    label: String,
    color: Color,
    textColor: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = color,
        border = BorderStroke(1.dp, Color(0xFF334155)),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            color = textColor,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
        )
    }
}

@Composable
fun RoundSpeakButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(EngTapSecondary.copy(alpha = 0.16f))
            .border(BorderStroke(1.dp, EngTapSecondary.copy(alpha = 0.4f)), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = "Озвучить",
            tint = EngTapSecondary
        )
    }
}
