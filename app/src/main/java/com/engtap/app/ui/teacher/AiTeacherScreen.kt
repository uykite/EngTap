package com.engtap.app.ui.teacher

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.engtap.app.core.ai.AiAvailabilityState
import com.engtap.app.core.text.TextUtils
import com.engtap.app.ui.components.AiChatSkeletonBubble
import com.engtap.app.ui.components.AiSparkOrb
import com.engtap.app.ui.components.EngTapBadge
import com.engtap.app.ui.components.EngTapToastHost
import com.engtap.app.ui.components.SparkMood
import com.engtap.app.ui.components.TactileButton
import com.engtap.app.ui.components.TactileCard
import com.engtap.app.ui.components.dotGridOverlay
import com.engtap.app.ui.components.engTapHairline
import com.engtap.app.ui.components.horizontalEdgeFade
import com.engtap.app.ui.components.meshGradientSurface
import com.engtap.app.ui.theme.EngTapAmber
import com.engtap.app.ui.theme.EngTapPrimary
import com.engtap.app.ui.theme.EngTapSecondary
import com.engtap.app.ui.theme.EngTapTertiary

@Composable
fun AiTeacherScreen(viewModel: AiTeacherViewModel) {
    val availability by viewModel.availability.collectAsStateWithLifecycle()
    val pendingCount by viewModel.pendingCount.collectAsStateWithLifecycle()
    val isDownloading by viewModel.isDownloading.collectAsStateWithLifecycle()
    val progressMb by viewModel.downloadProgressMb.collectAsStateWithLifecycle()
    val isEnriching by viewModel.isEnriching.collectAsStateWithLifecycle()
    val enrichText by viewModel.enrichProgressText.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val isChatBusy by viewModel.isChatBusy.collectAsStateWithLifecycle()
    val banner by viewModel.statusBanner.collectAsStateWithLifecycle()

    var input by remember { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }
    val chatListState = rememberLazyListState()
    val promptsListState = rememberLazyListState()

    LaunchedEffect(banner) {
        val msg = banner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearBanner()
    }

    LaunchedEffect(messages.size, isChatBusy) {
        val totalItems = 3 + messages.size + if (isChatBusy) 1 else 0
        if (messages.size > 1 || isChatBusy) {
            chatListState.animateScrollToItem((totalItems - 1).coerceAtLeast(0))
        }
    }

    val quickPrompts = listOf(
        "Объясни мои последние слова",
        "Устрой диалог с моими словами",
        "Разбери популярный сленг из X"
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { EngTapToastHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                state = chatListState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("ИИ-Учитель", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                            Text("Gemini Nano • на устройстве", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF94A3B8))
                        }
                        IconButton(onClick = { viewModel.refreshAvailability() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Обновить статус", tint = EngTapTertiary)
                        }
                    }
                }

                // Live Gemini Nano status + Batch Enrichment card (Mesh Gradient + Dot Grid + Hairline)
                item {
                    val statusColor = when (availability) {
                        AiAvailabilityState.AVAILABLE -> EngTapPrimary
                        AiAvailabilityState.DOWNLOADABLE, AiAvailabilityState.DOWNLOADING -> EngTapAmber
                        AiAvailabilityState.UNAVAILABLE -> Color(0xFF94A3B8)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .meshGradientSurface(
                                colors = listOf(EngTapTertiary, EngTapSecondary, EngTapPrimary),
                                baseColor = Color(0xFF131322)
                            )
                            .dotGridOverlay(
                                spacing = 20.dp,
                                dotRadius = 1.dp,
                                color = Color.White.copy(alpha = 0.055f)
                            )
                            .border(BorderStroke(1.dp, EngTapTertiary.copy(alpha = 0.42f)), RoundedCornerShape(24.dp))
                            .padding(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AiSparkOrb(
                                    size = 64.dp,
                                    mood = if (isChatBusy || isEnriching || isDownloading) SparkMood.THINKING else SparkMood.IDLE
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    EngTapBadge(
                                        text = availability.labelRu,
                                        color = statusColor
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = if (isEnriching && enrichText != null) enrichText!!
                                        else "В очереди на разбор: ${TextUtils.pluralWords(pendingCount)}",
                                        fontSize = 13.sp,
                                        color = Color(0xFFE2E8F0),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            when (availability) {
                                AiAvailabilityState.DOWNLOADABLE -> {
                                    TactileButton(
                                        text = "СКАЧАТЬ GEMINI NANO",
                                        leadingIcon = Icons.Rounded.Download,
                                        containerColor = EngTapAmber,
                                        contentColor = Color(0xFF2D1900),
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = { viewModel.downloadModel() }
                                    )
                                }

                                AiAvailabilityState.DOWNLOADING -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp, color = EngTapAmber)
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = "Загрузка модели… ${progressMb ?: 0} МБ",
                                            color = EngTapAmber,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                AiAvailabilityState.AVAILABLE -> {
                                    TactileButton(
                                        text = if (isEnriching) "РАЗБИРАЮ…" else "РАЗОБРАТЬ И РАССОРТИРОВАТЬ ($pendingCount)",
                                        leadingIcon = Icons.Rounded.AutoAwesome,
                                        containerColor = EngTapTertiary,
                                        contentColor = Color(0xFF1F1240),
                                        enabled = !isEnriching && pendingCount > 0,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = { viewModel.enrichPendingWords() }
                                    )
                                }

                                AiAvailabilityState.UNAVAILABLE -> {
                                    Text(
                                        text = "Проверь, что на Pixel включён Android AICore и обновлены сервисы Google. Для быстрого перевода прямо сейчас работает Google Переводчик.",
                                        fontSize = 12.sp,
                                        color = Color(0xFFCBD5E1)
                                    )
                                }
                            }
                        }
                    }
                }

                // Quick prompts with horizontal edge fade
                item {
                    LazyRow(
                        state = promptsListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalEdgeFade(promptsListState, fadeWidth = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(quickPrompts) { prompt ->
                            SuggestionChip(
                                onClick = { viewModel.sendMessage(prompt) },
                                label = { Text(prompt, fontSize = 12.sp) }
                            )
                        }
                    }
                }

                // Chat messages
                items(messages) { msg ->
                    val isUser = msg.role == "user"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                    ) {
                        TactileCard(
                            modifier = Modifier.widthIn(max = 310.dp),
                            containerColor = if (isUser) Color(0xFF153244) else Color(0xFF1B1F2A),
                            borderColor = if (isUser) EngTapSecondary.copy(alpha = 0.5f) else EngTapTertiary.copy(alpha = 0.35f),
                            lipHeight = 2.dp,
                            cornerRadius = 16.dp
                        ) {
                            Text(
                                text = msg.text,
                                fontSize = 14.sp,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                if (isChatBusy) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Start
                        ) {
                            AiChatSkeletonBubble()
                        }
                    }
                }
            }

            // Hairline top border above chat input bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(engTapHairline())
            )
            // Bottom chat input bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF10151C))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Спроси про слово или твит…") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (input.isNotBlank()) {
                            viewModel.sendMessage(input)
                            input = ""
                        }
                    }),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    enabled = input.isNotBlank() && !isChatBusy,
                    onClick = {
                        viewModel.sendMessage(input)
                        input = ""
                    }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Отправить",
                        tint = if (input.isNotBlank()) EngTapTertiary else Color(0xFF475569)
                    )
                }
            }
        }
    }
}
