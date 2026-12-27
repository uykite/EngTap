package com.engtap.app.overlay

import com.engtap.app.data.preferences.OverlayVisibilityMode

/**
 * Pure Kotlin visibility policy for the floating spark pill (100% unit-testable).
 * Ensures the pill appears automatically inside X (Twitter) / selected apps and never flickers
 * on keyboards, permission dialogs, or system UI.
 */
object OverlayVisibilityResolver {

    data class WindowCandidate(
        val packageName: String?,
        val isApplicationWindow: Boolean,
        val isActive: Boolean,
        val isFocused: Boolean,
        val isPictureInPicture: Boolean = false,
        val layer: Int = 0
    )

    fun isTransientSystemPackage(pkg: String?): Boolean {
        if (pkg.isNullOrBlank()) return true
        val lower = pkg.lowercase()
        return lower.startsWith("com.android.systemui") ||
            lower.startsWith("com.google.android.permissioncontroller") ||
            lower.startsWith("com.android.permissioncontroller") ||
            lower.contains("inputmethod") ||
            lower.contains("keyboard") ||
            lower == "android"
    }

    fun isOwnOrTransientPackage(pkg: String?, ownPackage: String): Boolean {
        return pkg == ownPackage || isTransientSystemPackage(pkg)
    }

    fun resolveForegroundPackage(
        windows: List<WindowCandidate>,
        rootInActiveWindowPackage: String?,
        eventPackageName: String?,
        allowEventPackageFallback: Boolean,
        ownPackage: String,
        previousForegroundPackage: String?
    ): String? {
        val appWindows = windows.filter {
            it.isApplicationWindow && !it.isPictureInPicture && !isTransientSystemPackage(it.packageName)
        }
        if (appWindows.isNotEmpty()) {
            val best = appWindows.filter { it.isActive && it.isFocused }.maxByOrNull { it.layer }
                ?: appWindows.filter { it.isActive }.maxByOrNull { it.layer }
                ?: appWindows.filter { it.isFocused }.maxByOrNull { it.layer }
                ?: appWindows.maxByOrNull { it.layer }
            if (best != null) return best.packageName
        }

        if (!isTransientSystemPackage(rootInActiveWindowPackage)) {
            return rootInActiveWindowPackage
        }

        if (allowEventPackageFallback && !isOwnOrTransientPackage(eventPackageName, ownPackage)) {
            return eventPackageName
        }

        return previousForegroundPackage
    }

    fun shouldShowBubble(
        overlayEnabledInApp: Boolean,
        isCaptureShowing: Boolean,
        mode: OverlayVisibilityMode,
        allowedPackages: Set<String>,
        currentForegroundPackage: String?
    ): Boolean {
        if (!overlayEnabledInApp || isCaptureShowing) return false
        return when (mode) {
            OverlayVisibilityMode.ALWAYS -> true
            OverlayVisibilityMode.SELECTED_APPS -> {
                if (currentForegroundPackage.isNullOrBlank()) false
                else currentForegroundPackage in allowedPackages
            }
        }
    }
}
