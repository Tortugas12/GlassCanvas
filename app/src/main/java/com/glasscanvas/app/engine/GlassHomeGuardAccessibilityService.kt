package com.glasscanvas.app.engine

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.view.accessibility.AccessibilityEvent

class GlassHomeGuardAccessibilityService : AccessibilityService() {

    private var cachedHomePackage: String? = null
    private var lastHomeLookupMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        cachedHomePackage = resolveDefaultHomePackage()
        lastHomeLookupMs = System.currentTimeMillis()
        HomeScreenGuardTracker.onServiceConnected()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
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
