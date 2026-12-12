package com.glasscanvas.app.data.telemetry

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import com.glasscanvas.app.domain.model.DockItem
import com.glasscanvas.app.domain.model.DockItemType
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class DockIconCache(
    private val appScope: CoroutineScope,
    private val quickDockResolver: QuickDockResolver,
    private val faviconFetcher: FaviconFetcher,
    private val qsTileScanner: QsTileScanner? = null
) {
    private val cache = LruCache<String, Bitmap>(MAX_CACHE_ENTRIES)
    private val inFlight = ConcurrentHashMap.newKeySet<String>()
    private val _versionFlow = MutableStateFlow(0)
    val versionFlow: StateFlow<Int> = _versionFlow.asStateFlow()

    fun iconKeyFor(item: DockItem): String? {
        if (item.itemType == DockItemType.UTILITY) return null
        if (item.itemType == DockItemType.QS_TILE) {
            val component = item.qsComponentName?.takeIf { it.isNotBlank() }
            if (component != null) return "qs:$component"
            val pkg = item.packageName?.takeIf { it.isNotBlank() }
            return pkg?.let { "app:$it" }
        }
        val pkg = item.packageName?.takeIf { it.isNotBlank() }
        if (pkg != null && item.itemType == DockItemType.APP) {
            return "app:$pkg"
        }
        val url = item.url?.takeIf { it.isNotBlank() }
        if (url != null) {
            return "url:$url"
        }
        if (pkg != null) {
            return "app:$pkg"
        }
        return null
    }

    fun getOrLoadIcon(item: DockItem): Bitmap? {
        val key = iconKeyFor(item) ?: return null
        val cached = synchronized(cache) { cache.get(key) }
        if (cached != null && !cached.isRecycled) {
            return cached
        }
        if (!inFlight.add(key)) {
            return null
        }

        appScope.launch(Dispatchers.IO) {
            try {
                val loaded = when {
                    key.startsWith("qs:") -> {
                        val component = key.removePrefix("qs:")
                        qsTileScanner?.loadTileIcon(component)?.let { drawableToBitmap(it) }
                    }
                    key.startsWith("app:") -> {
                        val pkg = key.removePrefix("app:")
                        quickDockResolver.loadAppIcon(pkg)?.let { drawableToBitmap(it) }
                    }
                    key.startsWith("url:") -> {
                        val url = key.removePrefix("url:")
                        faviconFetcher.fetchFavicon(url)?.let { bmp ->
                            if (bmp.width > MAX_ICON_PX || bmp.height > MAX_ICON_PX) {
                                bmp.scale(MAX_ICON_PX, MAX_ICON_PX)
                            } else {
                                bmp
                            }
                        }
                    }
                    else -> null
                }
                if (loaded != null && !loaded.isRecycled) {
                    synchronized(cache) { cache.put(key, loaded) }
                    _versionFlow.update { it + 1 }
                }
            } finally {
                inFlight.remove(key)
            }
        }
        return null
    }

    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
            val bmp = drawable.bitmap
            return if (bmp.width > MAX_ICON_PX || bmp.height > MAX_ICON_PX) {
                bmp.scale(MAX_ICON_PX, MAX_ICON_PX)
            } else {
                bmp
            }
        }
        val width = drawable.intrinsicWidth.takeIf { it > 0 }?.coerceAtMost(MAX_ICON_PX) ?: MAX_ICON_PX
        val height = drawable.intrinsicHeight.takeIf { it > 0 }?.coerceAtMost(MAX_ICON_PX) ?: MAX_ICON_PX
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    companion object {
        private const val MAX_CACHE_ENTRIES = 64
        private const val MAX_ICON_PX = 96
    }
}
