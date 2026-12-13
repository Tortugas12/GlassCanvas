package com.glasscanvas.app.data.telemetry

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.util.Locale

data class MediaAppInfo(
    val packageName: String,
    val displayName: String,
    val isPinned: Boolean = false
)

class InstalledMediaAppScanner(context: Context) {
    private val appContext = context.applicationContext

    fun scanInstalledMediaApps(
        pinned: List<String> = emptyList(),
        hidden: Set<String> = emptySet(),
        activePackages: Set<String> = emptySet()
    ): List<MediaAppInfo> {
        val pm = appContext.packageManager
        val discovered = LinkedHashMap<String, MediaAppInfo>()

        // 1. Curated known media allowlist
        for ((pkg, fallbackName) in KNOWN_MEDIA_PACKAGES) {
            if (isPackageInstalled(pm, pkg)) {
                discovered[pkg] = MediaAppInfo(
                    packageName = pkg,
                    displayName = resolveLabel(pm, pkg, fallbackName)
                )
            }
        }

        // 2. MediaBrowserService & Media3 MediaSessionService discovery
        val serviceActions = listOf(
            ACTION_MEDIA_BROWSER_SERVICE,
            ACTION_MEDIA3_SESSION_SERVICE
        )
        for (action in serviceActions) {
            val services = runCatching {
                pm.queryIntentServices(Intent(action), PackageManager.ResolveInfoFlags.of(0L))
            }.getOrDefault(emptyList())
            for (resolveInfo in services) {
                val pkg = resolveInfo.serviceInfo?.packageName ?: continue
                if (pkg in discovered) continue
                if (isDenylisted(pkg)) continue
                if (!hasLauncherActivity(pm, pkg)) continue
                discovered[pkg] = MediaAppInfo(
                    packageName = pkg,
                    displayName = resolveLabel(pm, pkg, KNOWN_MEDIA_PACKAGES[pkg] ?: pkg)
                )
            }
        }

        // 3. Currently active MediaSession packages (excluding denylisted system packages)
        for (pkg in activePackages) {
            if (pkg.isBlank() || pkg in discovered || isDenylisted(pkg)) continue
            discovered[pkg] = MediaAppInfo(
                packageName = pkg,
                displayName = resolveLabel(pm, pkg, KNOWN_MEDIA_PACKAGES[pkg] ?: pkg)
            )
        }

        // 4. User-pinned packages (even if non-standard media app)
        for (pkg in pinned) {
            if (pkg.isBlank() || pkg in discovered) continue
            if (isPackageInstalled(pm, pkg)) {
                discovered[pkg] = MediaAppInfo(
                    packageName = pkg,
                    displayName = resolveLabel(pm, pkg, KNOWN_MEDIA_PACKAGES[pkg] ?: pkg),
                    isPinned = true
                )
            }
        }

        return applyUserOrdering(
            discovered = discovered.values.toList(),
            pinned = pinned,
            hidden = hidden
        )
    }

    fun resolveDisplayName(packageName: String): String {
        if (packageName.isBlank()) return ""
        return resolveLabel(appContext.packageManager, packageName, KNOWN_MEDIA_PACKAGES[packageName] ?: packageName)
    }

    private fun isPackageInstalled(pm: PackageManager, packageName: String): Boolean = runCatching {
        pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
        true
    }.getOrDefault(false)

    private fun hasLauncherActivity(pm: PackageManager, packageName: String): Boolean = runCatching {
        pm.getLaunchIntentForPackage(packageName) != null
    }.getOrDefault(false)

    private fun resolveLabel(pm: PackageManager, packageName: String, fallback: String): String = runCatching {
        val info = pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
        pm.getApplicationLabel(info).toString().trim().ifBlank { fallback }
    }.getOrDefault(fallback)

    companion object {
        const val ACTION_MEDIA_BROWSER_SERVICE = "android.media.browse.MediaBrowserService"
        const val ACTION_MEDIA3_SESSION_SERVICE = "androidx.media3.session.MediaSessionService"

        /**
         * Curated 25-app known media allowlist (ordered by mainstream priority).
         */
        val KNOWN_MEDIA_PACKAGES: Map<String, String> = linkedMapOf(
            "com.spotify.music" to "Spotify",
            "com.google.android.apps.youtube.music" to "YouTube Music",
            "com.google.android.youtube" to "YouTube",
            "com.apple.android.music" to "Apple Music",
            "com.amazon.mp3" to "Amazon Music",
            "com.pandora.android" to "Pandora",
            "com.soundcloud.android" to "SoundCloud",
            "com.aspiro.tidal" to "TIDAL",
            "deezer.android.app" to "Deezer",
            "com.qobuz.music" to "Qobuz",
            "com.audible.application" to "Audible",
            "au.com.shiftyjelly.pocketcasts" to "Pocket Casts",
            "com.bambuna.podcastaddict" to "Podcast Addict",
            "com.clearchannel.iheartradio.controller" to "iHeartRadio",
            "tunein.player" to "TuneIn Radio",
            "com.sirius" to "SiriusXM",
            "com.bandcamp.android" to "Bandcamp",
            "com.maxmpz.audioplayer" to "Poweramp",
            "org.videolan.vlc" to "VLC",
            "com.plexapp.android" to "Plex",
            "tv.plex.labs.plexamp" to "Plexamp",
            "com.sec.android.app.music" to "Samsung Music",
            "com.spotify.lite" to "Spotify Lite",
            "com.anghami" to "Anghami",
            "com.jio.media.jiobeats" to "JioSaavn"
        )

        val DENYLISTED_PACKAGES: Set<String> = setOf(
            "android",
            "com.android.systemui",
            "com.android.bluetooth",
            "com.android.telecom",
            "com.android.phone",
            "com.android.settings",
            "com.android.vending",
            "com.android.car",
            "com.google.android.gms",
            "com.google.android.gsf",
            "com.google.android.googlequicksearchbox",
            "com.google.android.projection.gearhead",
            "com.samsung.android.bixby.agent",
            "com.glasscanvas.app"
        )

        private val DENYLISTED_PREFIXES: List<String> = listOf(
            "com.android.providers.",
            "com.android.internal.",
            "com.google.android.ext.",
            "com.android.server."
        )

        fun isKnownMediaApp(packageName: String): Boolean = packageName in KNOWN_MEDIA_PACKAGES

        fun isDenylisted(packageName: String): Boolean {
            if (packageName.isBlank()) return true
            if (packageName in DENYLISTED_PACKAGES) return true
            return DENYLISTED_PREFIXES.any { packageName.startsWith(it) }
        }

        fun filterDiscovered(
            candidates: List<MediaAppInfo>,
            pinned: List<String> = emptyList()
        ): List<MediaAppInfo> {
            val pinnedSet = pinned.toSet()
            return candidates
                .filter { it.packageName.isNotBlank() }
                .filter { it.packageName in pinnedSet || !isDenylisted(it.packageName) }
                .distinctBy { it.packageName }
        }

        fun applyUserOrdering(
            discovered: List<MediaAppInfo>,
            pinned: List<String>,
            hidden: Set<String>
        ): List<MediaAppInfo> {
            val filtered = filterDiscovered(discovered, pinned)
                .filterNot { it.packageName in hidden }
            val byPackage = filtered.associateBy { it.packageName }
            val knownOrder = KNOWN_MEDIA_PACKAGES.keys.withIndex().associate { (index, pkg) -> pkg to index }

            val orderedPinned = pinned
                .distinct()
                .filterNot { it in hidden }
                .mapNotNull { pkg -> byPackage[pkg]?.copy(isPinned = true) }

            val pinnedKeys = orderedPinned.mapTo(HashSet()) { it.packageName }
            val remaining = filtered
                .filterNot { it.packageName in pinnedKeys }
                .map { it.copy(isPinned = false) }
                .sortedWith(
                    compareBy<MediaAppInfo>(
                        { knownOrder[it.packageName] ?: Int.MAX_VALUE },
                        { it.displayName.lowercase(Locale.ROOT) },
                        { it.packageName }
                    )
                )

            return orderedPinned + remaining
        }
    }
}
