package com.glasscanvas.app.engine

import java.util.concurrent.atomic.AtomicInteger

object ForegroundOverlayTracker {
    private val activeCount = AtomicInteger(0)

    fun onOverlayStarted() {
        activeCount.incrementAndGet()
    }

    fun onOverlayStopped() {
        activeCount.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
    }

    fun hasActiveOverlay(): Boolean = activeCount.get() > 0

    internal fun resetForTest() {
        activeCount.set(0)
    }
}
