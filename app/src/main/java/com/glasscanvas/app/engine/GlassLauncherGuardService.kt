package com.glasscanvas.app.engine

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.SystemClock
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Optional, strictly read-only AccessibilityService that detects whether the home launcher
 * is showing an overlay (Samsung OneUI App Drawer, Home Folder, Finder, Quick Panel,
 * Edge Panel, Overview/Recents, or IME) so [GlassWallpaperService] can block bleed-through
 * taps with 0ms latency on resting home-screen taps.
 *
 * Privacy guarantee: inspects only window package/type/bounds, launcher pane titles on
 * window-state transitions, and launcher container view IDs. Never reads text input,
 * passwords, notifications, or personal content, and never stores or transmits data.
 */
class GlassLauncherGuardService : AccessibilityService() {

    private var cachedHomePackage: String = ""
    private var lastHomeResolveUptimeMs: Long = 0L
    private var lastContentScanUptimeMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        val homePkg = resolveHomePackage(force = true)
        LauncherOverlayTracker.onServiceConnected(homePkg)
        evaluateCurrentState(
            nowUptimeMs = SystemClock.uptimeMillis(),
            eventClassName = "",
            eventPaneTitle = ""
        )
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val nowUptimeMs = SystemClock.uptimeMillis()
        val eventType = event.eventType
        val homePkg = resolveHomePackage(force = false)
        val eventPkg = event.packageName?.toString().orEmpty()

        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            if (homePkg.isNotBlank() && eventPkg != homePkg) return
            if (nowUptimeMs - lastContentScanUptimeMs < CONTENT_SCAN_THROTTLE_MS) return
            lastContentScanUptimeMs = nowUptimeMs
        }

        val eventClassName = if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            event.className?.toString().orEmpty()
        } else {
            ""
        }
        val eventPaneTitle = if (
            eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            eventPkg == homePkg
        ) {
            event.text?.joinToString(" ")?.trim().orEmpty()
        } else {
            ""
        }

        evaluateCurrentState(
            nowUptimeMs = nowUptimeMs,
            eventClassName = eventClassName,
            eventPaneTitle = eventPaneTitle
        )
    }

    override fun onInterrupt() {
        // Read-only state observer; no ongoing feedback to interrupt.
    }

    override fun onUnbind(intent: Intent?): Boolean {
        LauncherOverlayTracker.onServiceDisconnected()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        LauncherOverlayTracker.onServiceDisconnected()
        super.onDestroy()
    }

    private fun evaluateCurrentState(
        nowUptimeMs: Long,
        eventClassName: String,
        eventPaneTitle: String
    ) {
        val homePkg = resolveHomePackage(force = false)
        val (displayW, displayH) = currentDisplaySizePx()
        val rootNode = runCatching { rootInActiveWindow }.getOrNull()
        val activePackage = rootNode?.packageName?.toString().orEmpty()
        val windowSnapshots = collectWindowSnapshots()

        val launcherNodes = if (rootNode != null && (homePkg.isBlank() || activePackage == homePkg)) {
            collectVisibleLauncherNodes(rootNode)
        } else {
            emptyList()
        }

        val classification = LauncherWindowClassifier.classify(
            homePackage = homePkg,
            activePackage = activePackage,
            displayWidthPx = displayW,
            displayHeightPx = displayH,
            windows = windowSnapshots,
            launcherNodes = launcherNodes,
            eventClassName = eventClassName,
            eventPaneTitle = eventPaneTitle
        )
        LauncherOverlayTracker.updateHomeState(
            obstructed = classification.obstructed,
            reason = classification.reason,
            nowUptimeMs = nowUptimeMs,
            homePackage = homePkg
        )
    }

    private fun collectWindowSnapshots(): List<ObservedWindowSnapshot> {
        val rawWindows = runCatching { windows }.getOrNull().orEmpty()
        if (rawWindows.isEmpty()) return emptyList()
        val rect = Rect()
        return rawWindows.mapNotNull { window ->
            runCatching {
                window.getBoundsInScreen(rect)
                val pkg = window.root?.packageName?.toString().orEmpty()
                ObservedWindowSnapshot(
                    packageName = pkg,
                    title = window.title?.toString().orEmpty(),
                    isActive = window.isActive,
                    isFocused = window.isFocused,
                    isInputMethod = window.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD,
                    isSystemWindow = window.type == AccessibilityWindowInfo.TYPE_SYSTEM,
                    isApplicationWindow = window.type == AccessibilityWindowInfo.TYPE_APPLICATION,
                    widthPx = rect.width().coerceAtLeast(0),
                    heightPx = rect.height().coerceAtLeast(0)
                )
            }.getOrNull()
        }
    }

    private fun collectVisibleLauncherNodes(root: AccessibilityNodeInfo): List<ObservedLauncherNode> {
        val result = ArrayList<ObservedLauncherNode>(32)
        val queue = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        val rect = Rect()
        queue.add(root to 0)
        var visited = 0

        while (queue.isNotEmpty() && visited < MAX_BFS_NODES) {
            val (node, depth) = queue.removeFirst()
            visited++
            val visible = runCatching { node.isVisibleToUser }.getOrDefault(false)
            if (!visible && depth > 0) continue

            runCatching { node.getBoundsInScreen(rect) }
            val w = rect.width().coerceAtLeast(0)
            val h = rect.height().coerceAtLeast(0)
            val viewId = runCatching { node.viewIdResourceName.orEmpty() }.getOrDefault("")
            val cls = runCatching { node.className?.toString().orEmpty() }.getOrDefault("")
            if (visible && (viewId.isNotEmpty() || cls.isNotEmpty())) {
                result.add(
                    ObservedLauncherNode(
                        viewIdResourceName = viewId,
                        className = cls,
                        isVisibleToUser = true,
                        widthPx = w,
                        heightPx = h
                    )
                )
            }

            if (depth < MAX_BFS_DEPTH) {
                val childCount = runCatching { node.childCount }.getOrDefault(0)
                for (i in 0 until childCount) {
                    if (visited + queue.size >= MAX_BFS_NODES) break
                    val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
                    if (runCatching { child.isVisibleToUser }.getOrDefault(false)) {
                        queue.add(child to (depth + 1))
                    }
                }
            }
        }
        return result
    }

    private fun resolveHomePackage(force: Boolean): String {
        val now = SystemClock.uptimeMillis()
        if (!force && cachedHomePackage.isNotBlank() && now - lastHomeResolveUptimeMs < HOME_RESOLVE_TTL_MS) {
            return cachedHomePackage
        }
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = runCatching {
            packageManager.resolveActivity(
                homeIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )?.activityInfo?.packageName.orEmpty()
        }.getOrDefault("")
        if (LauncherWindowClassifier.isUsableHomePackage(resolved)) {
            cachedHomePackage = resolved
        }
        lastHomeResolveUptimeMs = now
        return cachedHomePackage
    }

    private fun currentDisplaySizePx(): Pair<Int, Int> {
        val bounds = runCatching {
            getSystemService(WindowManager::class.java)?.currentWindowMetrics?.bounds
        }.getOrNull()
        if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
            return bounds.width() to bounds.height()
        }
        val dm = resources.displayMetrics
        return dm.widthPixels.coerceAtLeast(1) to dm.heightPixels.coerceAtLeast(1)
    }

    companion object {
        private const val CONTENT_SCAN_THROTTLE_MS = 60L
        private const val HOME_RESOLVE_TTL_MS = 10_000L
        private const val MAX_BFS_DEPTH = 10
        private const val MAX_BFS_NODES = 120
    }
}
