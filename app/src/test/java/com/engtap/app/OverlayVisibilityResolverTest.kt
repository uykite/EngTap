package com.engtap.app

import com.engtap.app.data.preferences.OverlayVisibilityMode
import com.engtap.app.overlay.OverlayVisibilityResolver
import com.engtap.app.overlay.OverlayVisibilityResolver.WindowCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayVisibilityResolverTest {

    @Test
    fun shouldShowBubble_selectedApps_showsOnlyInTwitterOrX() {
        val allowed = setOf("com.twitter.android", "com.twitter.android.lite", "com.x.android")

        assertTrue(
            OverlayVisibilityResolver.shouldShowBubble(
                overlayEnabledInApp = true,
                isCaptureShowing = false,
                mode = OverlayVisibilityMode.SELECTED_APPS,
                allowedPackages = allowed,
                currentForegroundPackage = "com.twitter.android"
            )
        )
        assertTrue(
            OverlayVisibilityResolver.shouldShowBubble(
                overlayEnabledInApp = true,
                isCaptureShowing = false,
                mode = OverlayVisibilityMode.SELECTED_APPS,
                allowedPackages = allowed,
                currentForegroundPackage = "com.twitter.android.lite"
            )
        )
        assertFalse(
            OverlayVisibilityResolver.shouldShowBubble(
                overlayEnabledInApp = true,
                isCaptureShowing = false,
                mode = OverlayVisibilityMode.SELECTED_APPS,
                allowedPackages = allowed,
                currentForegroundPackage = "com.instagram.android"
            )
        )
        assertFalse(
            OverlayVisibilityResolver.shouldShowBubble(
                overlayEnabledInApp = true,
                isCaptureShowing = true,
                mode = OverlayVisibilityMode.ALWAYS,
                allowedPackages = allowed,
                currentForegroundPackage = "com.twitter.android"
            )
        )
    }

    @Test
    fun isTransientSystemPackage_ignoresKeyboardsAndSystemUiOnly() {
        assertTrue(OverlayVisibilityResolver.isTransientSystemPackage("com.android.systemui"))
        assertTrue(OverlayVisibilityResolver.isTransientSystemPackage("com.google.android.inputmethod.latin"))
        assertTrue(OverlayVisibilityResolver.isTransientSystemPackage("android"))
        assertFalse(OverlayVisibilityResolver.isTransientSystemPackage("com.engtap.app"))
        assertFalse(OverlayVisibilityResolver.isTransientSystemPackage("com.twitter.android"))
        assertTrue(OverlayVisibilityResolver.isOwnOrTransientPackage("com.engtap.app", "com.engtap.app"))
    }

    @Test
    fun resolveForegroundPackage_picksActiveFocusedAppOverOverlayAndPip() {
        val windows = listOf(
            WindowCandidate("com.android.systemui", isApplicationWindow = false, isActive = false, isFocused = false, layer = 5),
            WindowCandidate("com.engtap.app", isApplicationWindow = false, isActive = false, isFocused = false, layer = 4),
            WindowCandidate("com.google.android.youtube", isApplicationWindow = true, isActive = true, isFocused = true, isPictureInPicture = true, layer = 3),
            WindowCandidate("com.twitter.android", isApplicationWindow = true, isActive = true, isFocused = true, layer = 2),
            WindowCandidate("com.google.android.apps.nexuslauncher", isApplicationWindow = true, isActive = false, isFocused = false, layer = 1)
        )

        val resolved = OverlayVisibilityResolver.resolveForegroundPackage(
            windows = windows,
            rootInActiveWindowPackage = "com.android.systemui",
            eventPackageName = null,
            allowEventPackageFallback = false,
            ownPackage = "com.engtap.app",
            previousForegroundPackage = "com.google.android.apps.nexuslauncher"
        )
        assertEquals("com.twitter.android", resolved)
    }

    @Test
    fun resolveForegroundPackage_recognizesOwnAppWindow() {
        val windows = listOf(
            WindowCandidate("com.engtap.app", isApplicationWindow = true, isActive = true, isFocused = true, layer = 2),
            WindowCandidate("com.twitter.android", isApplicationWindow = true, isActive = false, isFocused = false, layer = 1)
        )

        val resolved = OverlayVisibilityResolver.resolveForegroundPackage(
            windows = windows,
            rootInActiveWindowPackage = "com.engtap.app",
            eventPackageName = null,
            allowEventPackageFallback = false,
            ownPackage = "com.engtap.app",
            previousForegroundPackage = "com.twitter.android"
        )
        assertEquals("com.engtap.app", resolved)
    }

    @Test
    fun resolveForegroundPackage_fallsBackToRootThenEventWhenAllowed() {
        val fromRoot = OverlayVisibilityResolver.resolveForegroundPackage(
            windows = emptyList(),
            rootInActiveWindowPackage = "com.twitter.android",
            eventPackageName = "com.android.systemui",
            allowEventPackageFallback = true,
            ownPackage = "com.engtap.app",
            previousForegroundPackage = "com.google.android.apps.nexuslauncher"
        )
        assertEquals("com.twitter.android", fromRoot)

        val fromEvent = OverlayVisibilityResolver.resolveForegroundPackage(
            windows = emptyList(),
            rootInActiveWindowPackage = "com.android.systemui",
            eventPackageName = "com.twitter.android",
            allowEventPackageFallback = true,
            ownPackage = "com.engtap.app",
            previousForegroundPackage = "com.google.android.apps.nexuslauncher"
        )
        assertEquals("com.twitter.android", fromEvent)

        val retainedWhenFallbackDisallowed = OverlayVisibilityResolver.resolveForegroundPackage(
            windows = emptyList(),
            rootInActiveWindowPackage = "com.android.systemui",
            eventPackageName = "com.twitter.android",
            allowEventPackageFallback = false,
            ownPackage = "com.engtap.app",
            previousForegroundPackage = "com.google.android.apps.nexuslauncher"
        )
        assertEquals("com.google.android.apps.nexuslauncher", retainedWhenFallbackDisallowed)

        val retainedForOwnEventFallback = OverlayVisibilityResolver.resolveForegroundPackage(
            windows = emptyList(),
            rootInActiveWindowPackage = "com.android.systemui",
            eventPackageName = "com.engtap.app",
            allowEventPackageFallback = true,
            ownPackage = "com.engtap.app",
            previousForegroundPackage = "com.twitter.android"
        )
        assertEquals("com.twitter.android", retainedForOwnEventFallback)
    }

    @Test
    fun resolveForegroundPackage_ignoresTransientAndKeepsPrevious() {
        val resolved = OverlayVisibilityResolver.resolveForegroundPackage(
            windows = listOf(
                WindowCandidate("com.google.android.inputmethod.latin", isApplicationWindow = true, isActive = true, isFocused = true, layer = 3)
            ),
            rootInActiveWindowPackage = "com.android.systemui",
            eventPackageName = "com.google.android.permissioncontroller",
            allowEventPackageFallback = true,
            ownPackage = "com.engtap.app",
            previousForegroundPackage = "com.twitter.android"
        )
        assertEquals("com.twitter.android", resolved)
    }
}
