package com.glasscanvas.app.engine

import java.util.Locale

data class ObservedWindowSnapshot(
    val packageName: String,
    val title: String = "",
    val isActive: Boolean = false,
    val isFocused: Boolean = false,
    val isInputMethod: Boolean = false,
    val isSystemWindow: Boolean = false,
    val isApplicationWindow: Boolean = false,
    val widthPx: Int = 0,
    val heightPx: Int = 0
)

data class ObservedLauncherNode(
    val viewIdResourceName: String = "",
    val className: String = "",
    val isVisibleToUser: Boolean = true,
    val widthPx: Int = 0,
    val heightPx: Int = 0
)

data class LauncherOverlayClassification(
    val obstructed: Boolean,
    val reason: String
)

/**
 * Pure, JVM-testable classifier that determines whether the user is on the unobstructed
 * home screen workspace versus an overlay (OneUI App Drawer, Home Folder, Finder, Quick Panel,
 * Edge Panel, Overview/Recents, IME, or another foreground app).
 */
object LauncherWindowClassifier {

    private const val MIN_OVERLAY_WINDOW_WIDTH_FRACTION = 0.35f
    private const val MIN_OVERLAY_WINDOW_HEIGHT_FRACTION = 0.25f
    private const val MIN_SYSTEM_PANEL_HEIGHT_FRACTION = 0.35f
    private const val MIN_IME_HEIGHT_FRACTION = 0.15f

    private const val MIN_LARGE_NODE_WIDTH_FRACTION = 0.25f
    private const val MIN_LARGE_NODE_HEIGHT_FRACTION = 0.20f

    private val PLACEHOLDER_HOME_PACKAGES = setOf("com.android.settings", "android")

    private val LARGE_DRAWER_ID_TOKENS = listOf(
        "apps_view",
        "apps_content",
        "apps_picker",
        "apps_tray",
        "all_apps",
        "apps_list_view",
        "vertical_apps",
        "all_apps_content",
        "all_apps_tabs_view_pager",
        "applist",
        "app_list"
    )

    private val LARGE_FOLDER_ID_TOKENS = listOf(
        "folder_container",
        "open_folder",
        "folder_content",
        "folder_background",
        "popup_folder",
        "folder_page_indicator"
    )

    private val LARGE_OVERVIEW_ID_TOKENS = listOf(
        "overview_panel",
        "recents_view",
        "recents_container",
        "task_view",
        "overview_actions"
    )

    private val LARGE_HOME_EDIT_ID_TOKENS = listOf(
        "widget_list",
        "widgets_bottom_sheet",
        "widgets_full_sheet",
        "screen_grid",
        "page_edit",
        "home_edit",
        "minus_one"
    )

    private val SPECIFIC_HEADER_DRAWER_ID_TOKENS = listOf(
        "apps_search",
        "app_search_box",
        "all_apps_header",
        "search_container_all_apps",
        "apps_search_bar",
        "apps_picker_search"
    )

    private val SPECIFIC_HEADER_FOLDER_ID_TOKENS = listOf(
        "folder_name",
        "folder_header",
        "folder_title_edit"
    )

    private val OVERLAY_CLASS_TOKENS = listOf(
        "allapps",
        "appsview",
        "appsactivity",
        "recentsactivity",
        "overview",
        "finderactivity",
        "widgetlist",
        "pageedit"
    )

    private val OVERLAY_PANE_TITLE_TOKENS = listOf(
        "apps screen",
        "all apps",
        "app drawer",
        "folder opened",
        "home screen edit",
        "edit home",
        "recents",
        "recent apps",
        "widgets",
        "finder",
        "quick settings",
        "notification shade"
    )

    /** `false` when Android reported no launcher, its chooser, or the Settings fallback home. */
    fun isUsableHomePackage(packageName: String): Boolean =
        packageName.isNotBlank() && packageName !in PLACEHOLDER_HOME_PACKAGES

    fun classify(
        homePackage: String,
        activePackage: String,
        displayWidthPx: Int,
        displayHeightPx: Int,
        windows: List<ObservedWindowSnapshot>,
        launcherNodes: List<ObservedLauncherNode>,
        eventClassName: String = "",
        eventPaneTitle: String = ""
    ): LauncherOverlayClassification {
        val safeW = displayWidthPx.coerceAtLeast(1)
        val safeH = displayHeightPx.coerceAtLeast(1)

        // 1. Any visible soft keyboard (IME) obstructs the wallpaper.
        val hasIme = windows.any { w ->
            w.isInputMethod && w.heightPx >= (safeH * MIN_IME_HEIGHT_FRACTION)
        }
        if (hasIme) {
            return LauncherOverlayClassification(obstructed = true, reason = "Keyboard")
        }

        // Without a known launcher, Home itself would look like a foreign app: fail open.
        if (!isUsableHomePackage(homePackage)) {
            return LauncherOverlayClassification(
                obstructed = false,
                reason = LauncherOverlayTracker.REASON_HOME_UNKNOWN
            )
        }

        // 2. Any substantial non-home overlay window (Quick Panel, opened Edge Panel, Finder, another app).
        // Thin persistent edge windows (status bar, navigation bar, closed Edge handle, One Hand Operation+)
        // are deliberately ignored by the width/height thresholds so they never falsely block Home.
        for (w in windows) {
            val pkg = w.packageName
            if (pkg.isBlank() || pkg == homePackage) continue

            val wideEnough = w.widthPx >= (safeW * MIN_OVERLAY_WINDOW_WIDTH_FRACTION)
            val tallEnough = w.heightPx >= (safeH * MIN_OVERLAY_WINDOW_HEIGHT_FRACTION)
            val systemTallEnough = w.heightPx >= (safeH * MIN_SYSTEM_PANEL_HEIGHT_FRACTION)

            if (w.isSystemWindow) {
                if (wideEnough && systemTallEnough) {
                    return LauncherOverlayClassification(
                        obstructed = true,
                        reason = friendlyPackageReason(pkg, fallback = "System overlay")
                    )
                }
            } else if ((w.isActive || w.isFocused || w.isApplicationWindow) && wideEnough && tallEnough) {
                return LauncherOverlayClassification(
                    obstructed = true,
                    reason = friendlyPackageReason(pkg, fallback = "App overlay")
                )
            }
        }

        // 3. If active window package is known and is not the home launcher, Home is obstructed.
        if (homePackage.isNotBlank() && activePackage.isNotBlank() && activePackage != homePackage) {
            return LauncherOverlayClassification(
                obstructed = true,
                reason = friendlyPackageReason(activePackage, fallback = "App active")
            )
        }

        // 4. Inspect launcher window titles / pane titles / event class names.
        val activeLauncherWindowTitle = windows
            .firstOrNull { it.packageName == homePackage && (it.isActive || it.isFocused) }
            ?.title
            .orEmpty()
        matchOverlayTitle(eventPaneTitle)?.let { return it }
        matchOverlayTitle(activeLauncherWindowTitle)?.let { return it }
        matchOverlayClassName(eventClassName)?.let { return it }

        // 5. Inspect visible launcher nodes for App Drawer, Folder, Overview, or Edit containers.
        for (node in launcherNodes) {
            if (!node.isVisibleToUser) continue
            if (node.widthPx <= 0 || node.heightPx <= 0) continue

            val idLocal = extractLocalResourceId(node.viewIdResourceName)
            if (idLocal.isNotEmpty()) {
                if (SPECIFIC_HEADER_DRAWER_ID_TOKENS.any { idLocal.contains(it) }) {
                    return LauncherOverlayClassification(obstructed = true, reason = "App Drawer")
                }
                if (SPECIFIC_HEADER_FOLDER_ID_TOKENS.any { idLocal.contains(it) }) {
                    return LauncherOverlayClassification(obstructed = true, reason = "Launcher Folder")
                }

                val isLargeNode = node.widthPx >= (safeW * MIN_LARGE_NODE_WIDTH_FRACTION) &&
                    node.heightPx >= (safeH * MIN_LARGE_NODE_HEIGHT_FRACTION)
                if (isLargeNode) {
                    if (LARGE_DRAWER_ID_TOKENS.any { idLocal.contains(it) }) {
                        return LauncherOverlayClassification(obstructed = true, reason = "App Drawer")
                    }
                    if (LARGE_FOLDER_ID_TOKENS.any { idLocal.contains(it) }) {
                        return LauncherOverlayClassification(obstructed = true, reason = "Launcher Folder")
                    }
                    if (LARGE_OVERVIEW_ID_TOKENS.any { idLocal.contains(it) }) {
                        return LauncherOverlayClassification(obstructed = true, reason = "Recents")
                    }
                    if (LARGE_HOME_EDIT_ID_TOKENS.any { idLocal.contains(it) }) {
                        return LauncherOverlayClassification(obstructed = true, reason = "Home Edit")
                    }
                }
            }

            if (node.className.isNotBlank()) {
                val isLargeNode = node.widthPx >= (safeW * MIN_LARGE_NODE_WIDTH_FRACTION) &&
                    node.heightPx >= (safeH * MIN_LARGE_NODE_HEIGHT_FRACTION)
                if (isLargeNode) {
                    matchOverlayClassName(node.className)?.let { return it }
                }
            }
        }

        return LauncherOverlayClassification(
            obstructed = false,
            reason = LauncherOverlayTracker.REASON_HOME
        )
    }

    private fun extractLocalResourceId(viewIdResourceName: String): String {
        if (viewIdResourceName.isBlank()) return ""
        val slash = viewIdResourceName.indexOf(":id/")
        val raw = if (slash >= 0) viewIdResourceName.substring(slash + 4) else viewIdResourceName
        return raw.lowercase(Locale.ROOT)
    }

    private fun matchOverlayTitle(title: String): LauncherOverlayClassification? {
        if (title.isBlank()) return null
        val lower = title.lowercase(Locale.ROOT)
        val matched = OVERLAY_PANE_TITLE_TOKENS.firstOrNull { lower.contains(it) } ?: return null
        val reason = when {
            matched.contains("app") -> "App Drawer"
            matched.contains("folder") -> "Launcher Folder"
            matched.contains("recent") -> "Recents"
            matched.contains("edit") || matched.contains("widget") -> "Home Edit"
            matched.contains("finder") -> "Finder"
            else -> "System Shade"
        }
        return LauncherOverlayClassification(obstructed = true, reason = reason)
    }

    private fun matchOverlayClassName(className: String): LauncherOverlayClassification? {
        if (className.isBlank()) return null
        val lower = className.lowercase(Locale.ROOT)
        val matched = OVERLAY_CLASS_TOKENS.firstOrNull { lower.contains(it) } ?: return null
        val reason = when {
            matched.contains("app") -> "App Drawer"
            matched.contains("recent") || matched.contains("overview") -> "Recents"
            matched.contains("finder") -> "Finder"
            else -> "Home Edit"
        }
        return LauncherOverlayClassification(obstructed = true, reason = reason)
    }

    private fun friendlyPackageReason(pkg: String, fallback: String): String = when {
        pkg == "com.android.systemui" -> "SystemUI Panel"
        pkg == "com.samsung.android.app.galaxyfinder" -> "Samsung Finder"
        pkg == "com.samsung.android.app.cocktailbarservice" -> "Edge Panel"
        pkg.startsWith("com.glasscanvas.") -> "GlassCanvas Sheet"
        else -> fallback
    }
}
