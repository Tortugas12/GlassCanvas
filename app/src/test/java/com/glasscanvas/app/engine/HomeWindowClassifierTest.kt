package com.glasscanvas.app.engine

import org.junit.Assert.assertFalse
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
    fun `tracker fails open when disconnected and enforces 300ms home return settle when connected`() {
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

        // Returning to Home enforces 300ms settle window
        HomeScreenGuardTracker.onWindowStateChanged(
            packageName = oneUiPkg,
            className = "com.sec.android.app.launcher.activities.LauncherActivity",
            eventText = "Home screen",
            defaultHomePackage = oneUiPkg,
            selfPackage = selfPkg,
            nowUptimeMs = 3_000L
        )
        assertTrue(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 3_000L))
        assertTrue(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 3_299L))
        assertFalse(HomeScreenGuardTracker.isBlockedByNonHomeWindow(nowUptimeMs = 3_300L))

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
}
