package com.engtap.app.ui.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.engtap.app.BuildConfig
import com.engtap.app.core.update.UpdateState
import com.engtap.app.data.local.dao.CategoryWithCount
import com.engtap.app.data.preferences.OverlayVisibilityMode
import com.engtap.app.data.preferences.ThemeMode
import com.engtap.app.data.preferences.TranslatorMode
import com.engtap.app.ui.components.AppListSkeletonRow
import com.engtap.app.ui.components.EngTapBadge
import com.engtap.app.ui.components.EngTapFilterChip
import com.engtap.app.ui.components.EngTapSegmentedControl
import com.engtap.app.ui.components.EngTapToastHost
import com.engtap.app.ui.components.TactileButton
import com.engtap.app.ui.components.TactileCard
import com.engtap.app.ui.theme.EngTapAmber
import com.engtap.app.ui.theme.EngTapError
import com.engtap.app.ui.theme.EngTapPrimary
import com.engtap.app.ui.theme.EngTapSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val isAccessibilityEnabled by viewModel.isAccessibilityEnabled.collectAsStateWithLifecycle()
    val isServiceRunning by viewModel.isServiceRunning.collectAsStateWithLifecycle()
    val isMlKitDownloaded by viewModel.isMlKitDownloaded.collectAsStateWithLifecycle()
    val isModelBusy by viewModel.isModelBusy.collectAsStateWithLifecycle()
    val banner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val deepLTestResult by viewModel.deepLTestResult.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()

    var pendingInstallAfterPermission by remember { mutableStateOf(false) }

    var apiKeyDraft by remember(settings.deepLApiKey) { mutableStateOf(settings.deepLApiKey) }
    var showApiKey by remember { mutableStateOf(false) }
    var deepLInlineError by remember { mutableStateOf<String?>(null) }
    var showTranslatorAdvanced by remember { mutableStateOf(false) }
    var showCategoriesDialog by remember { mutableStateOf(false) }
    var showAppsDialog by remember { mutableStateOf(false) }

    val autoExpandTranslator = settings.translatorMode == TranslatorMode.DEEPL_WITH_FALLBACK ||
        (!isMlKitDownloaded && isModelBusy)
    val translatorAdvancedExpanded = showTranslatorAdvanced || autoExpandTranslator
    val translatorChevron by animateFloatAsState(
        targetValue = if (translatorAdvancedExpanded) 180f else 0f,
        animationSpec = tween(180, easing = FastOutSlowInEasing),
        label = "translator_disclosure_chevron"
    )

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(banner) {
        val msg = banner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearBanner()
    }

    DisposableEffect(lifecycleOwner, context) {
        viewModel.refreshStatus(context)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshStatus(context)
                if (pendingInstallAfterPermission && viewModel.canInstallUpdates()) {
                    pendingInstallAfterPermission = false
                    viewModel.installUpdate(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { EngTapToastHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text("Настройки", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
            }

            // Section 1: Overlay & Auto-Show in X
            item {
                SettingsTactileSection(title = "Режим оверлея и авто-показ", accent = EngTapPrimary) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Служба Accessibility", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                            Text(
                                text = when {
                                    !isAccessibilityEnabled -> "Отключён — включи в настройках Android"
                                    !settings.overlayEnabledInApp -> "На паузе — включи кнопку оверлея ниже"
                                    isServiceRunning && settings.overlayVisibilityMode == OverlayVisibilityMode.ALWAYS ->
                                        "Активен — показывается во всех приложениях"
                                    isServiceRunning ->
                                        "Активен — сам включается в выбранных приложениях"
                                    else -> "Разрешён"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF94A3B8)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        EngTapBadge(
                            text = when {
                                !isAccessibilityEnabled -> "Выкл"
                                !settings.overlayEnabledInApp -> "На паузе"
                                else -> "Активен"
                            },
                            color = if (isAccessibilityEnabled && settings.overlayEnabledInApp) EngTapPrimary else EngTapAmber
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    TactileButton(
                        text = "ОТКРЫТЬ СПЕЦВОЗМОЖНОСТИ",
                        leadingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                        modifier = Modifier.fillMaxWidth(),
                        height = 44.dp,
                        onClick = {
                            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }
                    )

                    Spacer(Modifier.height(14.dp))
                    Text("Когда показывать плавающую искру ✦", style = MaterialTheme.typography.labelMedium, color = Color(0xFF94A3B8))
                    Spacer(Modifier.height(8.dp))
                    EngTapSegmentedControl(
                        options = OverlayVisibilityMode.entries,
                        selected = settings.overlayVisibilityMode,
                        label = { it.labelRu },
                        onSelect = { viewModel.setOverlayVisibilityMode(it) },
                        activeContainerColor = EngTapPrimary,
                        activeContentColor = Color(0xFF052E16),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (settings.overlayVisibilityMode == OverlayVisibilityMode.SELECTED_APPS) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Выбрано приложений: ${settings.overlayAllowedPackages.size}",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.5.sp,
                                    color = Color.White
                                )
                                Text(
                                    text = "По умолчанию: X (Twitter)",
                                    fontSize = 12.sp,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            TactileButton(
                                text = "ПРИЛОЖЕНИЯ",
                                leadingIcon = Icons.Rounded.Apps,
                                containerColor = EngTapSecondary,
                                contentColor = Color(0xFF082F49),
                                height = 38.dp,
                                lipHeight = 3.dp,
                                onClick = {
                                    viewModel.loadInstalledApps(context)
                                    showAppsDialog = true
                                }
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    SettingsSwitchRow(
                        title = "Включить кнопку оверлея",
                        subtitle = "Временная пауза без отключения службы",
                        checked = settings.overlayEnabledInApp,
                        onCheckedChange = { viewModel.setOverlayEnabledInApp(it) }
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingsSwitchRow(
                        title = "Автосохранение одиночных слов",
                        subtitle = "Сбор фраз всегда сохраняется вручную",
                        checked = settings.autoSaveOverlay,
                        onCheckedChange = { viewModel.setAutoSaveOverlay(it) }
                    )
                }
            }

            // Section 2: Translator (Google / Gemini Nano / DeepL / ML Kit)
            item {
                SettingsTactileSection(title = "Переводчик (EN → RU)", accent = EngTapSecondary) {
                    Text("Основной движок", style = MaterialTheme.typography.labelMedium, color = Color(0xFF94A3B8))
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TranslatorMode.entries.forEach { mode ->
                            EngTapFilterChip(
                                label = mode.labelRu,
                                selected = settings.translatorMode == mode,
                                accent = EngTapSecondary,
                                showClearIcon = false,
                                onClick = { viewModel.setTranslatorMode(mode) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = when (settings.translatorMode) {
                            TranslatorMode.GOOGLE_ONLINE -> "Google даёт естественный перевод и альтернативные значения. Если сети нет — автоматически подключается офлайн ML Kit."
                            TranslatorMode.GEMINI_NANO -> "Локальный ИИ Gemini Nano учитывает сленг и контекст твита прямо на Pixel. При недоступности — фолбэк на Google."
                            TranslatorMode.DEEPL_WITH_FALLBACK -> "Использует твой DeepL API-ключ с фолбэком на Google и ML Kit."
                            TranslatorMode.MLKIT_OFFLINE -> "Работает полностью без интернета, но хуже справляется со сленгом."
                        },
                        fontSize = 12.sp,
                        color = Color(0xFF94A3B8)
                    )

                    Spacer(Modifier.height(12.dp))
                    // Progressive disclosure for DeepL API & offline ML Kit
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showTranslatorAdvanced = !translatorAdvancedExpanded }
                            .padding(vertical = 6.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Дополнительно: DeepL API и офлайн ML Kit",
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
                                .graphicsLayer { rotationZ = translatorChevron }
                        )
                    }

                    AnimatedVisibility(
                        visible = translatorAdvancedExpanded,
                        enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) + expandVertically(tween(180, easing = FastOutSlowInEasing)),
                        exit = fadeOut(tween(150, easing = FastOutSlowInEasing)) + shrinkVertically(tween(150, easing = FastOutSlowInEasing))
                    ) {
                        Column(modifier = Modifier.padding(top = 10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Запасной офлайн-пакет ML Kit", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                                    Text(
                                        text = if (isMlKitDownloaded) "Готов (работает без интернета)" else "Не скачан (~30 МБ)",
                                        fontSize = 12.sp,
                                        color = Color(0xFF94A3B8)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                if (isMlKitDownloaded) {
                                    EngTapBadge(text = "Готов", color = EngTapPrimary)
                                } else if (isModelBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp, color = EngTapSecondary)
                                } else {
                                    TactileButton(
                                        text = "Скачать",
                                        containerColor = EngTapSecondary,
                                        contentColor = Color(0xFF082F49),
                                        leadingIcon = Icons.Rounded.Download,
                                        height = 38.dp,
                                        lipHeight = 3.dp,
                                        onClick = { viewModel.downloadMlKitModel() }
                                    )
                                }
                            }

                            Spacer(Modifier.height(12.dp))
                            val deepLErrorMsg = deepLInlineError
                                ?: deepLTestResult?.takeIf { it.startsWith("✗") }
                            OutlinedTextField(
                                value = apiKeyDraft,
                                onValueChange = {
                                    apiKeyDraft = it
                                    deepLInlineError = null
                                },
                                label = { Text("DeepL API-ключ (опционально)") },
                                placeholder = { Text("xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx:fx") },
                                isError = deepLErrorMsg != null,
                                supportingText = deepLErrorMsg?.let { msg ->
                                    { Text(msg, color = EngTapError, fontSize = 12.sp) }
                                },
                                singleLine = true,
                                visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    TextButton(onClick = { showApiKey = !showApiKey }) {
                                        Text(if (showApiKey) "Скрыть" else "Показать")
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TactileButton(
                                    text = "СОХРАНИТЬ",
                                    containerColor = Color(0xFF28313D),
                                    lipColor = Color(0xFF161C24),
                                    contentColor = Color.White,
                                    height = 40.dp,
                                    lipHeight = 3.dp,
                                    modifier = Modifier.weight(1f),
                                    onClick = { viewModel.setDeepLApiKey(apiKeyDraft) }
                                )
                                TactileButton(
                                    text = "ПРОВЕРИТЬ",
                                    leadingIcon = Icons.Rounded.Science,
                                    containerColor = EngTapSecondary,
                                    contentColor = Color(0xFF082F49),
                                    height = 40.dp,
                                    lipHeight = 3.dp,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        if (apiKeyDraft.isBlank()) {
                                            deepLInlineError = "Сначала введите API-ключ DeepL"
                                        } else {
                                            deepLInlineError = null
                                            viewModel.testDeepL(apiKeyDraft)
                                        }
                                    }
                                )
                            }
                            if (!deepLTestResult.isNullOrBlank() && !deepLTestResult!!.startsWith("✗")) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = deepLTestResult.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (deepLTestResult!!.startsWith("✓")) EngTapPrimary else EngTapSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Section 3: Categories
            item {
                SettingsTactileSection(title = "Категории словаря", accent = EngTapAmber) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Всего категорий: ${categories.size}", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                            Text("16 тем для X + твои собственные", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF94A3B8))
                        }
                        Spacer(Modifier.width(10.dp))
                        TactileButton(
                            text = "УПРАВЛЯТЬ",
                            containerColor = EngTapAmber,
                            contentColor = Color(0xFF2D1900),
                            height = 40.dp,
                            lipHeight = 3.dp,
                            onClick = { showCategoriesDialog = true }
                        )
                    }
                }
            }

            // Section 4: Theme
            item {
                SettingsTactileSection(title = "Оформление", accent = Color(0xFFA78BFA)) {
                    EngTapSegmentedControl(
                        options = ThemeMode.entries,
                        selected = settings.darkThemeMode,
                        label = { it.labelRu },
                        onSelect = { viewModel.setThemeMode(it) },
                        activeContainerColor = Color(0xFFA78BFA),
                        activeContentColor = Color(0xFF1F1240),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Section 5: Auto-updates via GitHub Releases
            item {
                val badgeText: String
                val badgeColor: Color
                when (val s = updateState) {
                    is UpdateState.Idle -> {
                        badgeText = "v${BuildConfig.VERSION_NAME}"
                        badgeColor = EngTapSecondary
                    }
                    is UpdateState.Checking -> {
                        badgeText = "Проверка…"
                        badgeColor = EngTapSecondary
                    }
                    is UpdateState.UpToDate -> {
                        badgeText = "Актуально"
                        badgeColor = EngTapPrimary
                    }
                    is UpdateState.Available -> {
                        badgeText = "Есть ${s.release.tagName}"
                        badgeColor = EngTapAmber
                    }
                    is UpdateState.Downloading -> {
                        badgeText = "${(s.progress * 100).toInt()}%"
                        badgeColor = EngTapAmber
                    }
                    is UpdateState.ReadyToInstall -> {
                        badgeText = "Готово"
                        badgeColor = EngTapPrimary
                    }
                    is UpdateState.Error -> {
                        badgeText = "Ошибка"
                        badgeColor = EngTapError
                    }
                }

                SettingsTactileSection(title = "Обновления приложения", accent = EngTapPrimary) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("EngTap v${BuildConfig.VERSION_NAME}", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                            Text(
                                text = when (val s = updateState) {
                                    is UpdateState.UpToDate -> "У тебя последняя версия"
                                    is UpdateState.Available -> "Доступна версия ${s.release.tagName}"
                                    is UpdateState.Downloading -> "Скачиваю ${s.release.tagName}… ${(s.progress * 100).toInt()}%"
                                    is UpdateState.ReadyToInstall -> "Версия ${s.release.tagName} скачана и готова к установке"
                                    is UpdateState.Error -> s.message
                                    is UpdateState.Checking -> "Проверяю GitHub Releases…"
                                    is UpdateState.Idle -> "Обновления приходят из GitHub Releases"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (updateState is UpdateState.Error) EngTapError else Color(0xFF94A3B8)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        EngTapBadge(text = badgeText, color = badgeColor)
                    }

                    if (updateState is UpdateState.Downloading) {
                        val dl = updateState as UpdateState.Downloading
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { dl.progress },
                            color = EngTapPrimary,
                            trackColor = Color(0xFF232C38),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    SettingsSwitchRow(
                        title = "Автоматически загружать обновления",
                        subtitle = "При запуске сам проверяет и скачивает новый APK",
                        checked = settings.autoUpdateEnabled,
                        onCheckedChange = { viewModel.setAutoUpdateEnabled(it) }
                    )

                    Spacer(Modifier.height(12.dp))
                    when (val s = updateState) {
                        is UpdateState.ReadyToInstall -> {
                            TactileButton(
                                text = "УСТАНОВИТЬ ${s.release.tagName}",
                                leadingIcon = Icons.Rounded.SystemUpdate,
                                containerColor = EngTapPrimary,
                                modifier = Modifier.fillMaxWidth(),
                                height = 44.dp,
                                onClick = {
                                    val started = viewModel.installUpdate(context)
                                    if (!started && !viewModel.canInstallUpdates()) {
                                        pendingInstallAfterPermission = true
                                    }
                                }
                            )
                        }
                        is UpdateState.Available -> {
                            TactileButton(
                                text = "СКАЧАТЬ ${s.release.tagName}",
                                leadingIcon = Icons.Rounded.Download,
                                containerColor = EngTapAmber,
                                contentColor = Color(0xFF2D1900),
                                modifier = Modifier.fillMaxWidth(),
                                height = 44.dp,
                                onClick = { viewModel.downloadAvailableUpdate() }
                            )
                        }
                        is UpdateState.Checking, is UpdateState.Downloading -> {
                            TactileButton(
                                text = if (s is UpdateState.Checking) "ПРОВЕРЯЮ…" else "ЗАГРУЗКА…",
                                enabled = false,
                                modifier = Modifier.fillMaxWidth(),
                                height = 44.dp,
                                onClick = {}
                            )
                        }
                        else -> {
                            TactileButton(
                                text = "ПРОВЕРИТЬ ОБНОВЛЕНИЯ",
                                leadingIcon = Icons.Rounded.SystemUpdate,
                                containerColor = EngTapSecondary,
                                contentColor = Color(0xFF082F49),
                                modifier = Modifier.fillMaxWidth(),
                                height = 44.dp,
                                onClick = { viewModel.checkForUpdatesNow() }
                            )
                        }
                    }
                }
            }

            // Section 6: Backup preview
            item {
                SettingsTactileSection(title = "Резервное копирование", accent = EngTapSecondary) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = EngTapSecondary, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Локально (Room SQLite)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                            Text("Автобэкап в Google Drive AppData — на следующем этапе.", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF94A3B8))
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(10.dp)) }
        }
    }

    if (showAppsDialog) {
        InstalledAppsDialog(
            apps = installedApps,
            allowedPackages = settings.overlayAllowedPackages,
            onToggle = { pkg -> viewModel.toggleAllowedPackage(pkg) },
            onDismiss = { showAppsDialog = false }
        )
    }

    if (showCategoriesDialog) {
        CategoriesManagementDialog(
            categories = categories,
            onAdd = { name, emoji -> viewModel.addCustomCategory(name, emoji) },
            onDelete = { cat -> viewModel.deleteCustomCategory(cat) },
            onDismiss = { showCategoriesDialog = false }
        )
    }
}

@Composable
private fun InstalledAppsDialog(
    apps: List<InstalledAppItem>,
    allowedPackages: Set<String>,
    onToggle: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    val filtered = remember(apps, search) {
        val q = search.trim().lowercase()
        if (q.isBlank()) apps else apps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Где показывать искру ✦", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Поиск приложения…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (apps.isEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        repeat(5) { AppListSkeletonRow() }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filtered, key = { it.packageName }) { app ->
                            val checked = app.packageName in allowedPackages
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggle(app.packageName) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = checked, onCheckedChange = { onToggle(app.packageName) })
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(app.label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Text(app.packageName, fontSize = 11.sp, color = Color(0xFF94A3B8))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Готово") }
        }
    )
}

@Composable
private fun SettingsTactileSection(title: String, accent: Color, content: @Composable () -> Unit) {
    TactileCard(modifier = Modifier.fillMaxWidth(), borderColor = accent.copy(alpha = 0.28f), lipHeight = 3.dp) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = accent)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF94A3B8))
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun CategoriesManagementDialog(
    categories: List<CategoryWithCount>,
    onAdd: (String, String) -> Unit,
    onDelete: (CategoryWithCount) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    var newEmoji by remember { mutableStateOf("🏷️") }
    var nameError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Категории (${categories.size})", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newEmoji,
                        onValueChange = { newEmoji = it.take(4) },
                        label = { Text("😀") },
                        singleLine = true,
                        modifier = Modifier.width(68.dp)
                    )
                    OutlinedTextField(
                        value = newName,
                        onValueChange = {
                            newName = it
                            nameError = null
                        },
                        label = { Text("Новая категория") },
                        isError = nameError != null,
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            val trimmed = newName.trim()
                            when {
                                trimmed.isBlank() -> nameError = "Введите название категории"
                                categories.any { it.name.equals(trimmed, ignoreCase = true) } ->
                                    nameError = "Такая категория уже существует"
                                else -> {
                                    onAdd(trimmed, newEmoji)
                                    newName = ""
                                    newEmoji = "🏷️"
                                    nameError = null
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Добавить", tint = EngTapPrimary)
                    }
                }
                if (nameError != null) {
                    Text(
                        text = nameError.orEmpty(),
                        color = EngTapError,
                        fontSize = 12.sp
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(categories, key = { it.id }) { cat ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(cat.iconEmoji)
                                Spacer(Modifier.width(8.dp))
                                Text("${cat.name} (${cat.wordCount})", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                if (!cat.isDefault) {
                                    IconButton(onClick = { onDelete(cat) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Удалить", tint = EngTapError, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Готово") }
        }
    )
}
