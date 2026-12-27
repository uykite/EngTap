package com.engtap.app.ui.settings

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.engtap.app.core.translation.HybridTranslator
import com.engtap.app.core.translation.MlKitTranslator
import com.engtap.app.core.update.AppUpdateManager
import com.engtap.app.core.update.UpdateState
import com.engtap.app.data.local.dao.CategoryWithCount
import com.engtap.app.data.local.entity.CategoryEntity
import com.engtap.app.data.preferences.AppSettings
import com.engtap.app.data.preferences.OverlayVisibilityMode
import com.engtap.app.data.preferences.SettingsRepository
import com.engtap.app.data.preferences.ThemeMode
import com.engtap.app.data.preferences.TranslatorMode
import com.engtap.app.data.repository.VocabRepository
import com.engtap.app.overlay.OverlayStateHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class InstalledAppItem(
    val packageName: String,
    val label: String
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val vocabRepository: VocabRepository,
    private val mlKitTranslator: MlKitTranslator,
    private val hybridTranslator: HybridTranslator,
    private val appUpdateManager: AppUpdateManager
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val updateState: StateFlow<UpdateState> = appUpdateManager.state

    val categories: StateFlow<List<CategoryWithCount>> = vocabRepository
        .observeCategoriesWithCounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val isServiceRunning: StateFlow<Boolean> = OverlayStateHolder.isServiceRunning

    private val _isAccessibilityEnabled = MutableStateFlow(false)
    val isAccessibilityEnabled: StateFlow<Boolean> = _isAccessibilityEnabled.asStateFlow()

    private val _isMlKitDownloaded = MutableStateFlow(false)
    val isMlKitDownloaded: StateFlow<Boolean> = _isMlKitDownloaded.asStateFlow()

    private val _isModelBusy = MutableStateFlow(false)
    val isModelBusy: StateFlow<Boolean> = _isModelBusy.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppItem>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppItem>> = _installedApps.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _deepLTestResult = MutableStateFlow<String?>(null)
    val deepLTestResult: StateFlow<String?> = _deepLTestResult.asStateFlow()

    init {
        refreshModelStatus()
    }

    fun refreshStatus(context: Context) {
        _isAccessibilityEnabled.value = OverlayStateHolder.isAccessibilityServiceEnabled(context)
        refreshModelStatus()
    }

    fun loadInstalledApps(context: Context) {
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) {
                val pm = context.packageManager
                val intent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                }
                val priority = setOf(
                    "com.twitter.android",
                    "com.twitter.android.lite",
                    "com.x.android",
                    "org.telegram.messenger",
                    "com.android.chrome",
                    "com.reddit.frontpage",
                    "com.google.android.youtube"
                )
                pm.queryIntentActivities(intent, 0)
                    .mapNotNull { info ->
                        val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                        if (pkg == context.packageName) return@mapNotNull null
                        val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
                        InstalledAppItem(pkg, label)
                    }
                    .distinctBy { it.packageName }
                    .sortedWith(
                        compareByDescending<InstalledAppItem> { it.packageName in priority }
                            .thenBy { it.label.lowercase() }
                    )
            }
            _installedApps.value = apps
        }
    }

    private fun refreshModelStatus() {
        viewModelScope.launch {
            _isMlKitDownloaded.value = mlKitTranslator.isModelDownloaded()
        }
    }

    fun setOverlayEnabledInApp(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setOverlayEnabledInApp(enabled) }
    }

    fun setOverlayVisibilityMode(mode: OverlayVisibilityMode) {
        viewModelScope.launch {
            settingsRepository.setOverlayVisibilityMode(mode)
            if (!settings.value.overlayEnabledInApp) {
                settingsRepository.setOverlayEnabledInApp(true)
            }
        }
    }

    fun toggleAllowedPackage(pkg: String) {
        viewModelScope.launch {
            val current = settings.value.overlayAllowedPackages
            val updated = if (pkg in current) current - pkg else current + pkg
            settingsRepository.setOverlayAllowedPackages(updated)
        }
    }

    fun setAutoSaveOverlay(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoSaveOverlay(enabled) }
    }

    fun setTranslatorMode(mode: TranslatorMode) {
        viewModelScope.launch { settingsRepository.setTranslatorMode(mode) }
    }

    fun setDeepLApiKey(key: String) {
        viewModelScope.launch { settingsRepository.setDeepLApiKey(key) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setAutoUpdateEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoUpdateEnabled(enabled) }
    }

    fun checkForUpdatesNow() {
        viewModelScope.launch {
            appUpdateManager.checkForUpdates(autoDownload = true, silentIfError = false)
        }
    }

    fun downloadAvailableUpdate() {
        val available = updateState.value as? UpdateState.Available ?: return
        viewModelScope.launch {
            appUpdateManager.downloadRelease(available.release)
        }
    }

    fun canInstallUpdates(): Boolean = appUpdateManager.canInstallPackages()

    fun installUpdate(context: Context): Boolean {
        return appUpdateManager.installReadyApk(context)
    }

    fun downloadMlKitModel() {
        if (_isModelBusy.value) return
        viewModelScope.launch {
            _isModelBusy.value = true
            _statusBanner.value = "Загрузка модели EN→RU (~30 МБ)…"
            mlKitTranslator.ensureModelDownloaded()
                .onSuccess {
                    _isMlKitDownloaded.value = true
                    _statusBanner.value = "Модель ML Kit успешно загружена"
                }
                .onFailure { err ->
                    _statusBanner.value = "Ошибка загрузки: ${err.message ?: "проверьте сеть"}"
                }
            _isModelBusy.value = false
        }
    }

    fun testDeepL(apiKey: String) {
        if (apiKey.isBlank()) {
            _deepLTestResult.value = "Сначала введите API-ключ DeepL"
            return
        }
        viewModelScope.launch {
            _deepLTestResult.value = "Проверяю DeepL…"
            settingsRepository.setDeepLApiKey(apiKey)
            hybridTranslator.testDeepL(apiKey, "That tweet is spot on.")
                .onSuccess { translated ->
                    _deepLTestResult.value = "✓ Работает: «$translated»"
                }
                .onFailure { err ->
                    _deepLTestResult.value = "✗ Ошибка: ${err.message ?: "неверный ключ или сеть"}"
                }
        }
    }

    fun addCustomCategory(name: String, emoji: String) {
        viewModelScope.launch {
            vocabRepository.addCustomCategory(name, emoji)
                .onSuccess { _statusBanner.value = "Категория «${name.trim()}» добавлена" }
                .onFailure { err -> _statusBanner.value = err.message ?: "Не удалось добавить" }
        }
    }

    fun deleteCustomCategory(category: CategoryWithCount) {
        viewModelScope.launch {
            val entity = CategoryEntity(
                id = category.id,
                name = category.name,
                iconEmoji = category.iconEmoji,
                colorHex = category.colorHex,
                isDefault = category.isDefault,
                sortOrder = category.sortOrder
            )
            vocabRepository.deleteCustomCategory(entity)
                .onSuccess { _statusBanner.value = "Категория удалена, слова перенесены в «Общее»" }
                .onFailure { err -> _statusBanner.value = err.message }
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val vocabRepository: VocabRepository,
        private val mlKitTranslator: MlKitTranslator,
        private val hybridTranslator: HybridTranslator,
        private val appUpdateManager: AppUpdateManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                settingsRepository = settingsRepository,
                vocabRepository = vocabRepository,
                mlKitTranslator = mlKitTranslator,
                hybridTranslator = hybridTranslator,
                appUpdateManager = appUpdateManager
            ) as T
        }
    }
}
