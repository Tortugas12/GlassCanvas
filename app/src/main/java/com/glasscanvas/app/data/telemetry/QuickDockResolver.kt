package com.glasscanvas.app.data.telemetry

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import androidx.core.net.toUri
import com.glasscanvas.app.domain.model.DockItem
import com.glasscanvas.app.domain.model.DockItemType
import com.glasscanvas.app.engine.BalLaunchHelper
import com.glasscanvas.app.engine.GlassWallpaperService
import java.net.URI

data class InstalledAppEntry(
    val packageName: String,
    val label: String
)

data class ResolvedDockItem(
    val item: DockItem,
    val displayLabel: String,
    val normalizedUrl: String? = null,
    val isLaunchableApp: Boolean = false
)

class QuickDockResolver(context: Context) {
    private val appContext = context.applicationContext

    fun listLaunchableApps(): List<InstalledAppEntry> {
        val pm = appContext.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        }.getOrDefault(emptyList())

        return resolved
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                val label = info.loadLabel(pm).toString().trim().ifBlank { pkg }
                InstalledAppEntry(packageName = pkg, label = label)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    fun loadAppIcon(packageName: String): Drawable? = runCatching {
        appContext.packageManager.getApplicationIcon(packageName)
    }.getOrNull()

    fun buildLaunchIntent(packageName: String): Intent? = runCatching {
        appContext.packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }.getOrNull()

    fun resolveDockItems(items: List<DockItem>): List<ResolvedDockItem> {
        val pm = appContext.packageManager
        return items.map { item ->
            when {
                item.itemType == DockItemType.UTILITY || (item.utilityAction != null && item.packageName.isNullOrBlank() && item.url.isNullOrBlank()) -> {
                    val label = item.label.ifBlank { item.utilityAction?.displayName ?: "Utility" }
                    ResolvedDockItem(
                        item = item,
                        displayLabel = label,
                        isLaunchableApp = false
                    )
                }
                item.itemType == DockItemType.APP && !item.packageName.isNullOrBlank() -> {
                    val pkg = item.packageName
                    val launchable = runCatching { pm.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)
                    val label = item.label.ifBlank {
                        runCatching {
                            val info = pm.getApplicationInfo(pkg, 0)
                            pm.getApplicationLabel(info).toString()
                        }.getOrDefault(pkg)
                    }
                    ResolvedDockItem(
                        item = item,
                        displayLabel = label,
                        isLaunchableApp = launchable
                    )
                }
                else -> {
                    val raw = item.url.orEmpty()
                    val normalized = normalizeShortcutUri(raw)
                    val label = item.label.ifBlank { extractHostLabel(normalized ?: raw) }
                    ResolvedDockItem(
                        item = item,
                        displayLabel = label,
                        normalizedUrl = normalized,
                        isLaunchableApp = false
                    )
                }
            }
        }
    }

    fun launchDockItem(
        context: Context,
        item: DockItem,
        utilityExecutor: DockUtilityExecutor? = null,
        moduleId: String? = null,
        profileName: String? = null,
        originX: Float = 0.5f,
        originY: Float = 0.5f
    ): Boolean {
        if (item.itemType == DockItemType.FOLDER) {
            val intent = Intent().apply {
                setClassName(context.packageName, GlassWallpaperService.SHEET_FOLDER)
                addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
                putExtra(GlassWallpaperService.EXTRA_MODULE_ID, moduleId)
                putExtra(GlassWallpaperService.EXTRA_PROFILE, profileName)
                putExtra(GlassWallpaperService.EXTRA_DOCK_ITEM_ID, item.id)
                putExtra(GlassWallpaperService.EXTRA_ORIGIN_X, originX)
                putExtra(GlassWallpaperService.EXTRA_ORIGIN_Y, originY)
            }
            return BalLaunchHelper.startActivitySafely(context, intent)
        }
        if (item.itemType == DockItemType.UTILITY) {
            val action = item.utilityAction ?: return false
            return utilityExecutor?.execute(action, originX, originY) ?: false
        }

        val pkg = item.packageName?.takeIf { it.isNotBlank() }
        if (item.itemType == DockItemType.APP && pkg != null) {
            val intent = buildLaunchIntent(pkg) ?: return false
            return BalLaunchHelper.startActivitySafely(context, intent)
        }

        val rawUrl = item.url?.takeIf { it.isNotBlank() }
        if (rawUrl != null) {
            val intent = buildShortcutIntent(rawUrl) ?: return false
            return BalLaunchHelper.startActivitySafely(context, intent)
        }

        if (pkg != null) {
            val intent = buildLaunchIntent(pkg) ?: return false
            return BalLaunchHelper.startActivitySafely(context, intent)
        }

        return false
    }

    companion object {
        private val LAN_IP_REGEX = Regex(
            """^(localhost|127\.\d+\.\d+\.\d+|10\.\d+\.\d+\.\d+|192\.168\.\d+\.\d+|172\.(1[6-9]|2\d|3[0-1])\.\d+\.\d+|\[::1])(:\d+)?(/.*)?$""",
            RegexOption.IGNORE_CASE
        )
        private val SCHEME_PREFIX_REGEX = Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*:.*""")

        fun isDeepLinkUri(raw: String): Boolean {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return false
            if (trimmed.startsWith("intent:", ignoreCase = true)) return true
            if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                return false
            }
            return SCHEME_PREFIX_REGEX.matches(trimmed) && !trimmed.contains(" ")
        }

        fun normalizeShortcutUri(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            if (isDeepLinkUri(trimmed)) return trimmed
            return normalizeWebUrl(trimmed)
        }

        fun buildShortcutIntent(raw: String): Intent? {
            val normalized = normalizeShortcutUri(raw) ?: return null
            return runCatching {
                if (normalized.startsWith("intent:", ignoreCase = true)) {
                    Intent.parseUri(normalized, Intent.URI_INTENT_SCHEME).apply {
                        addCategory(Intent.CATEGORY_BROWSABLE)
                        component = null
                        selector = null
                    }
                } else {
                    Intent(Intent.ACTION_VIEW, normalized.toUri())
                }
            }.getOrNull()
        }

        /**
         * Preserves explicit http:// or https:// schemes, ports (:8123), .local mDNS hostnames,
         * and LAN IPv4 addresses. Defaults LAN/.local bare hosts to http:// and public hosts to https://.
         */
        fun normalizeWebUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            val hasScheme = trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            val candidate = if (hasScheme) {
                trimmed
            } else {
                val hostPart = trimmed.substringBefore("/")
                val isLocal = hostPart.contains(".local", ignoreCase = true) ||
                    LAN_IP_REGEX.matches(trimmed) ||
                    hostPart.contains(":")
                val scheme = if (isLocal) "http://" else "https://"
                scheme + trimmed
            }
            return runCatching {
                val uri = URI(candidate)
                val scheme = uri.scheme?.lowercase()
                if ((scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()) {
                    uri.toASCIIString()
                } else {
                    null
                }
            }.getOrNull()
        }

        fun extractHostLabel(url: String): String = runCatching {
            if (url.startsWith("intent:", ignoreCase = true)) {
                return "Shortcut"
            }
            val uri = URI(url)
            uri.host?.removePrefix("www.")?.takeIf { it.isNotBlank() }
                ?: uri.scheme?.takeIf { it.isNotBlank() }
                ?: url
        }.getOrDefault(url)
    }
}
