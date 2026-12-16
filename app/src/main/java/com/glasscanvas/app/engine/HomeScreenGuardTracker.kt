package com.glasscanvas.app.engine

import android.os.SystemClock
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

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

        val normalizedPkg = pkg.lowercase(Locale.US)
        val matchesLauncherPkg = if (!defaultHomePackage.isNullOrBlank()) {
            pkg == defaultHomePackage
        } else {
            FALLBACK_LAUNCHER_PACKAGES.any { normalizedPkg.contains(it) }
        }
        if (!matchesLauncherPkg) return false

        val normalizedClass = className?.trim().orEmpty().lowercase(Locale.US)
        val classForNonHomeCheck = normalizedClass.removePrefix("android.widget.")
        val normalizedText = eventText?.trim().orEmpty().lowercase(Locale.US)

        if (NON_HOME_CLASS_TOKENS.any { classForNonHomeCheck.contains(it) }) return false
        if (NON_HOME_TEXT_TOKENS.any { normalizedText.contains(it) }) return false

        val looksLikeWorkspaceClass = WORKSPACE_CLASS_TOKENS.any { normalizedClass.contains(it) }
        if (looksLikeWorkspaceClass) {
            return true
        }

        // Generic ViewGroup/FrameLayout window inside launcher package: accept only if explicitly announcing Home screen.
        return normalizedText.contains("home screen") || normalizedText == "home"
    }
}

object HomeScreenGuardTracker {
    const val HOME_RETURN_SETTLE_MS = 300L

    private val serviceConnected = AtomicBoolean(false)
    private val onBareHomeWorkspace = AtomicBoolean(true)
    private val lastReturnedHomeUptimeMs = AtomicLong(0L)

    fun onServiceConnected() {
        serviceConnected.set(true)
        onBareHomeWorkspace.set(true)
        lastReturnedHomeUptimeMs.set(0L)
    }

    fun onServiceDisconnected() {
        serviceConnected.set(false)
        onBareHomeWorkspace.set(true)
        lastReturnedHomeUptimeMs.set(0L)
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
        val isHome = HomeWindowClassifier.isBareHomeWorkspace(
            packageName = packageName,
            className = className,
            eventText = eventText,
            defaultHomePackage = defaultHomePackage,
            selfPackage = selfPackage
        )
        val wasHome = onBareHomeWorkspace.getAndSet(isHome)
        if (!wasHome && isHome) {
            lastReturnedHomeUptimeMs.set(nowUptimeMs)
        }
    }

    fun isBlockedByNonHomeWindow(nowUptimeMs: Long = SystemClock.uptimeMillis()): Boolean {
        if (!serviceConnected.get()) return false
        if (!onBareHomeWorkspace.get()) return true
        val returnedAt = lastReturnedHomeUptimeMs.get()
        if (returnedAt <= 0L) return false
        val elapsed = nowUptimeMs - returnedAt
        return elapsed in 0L until HOME_RETURN_SETTLE_MS
    }

    internal fun resetForTest() {
        serviceConnected.set(false)
        onBareHomeWorkspace.set(true)
        lastReturnedHomeUptimeMs.set(0L)
    }
}
