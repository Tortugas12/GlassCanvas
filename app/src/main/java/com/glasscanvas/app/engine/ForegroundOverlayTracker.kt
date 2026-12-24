package com.glasscanvas.app.engine

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

object ForegroundOverlayTracker {
    private val activeTokens = ConcurrentHashMap.newKeySet<Int>()
    private val legacyCount = AtomicInteger(0)

    fun onOverlayResumed(token: Int) {
        activeTokens.add(token)
    }

    fun onOverlayPaused(token: Int) {
        activeTokens.remove(token)
    }

    fun onOverlayStarted() {
        legacyCount.incrementAndGet()
    }

    fun onOverlayStopped() {
        legacyCount.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
    }

    fun hasActiveOverlay(): Boolean = activeTokens.isNotEmpty() || legacyCount.get() > 0

    internal fun resetForTest() {
        activeTokens.clear()
        legacyCount.set(0)
    }
}

