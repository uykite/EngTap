package com.engtap.app.ui.dictionary

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.engtap.app.core.text.TextUtils
import com.engtap.app.data.local.dao.CategoryWithCount
import com.engtap.app.data.local.dao.VocabWithCategory
import com.engtap.app.data.local.entity.EntryType
import com.engtap.app.ui.components.EngTapBadge
import com.engtap.app.ui.components.EngTapFilterChip
import com.engtap.app.ui.components.EngTapSegmentedControl
import com.engtap.app.ui.components.EngTapToastHost
import com.engtap.app.ui.components.MasteryBar
import com.engtap.app.ui.components.TactileButton
import com.engtap.app.ui.components.TactileCard
import com.engtap.app.ui.components.darken
import com.engtap.app.ui.components.dotGridOverlay
import com.engtap.app.ui.components.engTapHairline
import com.engtap.app.ui.components.horizontalEdgeFade
import com.engtap.app.ui.components.parseCategoryColor
import com.engtap.app.ui.components.staggeredEntrance
import com.engtap.app.ui.theme.EngTapError
import com.engtap.app.ui.theme.EngTapPrimary
import com.engtap.app.ui.theme.EngTapSecondary
import com.engtap.app.ui.theme.EngTapSurfaceDark
import com.engtap.app.ui.theme.EngTapTertiary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DictionaryViewMode(val label: String) {
    LIST("Список"),
    DECKS("Колоды")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DictionaryScreen(
    viewModel: DictionaryViewModel
) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val categories by viewModel.categoriesWithCounts.collectAsStateWithLifecycle()
    val filter by viewModel.filterState.collectAsStateWithLifecycle()
    val totalCount by viewModel.totalCount.collectAsStateWithLifecycle()
    val toastEvent by viewModel.toastEvent.collectAsStateWithLifecycle()
    val translateBusy by viewModel.manualTranslateBusy.collectAsStateWithLifecycle()

    var viewMode by remember { mutableStateOf(DictionaryViewMode.LIST) }
    var selectedEntry by remember { mutableStateOf<VocabWithCategory?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val typeChipsState = rememberLazyListState()
    val categoryChipsState = rememberLazyListState()

    val isScrolled by remember(viewMode) {
        derivedStateOf {
            if (viewMode == DictionaryViewMode.LIST) {
                listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
            } else {
                gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0
            }
        }
    }
    val headerHairlineAlpha by animateFloatAsState(
        targetValue = if (isScrolled) 1f else 0f,
        animationSpec = tween(180, easing = FastOutSlowInEasing),
        label = "dict_header_hairline"
    )

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(toastEvent) {
        val event = toastEvent ?: return@LaunchedEffect
        val actionLabel = if (event.undoEntry != null) "Отменить" else null
        val result = snackbarHostState.showSnackbar(
            message = event.message,
            actionLabel = actionLabel,
            duration = SnackbarDuration.Short
        )
        viewModel.clearMessage()
        if (result == SnackbarResult.ActionPerformed && event.undoEntry != null) {
            viewModel.undoDelete(event.undoEntry)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { EngTapToastHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = EngTapPrimary,
                contentColor = Color(0xFF052E16),
                shape = RoundedCornerShape(18.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Добавить слово", modifier = Modifier.size(28.dp))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Sticky Header + Spring Segmented View Mode Toggle + Scroll Hairline
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Словарь",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "${TextUtils.pluralEntries(totalCount)} в коллекции",
                            fontSize = 12.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }

                    EngTapSegmentedControl(
                        options = DictionaryViewMode.entries,
                        selected = viewMode,
                        label = { it.label },
                        onSelect = { viewMode = it },
                        horizontalPadding = 8.dp,
                        verticalPadding = 6.dp,
                        modifier = Modifier.width(164.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .alpha(headerHairlineAlpha)
                        .background(engTapHairline())
                )
            }

            Crossfade(
                targetState = viewMode,
                animationSpec = tween(180, easing = FastOutSlowInEasing),
                label = "dict_view_mode",
                modifier = Modifier.weight(1f)
            ) { mode ->
                if (mode == DictionaryViewMode.DECKS) {
                    // Vibrant 2-column Topic Decks Grid
                    val sortedDecks = remember(categories) {
                        categories.sortedWith(compareByDescending<CategoryWithCount> { it.wordCount }.thenBy { it.sortOrder })
                    }
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp, top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(sortedDecks, key = { _, it -> it.id }) { index, cat ->
                            TopicDeckCard(
                                category = cat,
                                modifier = Modifier.staggeredEntrance(index = index),
                                onClick = {
                                    viewModel.selectCategory(cat.id)
                                    viewMode = DictionaryViewMode.LIST
                                }
                            )
                        }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // List Mode: Search + Filters + 3D Word Cards
                        OutlinedTextField(
                            value = filter.query,
                            onValueChange = { viewModel.setQuery(it) },
                            placeholder = { Text("Поиск слова, перевода или цитаты") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = EngTapSecondary) },
                            trailingIcon = {
                                if (filter.query.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.setQuery("") }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Очистить")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        )

                        Spacer(Modifier.height(6.dp))

                        LazyRow(
                            state = typeChipsState,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalEdgeFade(typeChipsState, fadeWidth = 22.dp)
                        ) {
                            item {
                                EngTapFilterChip(
                                    label = "Все",
                                    selected = filter.selectedEntryType == null,
                                    accent = EngTapSecondary,
                                    showClearIcon = false,
                                    onClick = { viewModel.selectEntryType(null) }
                                )
                            }
                            items(
                                listOf(EntryType.WORD, EntryType.PHRASE, EntryType.SENTENCE, EntryType.SLANG, EntryType.IDIOM)
                            ) { type ->
                                EngTapFilterChip(
                                    label = type.labelRu,
                                    selected = filter.selectedEntryType == type,
                                    accent = EngTapSecondary,
                                    showClearIcon = true,
                                    onClick = { viewModel.selectEntryType(type) }
                                )
                            }
                        }

                        Spacer(Modifier.height(6.dp))

                        LazyRow(
                            state = categoryChipsState,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalEdgeFade(categoryChipsState, fadeWidth = 22.dp)
                        ) {
                            item {
                                EngTapFilterChip(
                                    label = "Все темы",
                                    selected = filter.selectedCategoryId == null,
                                    accent = EngTapPrimary,
                                    showClearIcon = false,
                                    onClick = { viewModel.selectCategory(null) }
                                )
                            }
                            items(categories, key = { it.id }) { cat ->
                                val suffix = if (cat.wordCount > 0) " (${cat.wordCount})" else ""
                                EngTapFilterChip(
                                    label = "${cat.iconEmoji} ${cat.name}$suffix",
                                    selected = filter.selectedCategoryId == cat.id,
                                    accent = EngTapPrimary,
                                    showClearIcon = true,
                                    onClick = { viewModel.selectCategory(cat.id) }
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        if (entries.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(84.dp)
                                            .clip(RoundedCornerShape(24.dp))
                                            .background(Color(0xFF151C25))
                                            .dotGridOverlay(spacing = 12.dp, dotRadius = 1.dp, color = Color.White.copy(alpha = 0.08f))
                                            .border(1.dp, engTapHairline(), RoundedCornerShape(24.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                            contentDescription = null,
                                            tint = EngTapSecondary,
                                            modifier = Modifier.size(38.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = if (totalCount == 0) "Твоя коллекция пока пуста" else "Ничего не найдено",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = if (totalCount == 0) {
                                            "Нажми на плавающую искру ✦ поверх твита или добавь первое слово вручную."
                                        } else {
                                            "Попробуй другой запрос или сбрось активные фильтры."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color(0xFF94A3B8),
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    TactileButton(
                                        text = if (totalCount == 0) "+ ДОБАВИТЬ СЛОВО" else "СБРОСИТЬ ФИЛЬТРЫ",
                                        containerColor = if (totalCount == 0) EngTapPrimary else EngTapSecondary,
                                        contentColor = if (totalCount == 0) Color(0xFF052E16) else Color(0xFF082F49),
                                        height = 44.dp,
                                        lipHeight = 3.dp,
                                        onClick = {
                                            if (totalCount == 0) showAddDialog = true
                                            else viewModel.clearAllFilters()
                                        }
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 92.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(entries, key = { it.entry.id }) { item ->
                                    VocabEntry3DCard(
                                        item = item,
                                        onSpeak = { viewModel.speak(item.entry.originalText) },
                                        onClick = { selectedEntry = item },
                                        onAnalyzeAi = {
                                            viewModel.notifyMessage("Gemini Nano разбирает «${item.entry.originalText}»…")
                                            viewModel.analyzeWithAi(
                                                entry = item.entry,
                                                onResult = { _, _ ->
                                                    viewModel.notifyMessage("ИИ-разбор сохранён для «${item.entry.originalText}»")
                                                },
                                                onError = { err ->
                                                    viewModel.notifyMessage(err)
                                                }
                                            )
                                        },
                                        onDelete = { viewModel.deleteEntry(item.entry) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedEntry?.let { current ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { selectedEntry = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            scrimColor = Color.Black.copy(alpha = 0.68f)
        ) {
            VocabEditSheetContent(
                item = current,
                categories = categories,
                onSpeak = { viewModel.speak(it) },
                onAnalyzeAi = { onOk, onErr -> viewModel.analyzeWithAi(current.entry, onOk, onErr) },
                onSave = { updated ->
                    viewModel.updateEntry(updated)
                    selectedEntry = null
                },
                onDelete = {
                    viewModel.deleteEntry(current.entry)
                    selectedEntry = null
                }
            )
        }
    }

    if (showAddDialog) {
        AddVocabDialog(
            categories = categories,
            translateBusy = translateBusy,
            onTranslate = { text, onResult, onError ->
                viewModel.translateForDialog(text, onResult, onError)
            },
            onSave = { original, translation, context, catId ->
                viewModel.addManualEntry(original, translation, context, catId) {
                    showAddDialog = false
                }
            },
            onDismiss = { showAddDialog = false }
        )
    }
}

@Composable
private fun TopicDeckCard(
    category: CategoryWithCount,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val accent = parseCategoryColor(category.colorHex, EngTapSecondary)
    val hasWords = category.wordCount > 0

    TactileCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = if (hasWords) accent.copy(alpha = 0.14f) else EngTapSurfaceDark,
        borderColor = if (hasWords) accent.copy(alpha = 0.55f) else engTapHairline(),
        lipColor = if (hasWords) accent.darken(0.35f) else Color(0xFF0A0E13),
        cornerRadius = 20.dp,
        lipHeight = 4.dp,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(accent.copy(alpha = 0.30f), accent.copy(alpha = 0.10f))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = category.iconEmoji, fontSize = 22.sp)
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (hasWords) accent.copy(alpha = 0.24f) else Color(0xFF202833)
                ) {
                    Text(
                        text = "${category.wordCount}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (hasWords) Color.White else Color(0xFF64748B),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = category.name,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (hasWords) Color.White else Color(0xFF94A3B8),
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF0E141B))
            ) {
                val fill = if (hasWords) (category.wordCount / 15f).coerceIn(0.18f, 1f) else 0f
                if (fill > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fill)
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(accent)
                    )
                }
            }
        }
    }
}

@Composable
private fun VocabEntry3DCard(
    item: VocabWithCategory,
    onSpeak: () -> Unit,
    onClick: () -> Unit,
    onAnalyzeAi: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = parseCategoryColor(item.category.colorHex, EngTapPrimary)
    val typeLabel = runCatching { EntryType.valueOf(item.entry.entryType).labelRu }
        .getOrDefault(EntryType.WORD.labelRu)
    var menuExpanded by remember { mutableStateOf(false) }

    TactileCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = accent.copy(alpha = 0.28f),
        lipHeight = 3.dp,
        cornerRadius = 20.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            // Left category color accent strip
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(accent)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 13.dp)
            ) {
                // Top metadata row: badges + 4-segment MasteryBar + Kebab Menu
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
                        EngTapBadge(
                            text = "${item.category.iconEmoji} ${item.category.name}",
                            color = accent
                        )
                        EngTapBadge(
                            text = typeLabel,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    MasteryBar(masteryLevel = item.entry.masteryLevel, activeColor = EngTapPrimary)
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Действия",
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = Color(0xFF1A222D),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                        ) {
                            DropdownMenuItem(
                                text = { Text("Озвучить", color = Color(0xFFF1F5F9)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = EngTapSecondary) },
                                onClick = {
                                    menuExpanded = false
                                    onSpeak()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("ИИ-разбор", color = Color(0xFFF1F5F9)) },
                                leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, tint = EngTapTertiary) },
                                onClick = {
                                    menuExpanded = false
                                    onAnalyzeAi()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Редактировать", color = Color(0xFFF1F5F9)) },
                                leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = EngTapPrimary) },
                                onClick = {
                                    menuExpanded = false
                                    onClick()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Удалить", color = EngTapError) },
                                leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = EngTapError) },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Main word + translation + round TTS button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.entry.originalText,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.entry.translation,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = EngTapPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(EngTapSecondary.copy(alpha = 0.16f))
                            .border(BorderStroke(1.dp, EngTapSecondary.copy(alpha = 0.4f)), CircleShape)
                            .clickable { onSpeak() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Озвучить",
                            tint = EngTapSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Tweet-quote styled context block
                if (!item.entry.contextSentence.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF10151C))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(28.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(accent.copy(alpha = 0.7f))
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = item.entry.contextSentence,
                            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                            color = Color(0xFFCBD5E1),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VocabEditSheetContent(
    item: VocabWithCategory,
    categories: List<CategoryWithCount>,
    onSpeak: (String) -> Unit,
    onAnalyzeAi: (onOk: (String, Long) -> Unit, onErr: (String) -> Unit) -> Unit,
    onSave: (com.engtap.app.data.local.entity.VocabEntryEntity) -> Unit,
    onDelete: () -> Unit
) {
    var translation by remember(item.entry.id) { mutableStateOf(item.entry.translation) }
    var contextSentence by remember(item.entry.id) { mutableStateOf(item.entry.contextSentence.orEmpty()) }
    var selectedCategoryId by remember(item.entry.id) { mutableLongStateOf(item.entry.categoryId) }
    var aiNote by remember(item.entry.id) { mutableStateOf(item.entry.aiExplanation.orEmpty()) }
    var aiBusy by remember(item.entry.id) { mutableStateOf(false) }
    var aiError by remember(item.entry.id) { mutableStateOf<String?>(null) }
    val dateFormat = remember { SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = item.entry.originalText,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { onSpeak(item.entry.originalText) }) {
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Озвучить", tint = EngTapSecondary)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = dateFormat.format(Date(item.entry.createdAt)) +
                    (item.entry.sourceApp?.let { " • $it" } ?: ""),
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF94A3B8)
            )
            MasteryBar(masteryLevel = item.entry.masteryLevel)
        }

        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = translation,
            onValueChange = { translation = it },
            label = { Text("Перевод") },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        )

        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = contextSentence,
            onValueChange = { contextSentence = it },
            label = { Text("Контекст (предложение)") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            maxLines = 4,
            shape = RoundedCornerShape(14.dp)
        )

        Spacer(Modifier.height(12.dp))
        if (aiNote.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF241C3B),
                border = BorderStroke(1.dp, Color(0xFF6D28D9)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "✨ $aiNote",
                    fontSize = 13.sp,
                    color = Color(0xFFEDE9FE),
                    modifier = Modifier.padding(12.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        if (aiError != null) {
            Text(aiError.orEmpty(), fontSize = 12.sp, color = Color(0xFFFBBF24))
            Spacer(Modifier.height(6.dp))
        }
        TactileButton(
            text = if (aiBusy) "АНАЛИЗИРУЮ…" else "✨ РАЗОБРАТЬ ЧЕРЕЗ GEMINI NANO",
            containerColor = Color(0xFF2A2145),
            lipColor = Color(0xFF1A132B),
            contentColor = Color(0xFFDDD6FE),
            enabled = !aiBusy,
            height = 42.dp,
            lipHeight = 3.dp,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                aiBusy = true
                aiError = null
                onAnalyzeAi(
                    { note, newCatId ->
                        aiNote = note
                        selectedCategoryId = newCatId
                        aiBusy = false
                    },
                    { err ->
                        aiError = err
                        aiBusy = false
                    }
                )
            }
        )

        Spacer(Modifier.height(12.dp))
        Text("Категория", style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(categories, key = { it.id }) { cat ->
                FilterChip(
                    selected = selectedCategoryId == cat.id,
                    onClick = { selectedCategoryId = cat.id },
                    label = { Text("${cat.iconEmoji} ${cat.name}") }
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TactileButton(
                text = "Удалить",
                leadingIcon = Icons.Rounded.Delete,
                containerColor = Color(0xFF3A1A1E),
                lipColor = Color(0xFF210E11),
                contentColor = EngTapError,
                modifier = Modifier.weight(0.9f),
                onClick = onDelete
            )
            TactileButton(
                text = "СОХРАНИТЬ",
                enabled = translation.isNotBlank(),
                modifier = Modifier.weight(1.2f),
                onClick = {
                    onSave(
                        item.entry.copy(
                            translation = translation,
                            contextSentence = contextSentence.ifBlank { null },
                            categoryId = selectedCategoryId
                        )
                    )
                }
            )
        }
    }
}

@Composable
private fun AddVocabDialog(
    categories: List<CategoryWithCount>,
    translateBusy: Boolean,
    onTranslate: (String, (String) -> Unit, (String) -> Unit) -> Unit,
    onSave: (String, String, String?, Long?) -> Unit,
    onDismiss: () -> Unit
) {
    var original by remember { mutableStateOf("") }
    var translation by remember { mutableStateOf("") }
    var context by remember { mutableStateOf("") }
    var originalError by remember { mutableStateOf<String?>(null) }
    var translationError by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showAdvanced by remember { mutableStateOf(false) }
    var selectedCategoryId by remember(categories) {
        mutableStateOf(categories.lastOrNull()?.id)
    }
    val chevronRotation by animateFloatAsState(
        targetValue = if (showAdvanced) 180f else 0f,
        animationSpec = tween(180, easing = FastOutSlowInEasing),
        label = "add_vocab_disclosure"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Добавить в словарь", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = original,
                    onValueChange = {
                        original = it
                        originalError = null
                        errorText = null
                    },
                    label = { Text("Слово или фраза (EN)") },
                    isError = originalError != null,
                    supportingText = originalError?.let { msg ->
                        { Text(msg, color = EngTapError, fontSize = 12.sp) }
                    },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        enabled = !translateBusy,
                        onClick = {
                            if (original.isBlank()) {
                                originalError = "Сначала введите слово или фразу"
                                return@TextButton
                            }
                            errorText = null
                            onTranslate(
                                original,
                                { tr ->
                                    translation = tr
                                    translationError = null
                                },
                                { err -> errorText = err }
                            )
                        }
                    ) {
                        if (translateBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                        } else {
                            Icon(Icons.Rounded.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                        }
                        Text("Перевести")
                    }
                }
                OutlinedTextField(
                    value = translation,
                    onValueChange = {
                        translation = it
                        translationError = null
                    },
                    label = { Text("Перевод (RU)") },
                    isError = translationError != null,
                    supportingText = translationError?.let { msg ->
                        { Text(msg, color = EngTapError, fontSize = 12.sp) }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = EngTapError
                    )
                }

                // Progressive disclosure for optional context & category
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showAdvanced = !showAdvanced }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Дополнительно: контекст и категория",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EngTapSecondary
                    )
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = EngTapSecondary,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { rotationZ = chevronRotation }
                    )
                }

                AnimatedVisibility(
                    visible = showAdvanced,
                    enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) + expandVertically(tween(180, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(150, easing = FastOutSlowInEasing)) + shrinkVertically(tween(150, easing = FastOutSlowInEasing))
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = context,
                            onValueChange = { context = it },
                            label = { Text("Контекст (необязательно)") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (categories.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(categories, key = { it.id }) { cat ->
                                    EngTapFilterChip(
                                        label = "${cat.iconEmoji} ${cat.name}",
                                        selected = selectedCategoryId == cat.id,
                                        accent = EngTapPrimary,
                                        showClearIcon = false,
                                        onClick = { selectedCategoryId = cat.id }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TactileButton(
                text = "ДОБАВИТЬ",
                height = 42.dp,
                lipHeight = 3.dp,
                onClick = {
                    val missingOrig = original.isBlank()
                    val missingTr = translation.isBlank()
                    originalError = if (missingOrig) "Введите слово или фразу" else null
                    translationError = if (missingTr) "Укажите перевод" else null
                    if (!missingOrig && !missingTr) {
                        onSave(original, translation, context.ifBlank { null }, selectedCategoryId)
                    }
                }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}
