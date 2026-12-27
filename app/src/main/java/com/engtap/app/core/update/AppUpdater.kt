package com.engtap.app.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.engtap.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val htmlUrl: String
)

sealed class UpdateState {
    data object Idle : UpdateState()
    data object Checking : UpdateState()
    data class UpToDate(val checkedAtMillis: Long) : UpdateState()
    data class Available(val release: AppReleaseInfo) : UpdateState()
    data class Downloading(val release: AppReleaseInfo, val progress: Float) : UpdateState()
    data class ReadyToInstall(val release: AppReleaseInfo, val apkFile: File) : UpdateState()
    data class Error(val message: String) : UpdateState()
}

/**
 * Pure Kotlin semantic-ish version comparator (100% unit-testable).
 */
object VersionComparator {
    fun normalize(raw: String): List<Int> {
        val cleaned = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
            .trim()
        if (cleaned.isEmpty()) return listOf(0)
        return cleaned.split('.').map { part ->
            part.filter { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    fun isNewer(remoteTag: String, currentVersion: String): Boolean {
        val remoteParts = normalize(remoteTag)
        val currentParts = normalize(currentVersion)
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }
}

/**
 * Pure Kotlin parser for GitHub Releases API JSON responses (100% unit-testable).
 */
object GitHubReleaseParser {
    fun parse(jsonBody: String): AppReleaseInfo? {
        return runCatching {
            val obj = JSONObject(jsonBody)
            if (obj.optBoolean("draft", false)) return null
            val tagName = obj.optString("tag_name", "").trim()
            if (tagName.isBlank()) return null

            val assets = obj.optJSONArray("assets") ?: return null
            var apkUrl: String? = null
            var apkSize = 0L
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    val url = asset.optString("browser_download_url", "").trim()
                    if (url.isNotBlank()) {
                        apkUrl = url
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
            }
            val downloadUrl = apkUrl ?: return null
            val versionName = tagName.removePrefix("v").removePrefix("V").trim()
            val title = obj.optString("name", "").trim().ifBlank { "EngTap $tagName" }
            val body = obj.optString("body", "").trim()
            val htmlUrl = obj.optString("html_url", "").trim()

            AppReleaseInfo(
                tagName = tagName,
                versionName = versionName,
                title = title,
                releaseNotes = body,
                apkDownloadUrl = downloadUrl,
                apkSizeBytes = apkSize,
                htmlUrl = htmlUrl
            )
        }.getOrNull()
    }
}

/**
 * Checks GitHub Releases for newer APK versions, downloads them into app cache,
 * and hands off installation to Android's package installer via FileProvider.
 */
class AppUpdateManager(
    private val context: Context,
    private val githubRepo: String = BuildConfig.GITHUB_REPO,
    private val currentVersion: String = BuildConfig.VERSION_NAME
) {
    private val appContext = context.applicationContext
    private val opMutex = Mutex()

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val _dismissedTag = MutableStateFlow<String?>(null)
    val dismissedTag: StateFlow<String?> = _dismissedTag.asStateFlow()

    private fun updatesDir(): File {
        return File(appContext.cacheDir, "updates").apply { mkdirs() }
    }

    private fun clearUpdatesCache() {
        runCatching {
            updatesDir().listFiles()?.forEach { it.delete() }
        }
    }

    suspend fun checkForUpdates(
        autoDownload: Boolean,
        silentIfError: Boolean = false
    ) {
        if (!opMutex.tryLock()) return
        try {
            if (!silentIfError) {
                _state.value = UpdateState.Checking
            }
            val release = withContext(Dispatchers.IO) {
                val request = Request.Builder()
                    .url("https://api.github.com/repos/$githubRepo/releases/latest")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "EngTap-Android/$currentVersion")
                    .build()

                client.newCall(request).execute().use { response ->
                    when {
                        response.code == 404 -> Result.success(null)
                        !response.isSuccessful -> Result.failure(
                            IllegalStateException("GitHub API вернул код ${response.code}")
                        )

                        else -> {
                            val body = response.body?.string().orEmpty()
                            Result.success(GitHubReleaseParser.parse(body))
                        }
                    }
                }
            }.getOrElse { err ->
                if (!silentIfError) {
                    _state.value = UpdateState.Error(
                        err.message ?: "Не удалось проверить обновления"
                    )
                }
                return
            }

            if (release == null || !VersionComparator.isNewer(release.versionName, currentVersion)) {
                clearUpdatesCache()
                _state.value = UpdateState.UpToDate(System.currentTimeMillis())
                return
            }

            val cachedApk = File(updatesDir(), "engtap-${sanitizeFilePart(release.versionName)}.apk")
            val cachedValid = cachedApk.isFile && cachedApk.length() > 0L &&
                (release.apkSizeBytes <= 0L || cachedApk.length() == release.apkSizeBytes)

            if (cachedValid) {
                _state.value = UpdateState.ReadyToInstall(release, cachedApk)
                return
            }

            if (autoDownload) {
                downloadReleaseInternal(release)
            } else {
                _state.value = UpdateState.Available(release)
            }
        } finally {
            opMutex.unlock()
        }
    }

    suspend fun downloadRelease(release: AppReleaseInfo) {
        if (!opMutex.tryLock()) return
        try {
            downloadReleaseInternal(release)
        } finally {
            opMutex.unlock()
        }
    }

    private suspend fun downloadReleaseInternal(release: AppReleaseInfo) {
        _state.value = UpdateState.Downloading(release, 0f)
        val dir = updatesDir()
        val finalFile = File(dir, "engtap-${sanitizeFilePart(release.versionName)}.apk")
        val partFile = File(dir, "${finalFile.name}.part")

        val result = withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(release.apkDownloadUrl)
                    .header("User-Agent", "EngTap-Android/$currentVersion")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Ошибка загрузки APK (${response.code})")
                    }
                    val body = response.body ?: throw IllegalStateException("Пустой ответ сервера")
                    val totalBytes = if (body.contentLength() > 0L) body.contentLength() else release.apkSizeBytes

                    dir.listFiles()?.forEach { file ->
                        if (file.absolutePath != partFile.absolutePath && file.absolutePath != finalFile.absolutePath) {
                            file.delete()
                        }
                    }

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var downloaded = 0L
                            var lastEmitProgress = -1f
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (totalBytes > 0L) {
                                    val progress = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    if (progress - lastEmitProgress >= 0.02f || progress >= 1f) {
                                        lastEmitProgress = progress
                                        _state.value = UpdateState.Downloading(release, progress)
                                    }
                                }
                            }
                            output.flush()
                        }
                    }

                    if (finalFile.exists()) finalFile.delete()
                    if (!partFile.renameTo(finalFile)) {
                        partFile.copyTo(finalFile, overwrite = true)
                        partFile.delete()
                    }
                    finalFile
                }
            }
        }

        result
            .onSuccess { apkFile ->
                _state.value = UpdateState.ReadyToInstall(release, apkFile)
            }
            .onFailure { err ->
                runCatching { partFile.delete() }
                _state.value = UpdateState.Error(err.message ?: "Не удалось скачать обновление")
            }
    }

    fun canInstallPackages(): Boolean {
        return appContext.packageManager.canRequestPackageInstalls()
    }

    fun installReadyApk(activityContext: Context): Boolean {
        val ready = _state.value as? UpdateState.ReadyToInstall ?: return false
        if (!ready.apkFile.isFile) {
            _state.value = UpdateState.Available(ready.release)
            return false
        }

        if (!canInstallPackages()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activityContext.startActivity(settingsIntent)
            return false
        }

        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            ready.apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        activityContext.startActivity(installIntent)
        return true
    }

    fun dismissPrompt(tagName: String) {
        _dismissedTag.value = tagName
    }

    private fun sanitizeFilePart(raw: String): String {
        return raw.replace(Regex("[^A-Za-z0-9._-]"), "_")
    }
}
