package com.glasscanvas.app.engine

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.view.accessibility.AccessibilityEvent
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
            windowSupplier = ::captureInteractiveWindows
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
    }
}
