package com.glasscanvas.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HomeWindowClassifierTest {

    @Before
    fun setUp() {
        HomeScreenGuardTracker.resetForTest()
    }

    @Test
    fun `allows Samsung One UI Home workspace and blocks Apps screen, folders, SystemUI, and other apps`() {
        val oneUiPkg = "com.sec.android.app.launcher"
        val selfPkg = "com.glasscanvas.app"

        assertTrue(
            HomeWindowClassifier.isBareHomeWorkspace(
                packageName = oneUiPkg,
                className = "com.sec.android.app.launcher.activities.LauncherActivity",
                eventText = "Home screen",
                defaultHomePackage = oneUiPkg,
                selfPackage = selfPkg
            )
        )
        assertFalse(
            HomeWindowClassifier.isBareHomeWorkspace(
                packageName = oneUiPkg,
                className = "com.sec.android.app.launcher.activities.LauncherActivity",
                eventText = "Apps screen",
                defaultHomePackage = oneUiPkg,
                selfPackage = selfPkg
            )
        )
        assertFalse(
            HomeWindowClassifier.isBareHomeWorkspace(
                packageName = oneUiPkg,
                className = "com.android.launcher3.folder.FolderDialog",
                eventText = "Work Folder",
                defaultHomePackage = oneUiPkg,
                selfPackage = selfPkg
            )
        )
        assertFalse(
            HomeWindowClassifier.isBareHomeWorkspace(
                packageName = "com.android.systemui",
                className = "com.android.systemui.shade.NotificationShadeWindowView",
                eventText = "Quick Settings",
                defaultHomePackage = oneUiPkg,
                selfPackage = selfPkg
            )
        )
        assertFalse(
            HomeWindowClassifier.isBareHomeWorkspace(
                packageName = "com.android.chrome",
                className = "org.chromium.chrome.browser.ChromeTabbedActivity",
                eventText = "Chrome",
                defaultHomePackage = oneUiPkg,
                selfPackage = selfPkg
            )
        )
        assertFalse(
            HomeWindowClassifier.isBareHomeWorkspace(
                packageName = selfPkg,
                className = "com.glasscanvas.app.ui.sheets.WeatherForecastSheetActivity",
                eventText = "Weather",
                defaultHomePackage = oneUiPkg,
                selfPackage = selfPkg
            )
        )
    }

    @Test
    fun `allows Pixel Launcher workspace and blocks Pixel overview or generic non-home views`() {
        val pixelPkg = "com.google.android.apps.nexuslauncher"
        val selfPkg = "com.glasscanvas.app"

        assertTrue(
            HomeWindowClassifier.isBareHomeWorkspace(
                packageName = pixelPkg,
                className = "com.google.android.apps.nexuslauncher.NexusLauncherActivity",
                eventText = "Home",
                defaultHomePackage = pixelPkg,
                selfPackage = selfPkg
            )
        )
        assertFalse(
            HomeWindowClassifier.isBareHomeWorkspace(
                packageName = pixelPkg,
                className = "com.android.quickstep.RecentsActivity",
                eventText = "Overview",
                defaultHomePackage = pixelPkg,
                selfPackage = selfPkg
            )
        )
        assertTrue(
            HomeWindowClassifier.isBareHomeWorkspace(
                packageName = pixelPkg,
                className = "android.widget.FrameLayout",
                eventText = "Home screen 1 of 3",
                defaultHomePackage = pixelPkg,
                selfPackage = selfPkg
            )
        )
        assertFalse(
            HomeWindowClassifier.isBareHomeWorkspace(
                packageName = pixelPkg,
                className = "android.widget.FrameLayout",
                eventText = "Search your phone",
                defaultHomePackage = pixelPkg,
                selfPackage = selfPkg
            )
        )
    }

    @Test
    fun `tracker fails open when disconnected and enforces 150ms home return settle when connected`() {
        val oneUiPkg = "com.sec.android.app.launcher"
        val selfPkg = "com.glasscanvas.app"

        // Disconnected: fail-open even if window events are reported
        assertFalse(HomeScreenGuardTracker.isServiceConnected())
        HomeScreenGuardTracker.onWindowStateChanged(
            packageName = "com.android.chrome",
            className = "ChromeTabbedActivity",
            eventText = "Chrome",
            defaultHomePackage = oneUiPkg,
            selfPackage = selfPkg,
            nowUptimeMs = 1_000L
        )
        assertFalse(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 1_050L))

        // Connected: non-home window blocks immediately
        HomeScreenGuardTracker.onServiceConnected()
        assertTrue(HomeScreenGuardTracker.isServiceConnected())
        assertFalse(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 2_000L))

        HomeScreenGuardTracker.onWindowStateChanged(
            packageName = oneUiPkg,
            className = "com.sec.android.app.launcher.activities.LauncherActivity",
            eventText = "Apps screen",
            defaultHomePackage = oneUiPkg,
            selfPackage = selfPkg,
            nowUptimeMs = 2_100L
        )
        assertTrue(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 2_200L))

        // Returning to Home enforces 150ms settle window
        HomeScreenGuardTracker.onWindowStateChanged(
            packageName = oneUiPkg,
            className = "com.sec.android.app.launcher.activities.LauncherActivity",
            eventText = "Home screen",
            defaultHomePackage = oneUiPkg,
            selfPackage = selfPkg,
            nowUptimeMs = 3_000L
        )
        assertTrue(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 3_000L))
        assertTrue(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 3_149L))
        assertFalse(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 3_150L))

        // Disconnecting resets and fails open even if last state was non-home
        HomeScreenGuardTracker.onWindowStateChanged(
            packageName = "com.android.systemui",
            className = "NotificationShadeWindowView",
            eventText = "Notification shade",
            defaultHomePackage = oneUiPkg,
            selfPackage = selfPkg,
            nowUptimeMs = 4_000L
        )
        assertTrue(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 4_100L))

        HomeScreenGuardTracker.onServiceDisconnected()
        assertFalse(HomeScreenGuardTracker.isServiceConnected())
        assertFalse(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 4_100L))
    }

    @Test
    fun `selfPackage window state events do not poison home workspace state`() {
        val oneUiPkg = "com.sec.android.app.launcher"
        val selfPkg = "com.glasscanvas.app"

        HomeScreenGuardTracker.onServiceConnected(
            selfPackage = selfPkg,
            defaultHomePackage = oneUiPkg
        )
        assertFalse(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 1_000L))

        // Opening a translucent GlassCanvas sheet must not set onBareHomeWorkspace = false
        HomeScreenGuardTracker.onWindowStateChanged(
            packageName = selfPkg,
            className = "com.glasscanvas.app.ui.sheets.WeatherForecastSheetActivity",
            eventText = "Weather",
            defaultHomePackage = oneUiPkg,
            selfPackage = selfPkg,
            nowUptimeMs = 1_100L
        )
        assertFalse(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 1_100L))
        assertFalse(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 1_250L))
    }

    @Test
    fun `transient systemui block is cleared immediately by live windows when launcher returns to top`() {
        val oneUiPkg = "com.sec.android.app.launcher"
        val selfPkg = "com.glasscanvas.app"

        HomeScreenGuardTracker.onServiceConnected(
            selfPackage = selfPkg,
            defaultHomePackage = oneUiPkg
        )

        // Volume slider / heads-up notification from SystemUI blocks taps
        HomeScreenGuardTracker.onWindowStateChanged(
            packageName = "com.android.systemui",
            className = "com.android.systemui.volume.VolumeDialogImpl",
            eventText = "Volume",
            defaultHomePackage = oneUiPkg,
            selfPackage = selfPkg,
            nowUptimeMs = 2_000L
        )
        assertTrue(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 2_050L))

        // SystemUI overlay dismisses without firing a fresh launcher TYPE_WINDOW_STATE_CHANGED
        HomeScreenGuardTracker.onLiveWindowsUpdated(
            windows = listOf(
                InteractiveWindowSnapshot(
                    packageName = oneUiPkg,
                    title = "One UI Home",
                    isApplicationWindow = true,
                    isInputMethod = false,
                    isFocused = true,
                    layer = 1
                )
            ),
            defaultHomePackage = oneUiPkg,
            selfPackage = selfPkg,
            nowUptimeMs = 2_200L
        )

        // Enforces 150ms settle window after live recovery, then unblocks
        assertTrue(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 2_349L))
        assertFalse(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 2_350L))
    }

    @Test
    fun `launcher subscreen block stays blocked on live launcher window and clears on home return`() {
        val oneUiPkg = "com.sec.android.app.launcher"
        val selfPkg = "com.glasscanvas.app"

        HomeScreenGuardTracker.onServiceConnected(
            selfPackage = selfPkg,
            defaultHomePackage = oneUiPkg
        )

        // Enter One UI App Drawer (blockedByLauncherSubscreen = true)
        HomeScreenGuardTracker.onWindowStateChanged(
            packageName = oneUiPkg,
            className = "com.sec.android.app.launcher.activities.LauncherActivity",
            eventText = "Apps screen",
            defaultHomePackage = oneUiPkg,
            selfPackage = selfPkg,
            nowUptimeMs = 3_000L
        )
        assertTrue(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 3_100L))

        // Live window stack still reports the launcher window without an Apps screen title
        HomeScreenGuardTracker.onLiveWindowsUpdated(
            windows = listOf(
                InteractiveWindowSnapshot(
                    packageName = oneUiPkg,
                    title = "One UI Home",
                    isApplicationWindow = true,
                    isInputMethod = false,
                    isFocused = true,
                    layer = 1
                )
            ),
            defaultHomePackage = oneUiPkg,
            selfPackage = selfPkg,
            nowUptimeMs = 3_200L
        )
        assertTrue(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 3_500L))

        // Explicit Home return clears launcher subscreen block after 150ms settle
        HomeScreenGuardTracker.onWindowStateChanged(
            packageName = oneUiPkg,
            className = "com.sec.android.app.launcher.activities.LauncherActivity",
            eventText = "Home screen",
            defaultHomePackage = oneUiPkg,
            selfPackage = selfPkg,
            nowUptimeMs = 4_000L
        )
        assertTrue(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 4_149L))
        assertFalse(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 4_150L))
    }

    @Test
    fun `evaluateLiveWindows blocks IME and other apps and allows bare launcher workspace`() {
        val oneUiPkg = "com.sec.android.app.launcher"
        val selfPkg = "com.glasscanvas.app"

        // IME open -> blocked
        assertFalse(
            HomeWindowClassifier.evaluateLiveWindows(
                windows = listOf(
                    InteractiveWindowSnapshot(
                        packageName = oneUiPkg,
                        title = "One UI Home",
                        isApplicationWindow = true,
                        isInputMethod = false,
                        isFocused = true,
                        layer = 1
                    ),
                    InteractiveWindowSnapshot(
                        packageName = "com.samsung.android.honeyboard",
                        title = "Samsung Keyboard",
                        isApplicationWindow = false,
                        isInputMethod = true,
                        isFocused = false,
                        layer = 2
                    )
                ),
                defaultHomePackage = oneUiPkg,
                selfPackage = selfPkg
            ) == true
        )

        // Another app focused -> blocked
        assertFalse(
            HomeWindowClassifier.evaluateLiveWindows(
                windows = listOf(
                    InteractiveWindowSnapshot(
                        packageName = oneUiPkg,
                        title = "One UI Home",
                        isApplicationWindow = true,
                        isInputMethod = false,
                        isFocused = false,
                        layer = 1
                    ),
                    InteractiveWindowSnapshot(
                        packageName = "com.android.chrome",
                        title = "Chrome",
                        isApplicationWindow = true,
                        isInputMethod = false,
                        isFocused = true,
                        layer = 2
                    )
                ),
                defaultHomePackage = oneUiPkg,
                selfPackage = selfPkg
            ) == true
        )

        // Bare launcher workspace (even with selfPackage sheet filtered out) -> allowed
        assertTrue(
            HomeWindowClassifier.evaluateLiveWindows(
                windows = listOf(
                    InteractiveWindowSnapshot(
                        packageName = oneUiPkg,
                        title = "One UI Home",
                        isApplicationWindow = true,
                        isInputMethod = false,
                        isFocused = true,
                        layer = 1
                    ),
                    InteractiveWindowSnapshot(
                        packageName = selfPkg,
                        title = "GlassCanvas",
                        isApplicationWindow = true,
                        isInputMethod = false,
                        isFocused = true,
                        layer = 2
                    )
                ),
                defaultHomePackage = oneUiPkg,
                selfPackage = selfPkg
            ) == true
        )
    }

    @Test
    fun `evaluateLauncherSurface classifies One UI Home, App Drawer, Open Folder, Finder, and fallbacks`() {
        val oneUiPkg = "com.sec.android.app.launcher"
        val selfPkg = "com.glasscanvas.app"

        // Bare One UI Home Screen (home_screen visible, no overlays) -> true
        assertEquals(
            true,
            HomeWindowClassifier.evaluateLauncherSurface(
                snapshot = LauncherSurfaceSnapshot(
                    activePackageName = oneUiPkg,
                    hasVisibleNonHomeOverlayNode = false,
                    hasVisibleHomeWorkspaceNode = true
                ),
                defaultHomePackage = oneUiPkg,
                selfPackage = selfPkg
            )
        )

        // One UI App Drawer (apps_screen visible, home_screen gone) -> false
        assertEquals(
            false,
            HomeWindowClassifier.evaluateLauncherSurface(
                snapshot = LauncherSurfaceSnapshot(
                    activePackageName = oneUiPkg,
                    hasVisibleNonHomeOverlayNode = true,
                    hasVisibleHomeWorkspaceNode = false
                ),
                defaultHomePackage = oneUiPkg,
                selfPackage = selfPkg
            )
        )

        // One UI Open Folder over Home Screen (folder_container AND home_screen visible) -> false (overlay wins)
        assertEquals(
            false,
            HomeWindowClassifier.evaluateLauncherSurface(
                snapshot = LauncherSurfaceSnapshot(
                    activePackageName = oneUiPkg,
                    hasVisibleNonHomeOverlayNode = true,
                    hasVisibleHomeWorkspaceNode = true
                ),
                defaultHomePackage = oneUiPkg,
                selfPackage = selfPkg
            )
        )

        // Non-launcher app -> false
        assertEquals(
            false,
            HomeWindowClassifier.evaluateLauncherSurface(
                snapshot = LauncherSurfaceSnapshot(
                    activePackageName = "com.android.chrome",
                    hasVisibleNonHomeOverlayNode = false,
                    hasVisibleHomeWorkspaceNode = false
                ),
                defaultHomePackage = oneUiPkg,
                selfPackage = selfPkg
            )
        )

        // Self package or blank package -> null (defer)
        assertNull(
            HomeWindowClassifier.evaluateLauncherSurface(
                snapshot = LauncherSurfaceSnapshot(
                    activePackageName = selfPkg,
                    hasVisibleNonHomeOverlayNode = false,
                    hasVisibleHomeWorkspaceNode = false
                ),
                defaultHomePackage = oneUiPkg,
                selfPackage = selfPkg
            )
        )
        assertNull(
            HomeWindowClassifier.evaluateLauncherSurface(
                snapshot = LauncherSurfaceSnapshot(
                    activePackageName = "  ",
                    hasVisibleNonHomeOverlayNode = false,
                    hasVisibleHomeWorkspaceNode = false
                ),
                defaultHomePackage = oneUiPkg,
                selfPackage = selfPkg
            )
        )

        // Unrecognized third-party launcher with neither node ID present -> null (defer to window stack)
        assertNull(
            HomeWindowClassifier.evaluateLauncherSurface(
                snapshot = LauncherSurfaceSnapshot(
                    activePackageName = oneUiPkg,
                    hasVisibleNonHomeOverlayNode = false,
                    hasVisibleHomeWorkspaceNode = false
                ),
                defaultHomePackage = oneUiPkg,
                selfPackage = selfPkg
            )
        )
    }

    @Test
    fun `One UI bare home screen unblocks and self-heals stale blockedByLauncherSubscreen state`() {
        val oneUiPkg = "com.sec.android.app.launcher"
        val selfPkg = "com.glasscanvas.app"
        val oneUiWindow = listOf(
            InteractiveWindowSnapshot(
                packageName = oneUiPkg,
                title = "One UI Home",
                isApplicationWindow = true,
                isInputMethod = false,
                isFocused = true,
                layer = 1
            )
        )
        var currentSurface = LauncherSurfaceSnapshot(
            activePackageName = oneUiPkg,
            hasVisibleNonHomeOverlayNode = false,
            hasVisibleHomeWorkspaceNode = true
        )

        HomeScreenGuardTracker.onServiceConnected(
            selfPackage = selfPkg,
            defaultHomePackage = oneUiPkg,
            windowSupplier = { oneUiWindow },
            launcherSurfaceSupplier = { currentSurface }
        )

        // Simulate stale launcher subscreen block from a missed home-return event
        HomeScreenGuardTracker.onWindowStateChanged(
            packageName = oneUiPkg,
            className = "com.sec.android.app.launcher.activities.LauncherActivity",
            eventText = "Apps screen",
            defaultHomePackage = oneUiPkg,
            selfPackage = selfPkg,
            nowUptimeMs = 1_000L
        )

        // Bare home workspace self-heals: settles for 150ms, then unblocks on first tap after 150ms
        assertTrue(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 1_100L))
        assertTrue(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 1_249L))
        assertFalse(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 1_250L))

        // Subsequent taps remain unblocked
        currentSurface = LauncherSurfaceSnapshot(
            activePackageName = oneUiPkg,
            hasVisibleNonHomeOverlayNode = false,
            hasVisibleHomeWorkspaceNode = true
        )
        assertFalse(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 2_000L))
    }

    @Test
    fun `One UI App Drawer, Open Folder, and Finder block taps even when window title stays One UI Home`() {
        val oneUiPkg = "com.sec.android.app.launcher"
        val selfPkg = "com.glasscanvas.app"
        val oneUiWindow = listOf(
            InteractiveWindowSnapshot(
                packageName = oneUiPkg,
                title = "One UI Home",
                isApplicationWindow = true,
                isInputMethod = false,
                isFocused = true,
                layer = 1
            )
        )
        var currentSurface = LauncherSurfaceSnapshot(
            activePackageName = oneUiPkg,
            hasVisibleNonHomeOverlayNode = false,
            hasVisibleHomeWorkspaceNode = true
        )

        HomeScreenGuardTracker.onServiceConnected(
            selfPackage = selfPkg,
            defaultHomePackage = oneUiPkg,
            windowSupplier = { oneUiWindow },
            launcherSurfaceSupplier = { currentSurface }
        )
        assertFalse(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 1_000L))

        // 1. One UI App Drawer (apps_screen visible, home_screen gone)
        currentSurface = LauncherSurfaceSnapshot(
            activePackageName = oneUiPkg,
            hasVisibleNonHomeOverlayNode = true,
            hasVisibleHomeWorkspaceNode = false
        )
        assertTrue(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 1_500L))

        // 2. One UI Open Folder over Home Screen (folder_container visible with home_screen also visible)
        currentSurface = LauncherSurfaceSnapshot(
            activePackageName = oneUiPkg,
            hasVisibleNonHomeOverlayNode = true,
            hasVisibleHomeWorkspaceNode = true
        )
        assertTrue(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 2_000L))

        // 3. One UI Open Folder inside App Drawer (folder_container visible, home_screen gone)
        currentSurface = LauncherSurfaceSnapshot(
            activePackageName = oneUiPkg,
            hasVisibleNonHomeOverlayNode = true,
            hasVisibleHomeWorkspaceNode = false
        )
        assertTrue(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 2_500L))

        // 4. One UI Finder / Search (gesture_control_layout visible)
        currentSurface = LauncherSurfaceSnapshot(
            activePackageName = oneUiPkg,
            hasVisibleNonHomeOverlayNode = true,
            hasVisibleHomeWorkspaceNode = false
        )
        assertTrue(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 3_000L))
    }

    @Test
    fun `returning from One UI App Drawer to Home Screen settles for 150ms then unblocks on first tap`() {
        val oneUiPkg = "com.sec.android.app.launcher"
        val selfPkg = "com.glasscanvas.app"
        val oneUiWindow = listOf(
            InteractiveWindowSnapshot(
                packageName = oneUiPkg,
                title = "One UI Home",
                isApplicationWindow = true,
                isInputMethod = false,
                isFocused = true,
                layer = 1
            )
        )
        var currentSurface = LauncherSurfaceSnapshot(
            activePackageName = oneUiPkg,
            hasVisibleNonHomeOverlayNode = true,
            hasVisibleHomeWorkspaceNode = false
        )

        HomeScreenGuardTracker.onServiceConnected(
            selfPackage = selfPkg,
            defaultHomePackage = oneUiPkg,
            windowSupplier = { oneUiWindow },
            launcherSurfaceSupplier = { currentSurface }
        )

        // Blocked while in App Drawer
        assertTrue(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 5_000L))

        // User closes App Drawer back to bare Home Screen
        currentSurface = LauncherSurfaceSnapshot(
            activePackageName = oneUiPkg,
            hasVisibleNonHomeOverlayNode = false,
            hasVisibleHomeWorkspaceNode = true
        )
        // Blocked during 150ms settle window
        assertTrue(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 5_200L))
        assertTrue(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 5_349L))
        // Immediately unblocked on the first tap at/after 150ms
        assertFalse(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 5_350L))
    }
}
