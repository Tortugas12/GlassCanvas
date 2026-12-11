package com.glasscanvas.app.data.telemetry

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import com.glasscanvas.app.domain.model.DockItem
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
            val pkg = item.packageName?.takeIf { it.isNotBlank() }
            if (pkg != null) {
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
            } else {
                val normalized = item.url?.let { normalizeWebUrl(it) }
                val label = item.label.ifBlank { extractHostLabel(normalized ?: item.url.orEmpty()) }
                ResolvedDockItem(
                    item = item,
                    displayLabel = label,
                    normalizedUrl = normalized,
                    isLaunchableApp = false
                )
            }
        }
    }

    companion object {
        private val LAN_IP_REGEX = Regex(
            """^(localhost|127\.\d+\.\d+\.\d+|10\.\d+\.\d+\.\d+|192\.168\.\d+\.\d+|172\.(1[6-9]|2\d|3[0-1])\.\d+\.\d+|\[::1])(:\d+)?(/.*)?$""",
            RegexOption.IGNORE_CASE
        )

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
            val uri = URI(url)
            uri.host?.removePrefix("www.") ?: url
        }.getOrDefault(url)
    }
}
