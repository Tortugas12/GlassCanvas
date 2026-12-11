package com.glasscanvas.app.data.telemetry

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.core.graphics.scale
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FaviconFetcher(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val cacheDir = File(context.applicationContext.cacheDir, "favicons").apply { mkdirs() }
    private val memoryCache = LruCache<String, Bitmap>(MAX_MEMORY_ENTRIES)

    suspend fun fetchFavicon(rawUrl: String): Bitmap? = withContext(ioDispatcher) {
        val normalized = QuickDockResolver.normalizeWebUrl(rawUrl) ?: return@withContext null
        val cacheKey = sha256Hex(normalized)

        memoryCache.get(cacheKey)?.let { return@withContext it }

        val diskFile = File(cacheDir, "$cacheKey.png")
        if (diskFile.exists() && diskFile.length() > 0L) {
            val cached = runCatching { BitmapFactory.decodeFile(diskFile.absolutePath) }.getOrNull()
            if (cached != null) {
                memoryCache.put(cacheKey, cached)
                return@withContext cached
            }
        }

        val candidates = buildCandidateIconUrls(normalized)
        for (iconUrl in candidates) {
            val bitmap = downloadAndScaleBitmap(iconUrl) ?: continue
            savePngToDisk(bitmap, diskFile)
            memoryCache.put(cacheKey, bitmap)
            return@withContext bitmap
        }

        val htmlIconUrl = discoverIconFromHtmlHead(normalized)
        if (htmlIconUrl != null) {
            val bitmap = downloadAndScaleBitmap(htmlIconUrl)
            if (bitmap != null) {
                savePngToDisk(bitmap, diskFile)
                memoryCache.put(cacheKey, bitmap)
                return@withContext bitmap
            }
        }

        null
    }

    private fun downloadAndScaleBitmap(urlString: String): Bitmap? = runCatching {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", "GlassCanvas-Android/1.0")
        }
        try {
            if (conn.responseCode !in 200..299) return null
            val bytes = conn.inputStream.use { input ->
                val raw = input.readNBytes(MAX_ICON_BYTES)
                if (raw.isEmpty()) return null
                raw
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            if (decoded.width == TARGET_SIZE_PX && decoded.height == TARGET_SIZE_PX) {
                decoded
            } else {
                decoded.scale(TARGET_SIZE_PX, TARGET_SIZE_PX)
            }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun discoverIconFromHtmlHead(pageUrl: String): String? = runCatching {
        val conn = (URL(pageUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", "GlassCanvas-Android/1.0")
        }
        try {
            if (conn.responseCode !in 200..299) return null
            val headBytes = conn.inputStream.use { it.readNBytes(MAX_HTML_HEAD_BYTES) }
            val html = String(headBytes, StandardCharsets.UTF_8)
            val href = extractIconHrefFromHtml(html) ?: return null
            URI(pageUrl).resolve(href).toASCIIString()
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun savePngToDisk(bitmap: Bitmap, file: File) {
        runCatching {
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val TARGET_SIZE_PX = 96
        private const val MAX_MEMORY_ENTRIES = 64
        private const val MAX_ICON_BYTES = 512 * 1024
        private const val MAX_HTML_HEAD_BYTES = 32 * 1024
        private const val CONNECT_TIMEOUT_MS = 5_000
        private const val READ_TIMEOUT_MS = 6_000

        private val LINK_ICON_REGEX = Regex(
            """<link[^>]*rel=["'][^"']*icon[^"']*["'][^>]*href=["']([^"']+)["']""",
            setOf(RegexOption.IGNORE_CASE)
        )
        private val HREF_FIRST_ICON_REGEX = Regex(
            """<link[^>]*href=["']([^"']+)["'][^>]*rel=["'][^"']*icon[^"']*["']""",
            setOf(RegexOption.IGNORE_CASE)
        )

        fun buildCandidateIconUrls(normalizedUrl: String): List<String> = runCatching {
            val uri = URI(normalizedUrl)
            val scheme = uri.scheme ?: return emptyList()
            val host = uri.host ?: return emptyList()
            val portPart = if (uri.port != -1) ":${uri.port}" else ""
            val origin = "$scheme://$host$portPart"
            listOf(
                "$origin/apple-touch-icon.png",
                "$origin/favicon.ico"
            )
        }.getOrDefault(emptyList())

        fun extractIconHrefFromHtml(html: String): String? =
            LINK_ICON_REGEX.find(html)?.groupValues?.getOrNull(1)
                ?: HREF_FIRST_ICON_REGEX.find(html)?.groupValues?.getOrNull(1)
    }
}
