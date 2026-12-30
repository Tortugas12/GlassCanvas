package com.glasscanvas.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherWindowClassifierTest {

    private val oneUiPkg = "com.sec.android.app.launcher"
    private val displayW = 1080
    private val displayH = 2400

    private val restingOneUiWindows = listOf(
        // Status bar strip
        ObservedWindowSnapshot(
            packageName = "com.android.systemui",
            isSystemWindow = true,
            widthPx = 1080,
            heightPx = 96
        ),
        // Navigation bar strip
        ObservedWindowSnapshot(
            packageName = "com.android.systemui",
            isSystemWindow = true,
            widthPx = 1080,
            heightPx = 72
        ),
        // Closed Samsung Edge Panel handle (thin vertical edge strip)
        ObservedWindowSnapshot(
            packageName = "com.samsung.android.app.cocktailbarservice",
            isSystemWindow = true,
            widthPx = 28,
            heightPx = 420
        ),
        // Active OneUI Home launcher window
        ObservedWindowSnapshot(
            packageName = oneUiPkg,
            title = "Home screen",
            isActive = true,
            isFocused = true,
            isApplicationWindow = true,
            widthPx = 1080,
            heightPx = 2400
        )
    )

    @Test
    fun `resting OneUI home screen with thin system bars and closed Edge handle is unobstructed`() {
        val result = LauncherWindowClassifier.classify(
            homePackage = oneUiPkg,
            activePackage = oneUiPkg,
            displayWidthPx = displayW,
            displayHeightPx = displayH,
            windows = restingOneUiWindows,
            launcherNodes = listOf(
                ObservedLauncherNode(
                    viewIdResourceName = "$oneUiPkg:id/workspace",
                    className = "android.view.ViewGroup",
                    isVisibleToUser = true,
                    widthPx = 1080,
                    heightPx = 2100
                ),
                // Cached but hidden apps_view must NOT obstruct Home
                ObservedLauncherNode(
                    viewIdResourceName = "$oneUiPkg:id/apps_view",
                    className = "android.widget.FrameLayout",
                    isVisibleToUser = false,
                    widthPx = 1080,
                    heightPx = 2400
                )
            )
        )
        assertFalse(result.obstructed)
        assertEquals(LauncherOverlayTracker.REASON_HOME, result.reason)
    }

    @Test
    fun `detects OneUI App Drawer via visible apps_view container`() {
        val result = LauncherWindowClassifier.classify(
            homePackage = oneUiPkg,
            activePackage = oneUiPkg,
            displayWidthPx = displayW,
            displayHeightPx = displayH,
            windows = restingOneUiWindows,
            launcherNodes = listOf(
                ObservedLauncherNode(
                    viewIdResourceName = "$oneUiPkg:id/apps_view",
                    className = "android.widget.FrameLayout",
                    isVisibleToUser = true,
                    widthPx = 1080,
                    heightPx = 2300
                )
            )
        )
        assertTrue(result.obstructed)
        assertEquals("App Drawer", result.reason)
    }

    @Test
    fun `detects OneUI App Drawer via visible apps_search_bar header`() {
        val result = LauncherWindowClassifier.classify(
            homePackage = oneUiPkg,
            activePackage = oneUiPkg,
            displayWidthPx = displayW,
            displayHeightPx = displayH,
            windows = restingOneUiWindows,
            launcherNodes = listOf(
                ObservedLauncherNode(
                    viewIdResourceName = "$oneUiPkg:id/apps_search_bar",
                    className = "android.widget.LinearLayout",
                    isVisibleToUser = true,
                    widthPx = 980,
                    heightPx = 140
                )
            )
        )
        assertTrue(result.obstructed)
        assertEquals("App Drawer", result.reason)
    }

    @Test
    fun `detects OneUI App Drawer via window state pane title`() {
        val result = LauncherWindowClassifier.classify(
            homePackage = oneUiPkg,
            activePackage = oneUiPkg,
            displayWidthPx = displayW,
            displayHeightPx = displayH,
            windows = restingOneUiWindows,
            launcherNodes = emptyList(),
            eventPaneTitle = "Apps screen"
        )
        assertTrue(result.obstructed)
        assertEquals("App Drawer", result.reason)
    }

    @Test
    fun `detects OneUI Home Folder, Recents, and Home Edit mode`() {
        val folder = LauncherWindowClassifier.classify(
            homePackage = oneUiPkg,
            activePackage = oneUiPkg,
            displayWidthPx = displayW,
            displayHeightPx = displayH,
            windows = restingOneUiWindows,
            launcherNodes = listOf(
                ObservedLauncherNode(
                    viewIdResourceName = "$oneUiPkg:id/folder_container",
                    isVisibleToUser = true,
                    widthPx = 920,
                    heightPx = 1100
                )
            )
        )
        assertTrue(folder.obstructed)
        assertEquals("Launcher Folder", folder.reason)

        val recents = LauncherWindowClassifier.classify(
            homePackage = oneUiPkg,
            activePackage = oneUiPkg,
            displayWidthPx = displayW,
            displayHeightPx = displayH,
            windows = restingOneUiWindows,
            launcherNodes = listOf(
                ObservedLauncherNode(
                    viewIdResourceName = "$oneUiPkg:id/overview_panel",
                    isVisibleToUser = true,
                    widthPx = 1080,
                    heightPx = 1900
                )
            )
        )
        assertTrue(recents.obstructed)
        assertEquals("Recents", recents.reason)

        val editMode = LauncherWindowClassifier.classify(
            homePackage = oneUiPkg,
            activePackage = oneUiPkg,
            displayWidthPx = displayW,
            displayHeightPx = displayH,
            windows = restingOneUiWindows,
            launcherNodes = emptyList(),
            eventPaneTitle = "Home screen edit"
        )
        assertTrue(editMode.obstructed)
        assertEquals("Home Edit", editMode.reason)
    }

    @Test
    fun `detects opened Samsung Edge Panel, Finder, Quick Panel, Keyboard, and foreground apps`() {
        val edgePanel = LauncherWindowClassifier.classify(
            homePackage = oneUiPkg,
            activePackage = oneUiPkg,
            displayWidthPx = displayW,
            displayHeightPx = displayH,
            windows = restingOneUiWindows + ObservedWindowSnapshot(
                packageName = "com.samsung.android.app.cocktailbarservice",
                isSystemWindow = true,
                widthPx = 560,
                heightPx = 1600
            ),
            launcherNodes = emptyList()
        )
        assertTrue(edgePanel.obstructed)
        assertEquals("Edge Panel", edgePanel.reason)

        val quickPanel = LauncherWindowClassifier.classify(
            homePackage = oneUiPkg,
            activePackage = oneUiPkg,
            displayWidthPx = displayW,
            displayHeightPx = displayH,
            windows = restingOneUiWindows + ObservedWindowSnapshot(
                packageName = "com.android.systemui",
                isSystemWindow = true,
                widthPx = 1080,
                heightPx = 2200
            ),
            launcherNodes = emptyList()
        )
        assertTrue(quickPanel.obstructed)
        assertEquals("SystemUI Panel", quickPanel.reason)

        val finder = LauncherWindowClassifier.classify(
            homePackage = oneUiPkg,
            activePackage = "com.samsung.android.app.galaxyfinder",
            displayWidthPx = displayW,
            displayHeightPx = displayH,
            windows = restingOneUiWindows,
            launcherNodes = emptyList()
        )
        assertTrue(finder.obstructed)
        assertEquals("Samsung Finder", finder.reason)

        val keyboard = LauncherWindowClassifier.classify(
            homePackage = oneUiPkg,
            activePackage = oneUiPkg,
            displayWidthPx = displayW,
            displayHeightPx = displayH,
            windows = restingOneUiWindows + ObservedWindowSnapshot(
                packageName = "com.samsung.android.honeyboard",
                isInputMethod = true,
                widthPx = 1080,
                heightPx = 780
            ),
            launcherNodes = emptyList()
        )
        assertTrue(keyboard.obstructed)
        assertEquals("Keyboard", keyboard.reason)

        val chrome = LauncherWindowClassifier.classify(
            homePackage = oneUiPkg,
            activePackage = "com.android.chrome",
            displayWidthPx = displayW,
            displayHeightPx = displayH,
            windows = emptyList(),
            launcherNodes = emptyList()
        )
        assertTrue(chrome.obstructed)
    }

    @Test
    fun `detects AOSP Launcher3 and third-party launcher app drawers`() {
        val pixelPkg = "com.google.android.apps.nexuslauncher"
        val result = LauncherWindowClassifier.classify(
            homePackage = pixelPkg,
            activePackage = pixelPkg,
            displayWidthPx = displayW,
            displayHeightPx = displayH,
            windows = listOf(
                ObservedWindowSnapshot(
                    packageName = pixelPkg,
                    isActive = true,
                    isApplicationWindow = true,
                    widthPx = 1080,
                    heightPx = 2400
                )
            ),
            launcherNodes = listOf(
                ObservedLauncherNode(
                    viewIdResourceName = "$pixelPkg:id/apps_list_view",
                    isVisibleToUser = true,
                    widthPx = 1080,
                    heightPx = 2000
                )
            )
        )
        assertTrue(result.obstructed)
        assertEquals("App Drawer", result.reason)
    }

    private fun classifyWithHome(homePackage: String, extra: List<ObservedWindowSnapshot> = emptyList()) =
        LauncherWindowClassifier.classify(
            homePackage = homePackage,
            activePackage = oneUiPkg,
            displayWidthPx = displayW,
            displayHeightPx = displayH,
            windows = restingOneUiWindows + extra,
            launcherNodes = emptyList()
        )

    @Test
    fun `taps stay allowed when the home app is unknown or a system placeholder`() {
        listOf("", "com.android.settings", "android").forEach { home ->
            assertFalse(home, LauncherWindowClassifier.isUsableHomePackage(home))
            assertFalse(home, classifyWithHome(home).obstructed)
        }
        assertTrue(LauncherWindowClassifier.isUsableHomePackage(oneUiPkg))
    }

    @Test
    fun `keyboard still blocks taps when the home app is unknown`() {
        val keyboard = ObservedWindowSnapshot(
            packageName = "com.example.keyboard",
            isInputMethod = true,
            widthPx = displayW,
            heightPx = 800
        )
        assertTrue(classifyWithHome("", listOf(keyboard)).obstructed)
    }
}
