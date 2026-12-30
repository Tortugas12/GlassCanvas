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
import com.glasscanvas.app.engine.showMessage
import java.net.URI
import java.util.concurrent.Executors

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
    private val shellExecutor = Executors.newSingleThreadExecutor()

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
                item.itemType == DockItemType.QS_TILE -> {
                    val fallback = item.qsComponentName
                        ?.substringAfterLast('.')
                        ?.takeIf { it.isNotBlank() }
                        ?: item.packageName
                        ?: "Quick Tile"
                    ResolvedDockItem(
                        item = item,
                        displayLabel = item.label.ifBlank { fallback },
                        isLaunchableApp = false
                    )
                }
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

    /** Opens [item], or tells the user why nothing opened. */
    fun launchDockItem(
        context: Context,
        item: DockItem,
        utilityExecutor: DockUtilityExecutor? = null,
        shizukuBridge: ShizukuBridge? = null,
        vpnActive: Boolean = false,
        moduleId: String? = null,
        profileName: String? = null,
        originX: Float = 0.5f,
        originY: Float = 0.5f
    ): Boolean {
        val isOpened = openDockItem(
            context = context,
            item = item,
            utilityExecutor = utilityExecutor,
            shizukuBridge = shizukuBridge,
            vpnActive = vpnActive,
            moduleId = moduleId,
            profileName = profileName,
            originX = originX,
            originY = originY
        )
        if (!isOpened) {
            launchFailureMessage(item)?.let { showMessage(appContext, it) }
        }
        return isOpened
    }

    private fun openDockItem(
        context: Context,
        item: DockItem,
        utilityExecutor: DockUtilityExecutor?,
        shizukuBridge: ShizukuBridge?,
        vpnActive: Boolean,
        moduleId: String?,
        profileName: String?,
        originX: Float,
        originY: Float
    ): Boolean {
        if (item.itemType == DockItemType.QS_TILE) {
            return launchQsTile(
                context = context,
                item = item,
                shizukuBridge = shizukuBridge,
                vpnActive = vpnActive
            )
        }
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

    private fun launchQsTile(
        context: Context,
        item: DockItem,
        shizukuBridge: ShizukuBridge?,
        vpnActive: Boolean
    ): Boolean {
        val component = item.qsComponentName?.takeIf { it.isNotBlank() }
        val hostPkg = item.packageName?.takeIf { it.isNotBlank() }
            ?: component?.substringBefore('/')?.takeIf { it.isNotBlank() }

        if (component != null && shizukuBridge?.status() == ShizukuStatus.READY) {
            shellExecutor.execute {
                val ok = shizukuBridge.clickQsTile(component)
                if (!ok && !launchQsTileFallback(context, hostPkg, vpnActive)) {
                    launchFailureMessage(item)?.let { showMessage(appContext, it) }
                }
            }
            return true
        }
        return launchQsTileFallback(context, hostPkg, vpnActive)
    }

    private fun launchQsTileFallback(
        context: Context,
        hostPkg: String?,
        vpnActive: Boolean
    ): Boolean {
        if (hostPkg == TAILSCALE_PACKAGE) {
            val action = if (vpnActive) TAILSCALE_DISCONNECT_ACTION else TAILSCALE_CONNECT_ACTION
            val sent = runCatching {
                val intent = Intent(action).apply {
                    setPackage(TAILSCALE_PACKAGE)
                }
                context.sendBroadcast(intent)
                true
            }.getOrDefault(false)
            if (sent) return true
        }
        if (hostPkg != null) {
            val intent = buildLaunchIntent(hostPkg)
            if (intent != null && BalLaunchHelper.startActivitySafely(context, intent)) {
                return true
            }
        }
        return false
    }

    companion object {
        private const val TAILSCALE_PACKAGE = "com.tailscale.ipn"
        private const val TAILSCALE_CONNECT_ACTION = "com.tailscale.ipn.CONNECT_VPN"
        private const val TAILSCALE_DISCONNECT_ACTION = "com.tailscale.ipn.DISCONNECT_VPN"
        private val LAN_IP_REGEX = Regex(
            """^(localhost|127\.\d+\.\d+\.\d+|10\.\d+\.\d+\.\d+|192\.168\.\d+\.\d+|172\.(1[6-9]|2\d|3[0-1])\.\d+\.\d+|\[::1])(:\d+)?(/.*)?$""",
            RegexOption.IGNORE_CASE
        )
        private val SCHEME_PREFIX_REGEX = Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*:.*""")

        /** `null` for items that already report their own failures. */
        internal fun launchFailureMessage(item: DockItem): String? = when (item.itemType) {
            DockItemType.UTILITY -> null
            DockItemType.APP,
            DockItemType.QS_TILE -> {
                val name = item.label.ifBlank { "This app" }
                "$name can't be opened. It may have been removed or turned off."
            }
            else -> "${item.label.ifBlank { "This shortcut" }} can't be opened."
        }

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
                        clipData = null
                        removeFlags(
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                                Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
                        )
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
