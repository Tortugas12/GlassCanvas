package com.glasscanvas.app.engine

import android.os.SystemClock
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

data class InteractiveWindowSnapshot(
    val packageName: String?,
    val title: String?,
    val isApplicationWindow: Boolean,
    val isInputMethod: Boolean,
    val isFocused: Boolean,
    val layer: Int
)

data class LauncherSurfaceSnapshot(
    val activePackageName: String?,
    val hasVisibleNonHomeOverlayNode: Boolean,
    val hasVisibleHomeWorkspaceNode: Boolean
)

object HomeWindowClassifier {
    private val NON_HOME_CLASS_TOKENS = listOf(
        "folder",
        "drawer",
        "allapps",
        "appsview",
        "appsscreen",
        "recents",
        "overview",
        "search",
        "finder",
        "dialog",
        "popup",
        "menu",
        "widget",
        "picker",
        "setting",
        "edit",
        "shortcut",
        "panel",
        "bottomsheet"
    )

    private val NON_HOME_TEXT_TOKENS = listOf(
        "apps screen",
        "app drawer",
        "folder",
        "recents",
        "recent apps",
        "overview",
        "quick settings",
        "notification shade",
        "finder",
        "search"
    )

    private val WORKSPACE_CLASS_TOKENS = listOf(
        "launcher",
        "home",
        "workspace",
        "quickstep",
        "desktop"
    )

    private val FALLBACK_LAUNCHER_PACKAGES = listOf(
        "launcher",
        "trebuchet",
        "lawnchair",
        "nova"
    )

    fun isLauncherPackage(packageName: String?, defaultHomePackage: String?): Boolean {
        val pkg = packageName?.trim().orEmpty()
        if (pkg.isEmpty() || pkg == "com.android.systemui") return false
        return if (!defaultHomePackage.isNullOrBlank()) {
            pkg == defaultHomePackage
        } else {
            val normalizedPkg = pkg.lowercase(Locale.US)
            FALLBACK_LAUNCHER_PACKAGES.any { normalizedPkg.contains(it) }
        }
    }

    fun isBareHomeWorkspace(
        packageName: String?,
        className: String?,
        eventText: String?,
        defaultHomePackage: String?,
        selfPackage: String
    ): Boolean {
        val pkg = packageName?.trim().orEmpty()
        if (pkg.isEmpty()) return false
        if (pkg == selfPackage || pkg == "com.android.systemui") return false
        if (!isLauncherPackage(pkg, defaultHomePackage)) return false

        val normalizedClass = className?.trim().orEmpty().lowercase(Locale.US)
        val classForNonHomeCheck = normalizedClass.removePrefix("android.widget.")
        val normalizedText = eventText?.trim().orEmpty().lowercase(Locale.US)

        if (NON_HOME_CLASS_TOKENS.any { classForNonHomeCheck.contains(it) }) return false
        if (NON_HOME_TEXT_TOKENS.any { normalizedText.contains(it) }) return false

        val looksLikeWorkspaceClass = WORKSPACE_CLASS_TOKENS.any { normalizedClass.contains(it) }
        if (looksLikeWorkspaceClass) {
            return true
        }

        return normalizedText.contains("home screen") || normalizedText == "home"
    }

    /**
     * Evaluates the live interactive window stack.
     * Returns `true` if the top interactive non-self application window is the launcher without a
     * non-home title, `false` if an IME, SystemUI, another app, or non-home launcher overlay is on top,
     * or `null` if no interactive windows could be inspected.
     */
    fun evaluateLiveWindows(
        windows: List<InteractiveWindowSnapshot>,
        defaultHomePackage: String?,
        selfPackage: String
    ): Boolean? {
        if (windows.isEmpty()) return null
        if (windows.any { it.isInputMethod }) return false

        val appWindows = windows.filter { w ->
            w.isApplicationWindow && !w.packageName.isNullOrBlank() && w.packageName != selfPackage
        }
        if (appWindows.isEmpty()) return null

        val topWindow = appWindows.maxWithOrNull(
            compareBy<InteractiveWindowSnapshot> { it.isFocused }.thenBy { it.layer }
        ) ?: return null

        if (!isLauncherPackage(topWindow.packageName, defaultHomePackage)) return false
        val normalizedTitle = topWindow.title?.trim().orEmpty().lowercase(Locale.US)
        if (NON_HOME_TEXT_TOKENS.any { normalizedTitle.contains(it) }) return false
        return true
    }

    /**
     * Evaluates deterministic launcher view-ID visibility in the active window.
     * Returns `false` if a non-launcher app or a visible launcher overlay (App Drawer, open folder,
     * Finder/Search, Recents) is active, `true` if a positive home-workspace node is visible with
     * no non-home overlays, or `null` to defer to the interactive window stack.
     */
    fun evaluateLauncherSurface(
        snapshot: LauncherSurfaceSnapshot,
        defaultHomePackage: String?,
        selfPackage: String
    ): Boolean? {
        val pkg = snapshot.activePackageName?.trim().orEmpty()
        if (pkg.isEmpty() || pkg == selfPackage) return null
        if (!isLauncherPackage(pkg, defaultHomePackage)) return false
        if (snapshot.hasVisibleNonHomeOverlayNode) return false
        if (snapshot.hasVisibleHomeWorkspaceNode) return true
        return null
    }
}

object HomeScreenGuardTracker {
    const val HOME_RETURN_SETTLE_MS = 150L

    private val serviceConnected = AtomicBoolean(false)
    private val onBareHomeWorkspace = AtomicBoolean(true)
    private val blockedByLauncherSubscreen = AtomicBoolean(false)
    private val lastReturnedHomeUptimeMs = AtomicLong(0L)
    private val liveWindowSupplier = AtomicReference<(() -> List<InteractiveWindowSnapshot>)?>(null)
    private val launcherSurfaceSupplier = AtomicReference<(() -> LauncherSurfaceSnapshot?)?>(null)
    private val defaultHomePackageRef = AtomicReference<String?>(null)
    private val selfPackageRef = AtomicReference<String>("")

    fun onServiceConnected(
        selfPackage: String = "",
        defaultHomePackage: String? = null,
        windowSupplier: (() -> List<InteractiveWindowSnapshot>)? = null,
        launcherSurfaceSupplier: (() -> LauncherSurfaceSnapshot?)? = null
    ) {
        selfPackageRef.set(selfPackage)
        defaultHomePackageRef.set(defaultHomePackage)
        liveWindowSupplier.set(windowSupplier)
        this.launcherSurfaceSupplier.set(launcherSurfaceSupplier)
        serviceConnected.set(true)
        onBareHomeWorkspace.set(true)
        blockedByLauncherSubscreen.set(false)
        lastReturnedHomeUptimeMs.set(0L)
    }

    fun onServiceDisconnected() {
        serviceConnected.set(false)
        onBareHomeWorkspace.set(true)
        blockedByLauncherSubscreen.set(false)
        lastReturnedHomeUptimeMs.set(0L)
        liveWindowSupplier.set(null)
        launcherSurfaceSupplier.set(null)
    }

    fun isServiceConnected(): Boolean = serviceConnected.get()

    fun onWindowStateChanged(
        packageName: String?,
        className: String?,
        eventText: String?,
        defaultHomePackage: String?,
        selfPackage: String,
        nowUptimeMs: Long = SystemClock.uptimeMillis()
    ) {
        if (!serviceConnected.get()) return
        val pkg = packageName?.trim().orEmpty()
        // Never let GlassCanvas's own translucent sheets/Editor poison home-screen state;
        // ForegroundOverlayTracker owns GlassCanvas overlay gating and releases cleanly on stop.
        if (pkg.isEmpty() || pkg == selfPackage) return

        selfPackageRef.set(selfPackage)
        if (!defaultHomePackage.isNullOrBlank()) {
            defaultHomePackageRef.set(defaultHomePackage)
        }

        val isHome = HomeWindowClassifier.isBareHomeWorkspace(
            packageName = pkg,
            className = className,
            eventText = eventText,
            defaultHomePackage = defaultHomePackage,
            selfPackage = selfPackage
        )
        val wasHome = onBareHomeWorkspace.getAndSet(isHome)
        if (isHome) {
            blockedByLauncherSubscreen.set(false)
            if (!wasHome) {
                lastReturnedHomeUptimeMs.set(nowUptimeMs)
            }
        } else {
            val isLauncherPkg = HomeWindowClassifier.isLauncherPackage(pkg, defaultHomePackage)
            blockedByLauncherSubscreen.set(isLauncherPkg)
        }
    }

    fun onLiveWindowsUpdated(
        windows: List<InteractiveWindowSnapshot>,
        defaultHomePackage: String?,
        selfPackage: String,
        nowUptimeMs: Long = SystemClock.uptimeMillis()
    ) {
        if (!serviceConnected.get()) return
        val liveIsHome = HomeWindowClassifier.evaluateLiveWindows(
            windows = windows,
            defaultHomePackage = defaultHomePackage,
            selfPackage = selfPackage
        ) ?: return

        if (!liveIsHome) {
            onBareHomeWorkspace.set(false)
            // Keep blockedByLauncherSubscreen as-is unless a non-launcher window is now on top.
            val topApp = windows.filter {
                it.isApplicationWindow && !it.packageName.isNullOrBlank() && it.packageName != selfPackage
            }.maxWithOrNull(compareBy<InteractiveWindowSnapshot> { it.isFocused }.thenBy { it.layer })
            if (topApp != null && !HomeWindowClassifier.isLauncherPackage(topApp.packageName, defaultHomePackage)) {
                blockedByLauncherSubscreen.set(false)
            }
        } else if (!onBareHomeWorkspace.get() && !blockedByLauncherSubscreen.get()) {
            // A non-launcher transient overlay (SystemUI volume/banner, IME, or another app) closed
            // and the launcher is back on top — immediately unblock without waiting for a new event.
            onBareHomeWorkspace.set(true)
            lastReturnedHomeUptimeMs.set(nowUptimeMs)
        }
    }

    fun isBlockedByNonHomeWindow(nowUptimeMs: Long = SystemClock.uptimeMillis()): Boolean {
        if (!serviceConnected.get()) return false
        val defaultHomePackage = defaultHomePackageRef.get()
        val selfPackage = selfPackageRef.get()

        val windows = liveWindowSupplier.get()?.let { supplier ->
            runCatching { supplier() }.getOrDefault(emptyList())
        }.orEmpty()
        if (windows.isNotEmpty()) {
            val liveIsHome = HomeWindowClassifier.evaluateLiveWindows(
                windows = windows,
                defaultHomePackage = defaultHomePackage,
                selfPackage = selfPackage
            )
            if (liveIsHome == false) {
                onLiveWindowsUpdated(
                    windows = windows,
                    defaultHomePackage = defaultHomePackage,
                    selfPackage = selfPackage,
                    nowUptimeMs = nowUptimeMs
                )
                return true
            }
        }

        val surfaceSnapshot = launcherSurfaceSupplier.get()?.let { supplier ->
            runCatching { supplier() }.getOrNull()
        }
        val surfaceIsHome = surfaceSnapshot?.let { snapshot ->
            HomeWindowClassifier.evaluateLauncherSurface(
                snapshot = snapshot,
                defaultHomePackage = defaultHomePackage,
                selfPackage = selfPackage
            )
        }
        when (surfaceIsHome) {
            false -> {
                onBareHomeWorkspace.set(false)
                val isLauncherPkg = HomeWindowClassifier.isLauncherPackage(
                    surfaceSnapshot.activePackageName,
                    defaultHomePackage
                )
                blockedByLauncherSubscreen.set(isLauncherPkg)
                return true
            }
            true -> {
                blockedByLauncherSubscreen.set(false)
                val wasHome = onBareHomeWorkspace.getAndSet(true)
                if (!wasHome) {
                    lastReturnedHomeUptimeMs.set(nowUptimeMs)
                }
                return isWithinHomeReturnSettleWindow(nowUptimeMs)
            }
            null -> {
                if (windows.isNotEmpty()) {
                    onLiveWindowsUpdated(
                        windows = windows,
                        defaultHomePackage = defaultHomePackage,
                        selfPackage = selfPackage,
                        nowUptimeMs = nowUptimeMs
                    )
                }
                if (!onBareHomeWorkspace.get()) return true
                return isWithinHomeReturnSettleWindow(nowUptimeMs)
            }
        }
    }

    private fun isWithinHomeReturnSettleWindow(nowUptimeMs: Long): Boolean {
        val returnedAt = lastReturnedHomeUptimeMs.get()
        if (returnedAt <= 0L) return false
        val elapsed = nowUptimeMs - returnedAt
        return elapsed in 0L until HOME_RETURN_SETTLE_MS
    }

    internal fun resetForTest() {
        serviceConnected.set(false)
        onBareHomeWorkspace.set(true)
        blockedByLauncherSubscreen.set(false)
        lastReturnedHomeUptimeMs.set(0L)
        liveWindowSupplier.set(null)
        launcherSurfaceSupplier.set(null)
        defaultHomePackageRef.set(null)
        selfPackageRef.set("")
    }
}
