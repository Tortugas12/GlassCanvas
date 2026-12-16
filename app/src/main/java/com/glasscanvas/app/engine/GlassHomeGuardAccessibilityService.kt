package com.glasscanvas.app.engine

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

class GlassHomeGuardAccessibilityService : AccessibilityService() {

    private var cachedHomePackage: String? = null
    private var lastHomeLookupMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        cachedHomePackage = resolveDefaultHomePackage()
        lastHomeLookupMs = System.currentTimeMillis()
        HomeScreenGuardTracker.onServiceConnected(
            selfPackage = packageName,
            defaultHomePackage = cachedHomePackage,
            windowSupplier = ::captureInteractiveWindows,
            launcherSurfaceSupplier = ::captureLauncherSurface
        )
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString()
            val cls = event.className?.toString()
            val text = buildString {
                event.contentDescription?.let { append(it).append(' ') }
                event.text?.forEach { item ->
                    if (!item.isNullOrBlank()) append(item).append(' ')
                }
            }.trim()

            HomeScreenGuardTracker.onWindowStateChanged(
                packageName = pkg,
                className = cls,
                eventText = text,
                defaultHomePackage = resolveDefaultHomePackageCached(),
                selfPackage = packageName
            )
        } else if (event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            HomeScreenGuardTracker.onLiveWindowsUpdated(
                windows = captureInteractiveWindows(),
                defaultHomePackage = resolveDefaultHomePackageCached(),
                selfPackage = packageName
            )
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        HomeScreenGuardTracker.onServiceDisconnected()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        HomeScreenGuardTracker.onServiceDisconnected()
        super.onDestroy()
    }

    private fun captureInteractiveWindows(): List<InteractiveWindowSnapshot> = runCatching {
        windows.orEmpty().map { win ->
            val pkg = runCatching { win.root?.packageName?.toString() }.getOrNull()
            InteractiveWindowSnapshot(
                packageName = pkg,
                title = win.title?.toString(),
                isApplicationWindow = win.type == AccessibilityWindowInfo.TYPE_APPLICATION ||
                    win.type == AccessibilityWindowInfo.TYPE_SYSTEM,
                isInputMethod = win.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD,
                isFocused = win.isFocused,
                layer = win.layer
            )
        }
    }.getOrDefault(emptyList())

    private fun captureLauncherSurface(): LauncherSurfaceSnapshot? {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return null
        val pkg = root.packageName?.toString()
        if (pkg.isNullOrBlank() || pkg == packageName) return null
        if (!HomeWindowClassifier.isLauncherPackage(pkg, resolveDefaultHomePackageCached())) {
            return LauncherSurfaceSnapshot(
                activePackageName = pkg,
                hasVisibleNonHomeOverlayNode = false,
                hasVisibleHomeWorkspaceNode = false
            )
        }
        val hasVisibleOverlay = hasVisibleNode(root, pkg, NON_HOME_OVERLAY_VIEW_IDS)
        val hasVisibleHome = if (hasVisibleOverlay) {
            false
        } else {
            hasVisibleNode(root, pkg, HOME_WORKSPACE_VIEW_IDS)
        }
        return LauncherSurfaceSnapshot(
            activePackageName = pkg,
            hasVisibleNonHomeOverlayNode = hasVisibleOverlay,
            hasVisibleHomeWorkspaceNode = hasVisibleHome
        )
    }

    private fun hasVisibleNode(
        root: AccessibilityNodeInfo,
        pkg: String,
        idNames: List<String>
    ): Boolean = idNames.any { idName ->
        val nodes = runCatching {
            root.findAccessibilityNodeInfosByViewId("$pkg:id/$idName")
        }.getOrNull().orEmpty()
        nodes.any { node -> runCatching { node.isVisibleToUser }.getOrDefault(false) }
    }

    private fun resolveDefaultHomePackageCached(): String? {
        val now = System.currentTimeMillis()
        if (cachedHomePackage == null || now - lastHomeLookupMs > HOME_PACKAGE_REFRESH_MS) {
            cachedHomePackage = resolveDefaultHomePackage()
            lastHomeLookupMs = now
        }
        return cachedHomePackage
    }

    private fun resolveDefaultHomePackage(): String? = runCatching {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = packageManager.resolveActivity(
            homeIntent,
            PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
        )
        resolved?.activityInfo?.packageName?.takeIf { it.isNotBlank() && it != "android" }
    }.getOrNull()

    companion object {
        private const val HOME_PACKAGE_REFRESH_MS = 30_000L

        private val NON_HOME_OVERLAY_VIEW_IDS = listOf(
            "apps_screen",
            "vertical_applist_container",
            "folder_container",
            "open_folder_cell_layout",
            "gesture_control_layout",
            "recentContainer",
            "apps_view",
            "folder_content",
            "overview_panel"
        )

        private val HOME_WORKSPACE_VIEW_IDS = listOf(
            "home_screen",
            "workspace_pot_view",
            "workspace"
        )
    }
}
