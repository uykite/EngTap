package com.engtap.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.engtap.app.EngTapApplication
import com.engtap.app.core.update.UpdateState
import com.engtap.app.ui.components.EngTapBottomBar
import com.engtap.app.ui.dictionary.DictionaryScreen
import com.engtap.app.ui.dictionary.DictionaryViewModel
import com.engtap.app.ui.practice.PracticeScreen
import com.engtap.app.ui.practice.PracticeViewModel
import com.engtap.app.ui.settings.SettingsScreen
import com.engtap.app.ui.settings.SettingsViewModel
import com.engtap.app.ui.teacher.AiTeacherScreen
import com.engtap.app.ui.teacher.AiTeacherViewModel
import com.engtap.app.ui.theme.EngTapPrimary
import com.engtap.app.ui.theme.EngTapTheme

enum class EngTapTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    PRACTICE("practice", "Тренировка", Icons.Rounded.FitnessCenter),
    DICTIONARY("dictionary", "Словарь", Icons.AutoMirrored.Rounded.MenuBook),
    TEACHER("teacher", "ИИ-Учитель", Icons.Rounded.AutoAwesome),
    SETTINGS("settings", "Настройки", Icons.Rounded.Settings)
}

@Composable
fun EngTapApp(app: EngTapApplication) {
    val settings by app.settingsRepository.settingsFlow.collectAsStateWithLifecycle(
        initialValue = com.engtap.app.data.preferences.AppSettings()
    )
    val updateState by app.appUpdateManager.state.collectAsStateWithLifecycle()
    val dismissedTag by app.appUpdateManager.dismissedTag.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    var isTrainingSessionActive by remember { mutableStateOf(false) }
    var pendingInstallAfterPermission by remember { mutableStateOf(false) }

    // Automatically check and download newer GitHub release on app launch
    LaunchedEffect(Unit) {
        val currentSettings = app.settingsRepository.getSettings()
        if (currentSettings.autoUpdateEnabled) {
            app.appUpdateManager.checkForUpdates(autoDownload = true, silentIfError = true)
        }
    }

    // Resume APK install automatically after user grants unknown-app-sources permission
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && pendingInstallAfterPermission) {
                if (app.appUpdateManager.canInstallPackages()) {
                    pendingInstallAfterPermission = false
                    app.appUpdateManager.installReadyApk(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    EngTapTheme(themeMode = settings.darkThemeMode) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = if (isTrainingSessionActive) {
                WindowInsets(0, 0, 0, 0)
            } else {
                ScaffoldDefaults.contentWindowInsets
            },
            bottomBar = {
                if (!isTrainingSessionActive) {
                    EngTapBottomBar(
                        currentRoute = currentRoute,
                        onSelectTab = { tab ->
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = EngTapTab.PRACTICE.route,
                modifier = Modifier.padding(innerPadding),
                enterTransition = { fadeIn(animationSpec = tween(150, easing = FastOutSlowInEasing)) },
                exitTransition = { fadeOut(animationSpec = tween(150, easing = FastOutSlowInEasing)) },
                popEnterTransition = { fadeIn(animationSpec = tween(150, easing = FastOutSlowInEasing)) },
                popExitTransition = { fadeOut(animationSpec = tween(150, easing = FastOutSlowInEasing)) }
            ) {
                composable(EngTapTab.PRACTICE.route) {
                    val vm: PracticeViewModel = viewModel(
                        factory = PracticeViewModel.Factory(
                            vocabRepository = app.vocabRepository,
                            settingsRepository = app.settingsRepository,
                            mlKitTranslator = app.mlKitTranslator,
                            ttsManager = app.ttsManager,
                            aiTeacherEngine = app.aiTeacherEngine
                        )
                    )
                    PracticeScreen(
                        viewModel = vm,
                        onSessionActiveChanged = { isTrainingSessionActive = it },
                        onNavigateToDictionary = {
                            navController.navigate(EngTapTab.DICTIONARY.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }

                composable(EngTapTab.DICTIONARY.route) {
                    val vm: DictionaryViewModel = viewModel(
                        factory = DictionaryViewModel.Factory(
                            vocabRepository = app.vocabRepository,
                            hybridTranslator = app.hybridTranslator,
                            aiTeacherEngine = app.aiTeacherEngine,
                            ttsManager = app.ttsManager
                        )
                    )
                    DictionaryScreen(viewModel = vm)
                }

                composable(EngTapTab.TEACHER.route) {
                    val vm: AiTeacherViewModel = viewModel(
                        factory = AiTeacherViewModel.Factory(
                            aiTeacherEngine = app.aiTeacherEngine,
                            vocabRepository = app.vocabRepository
                        )
                    )
                    AiTeacherScreen(viewModel = vm)
                }

                composable(EngTapTab.SETTINGS.route) {
                    val vm: SettingsViewModel = viewModel(
                        factory = SettingsViewModel.Factory(
                            settingsRepository = app.settingsRepository,
                            vocabRepository = app.vocabRepository,
                            mlKitTranslator = app.mlKitTranslator,
                            hybridTranslator = app.hybridTranslator,
                            appUpdateManager = app.appUpdateManager
                        )
                    )
                    SettingsScreen(viewModel = vm)
                }
            }
        }

        val readyUpdate = updateState as? UpdateState.ReadyToInstall
        if (readyUpdate != null && dismissedTag != readyUpdate.release.tagName && !isTrainingSessionActive) {
            val needsPermission = !app.appUpdateManager.canInstallPackages()
            AlertDialog(
                onDismissRequest = { app.appUpdateManager.dismissPrompt(readyUpdate.release.tagName) },
                containerColor = Color(0xFF161C24),
                title = {
                    Text(
                        text = "Доступно обновление ${readyUpdate.release.tagName}",
                        fontWeight = FontWeight.ExtraBold
                    )
                },
                text = {
                    Column {
                        if (readyUpdate.release.releaseNotes.isNotBlank()) {
                            Text(
                                text = readyUpdate.release.releaseNotes.take(400),
                                color = Color(0xFFCBD5E1),
                                fontSize = 13.5.sp
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                        Text(
                            text = if (needsPermission) {
                                "APK уже скачан. Разреши установку из EngTap один раз, и обновление запустится автоматически."
                            } else {
                                "Новая версия уже скачана и готова к установке. Все твои слова и прогресс сохранятся."
                            },
                            color = Color(0xFF94A3B8),
                            fontSize = 12.5.sp
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val started = app.appUpdateManager.installReadyApk(context)
                            if (!started && !app.appUpdateManager.canInstallPackages()) {
                                pendingInstallAfterPermission = true
                            }
                        }
                    ) {
                        Text(
                            text = if (needsPermission) "Разрешить и установить" else "Установить",
                            color = EngTapPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { app.appUpdateManager.dismissPrompt(readyUpdate.release.tagName) }) {
                        Text("Позже", color = Color(0xFF94A3B8))
                    }
                }
            )
        }
    }
}
