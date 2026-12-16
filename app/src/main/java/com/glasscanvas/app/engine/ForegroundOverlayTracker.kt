package com.glasscanvas.app.engine

import android.os.SystemClock
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

object ForegroundOverlayTracker {
    const val LAUNCH_PENDING_TIMEOUT_MS = 1_200L
    const val OVERLAY_CLOSE_SETTLE_MS = 150L

    private val activeCount = AtomicInteger(0)
    private val launchPendingUntilMs = AtomicLong(0L)
    private val lastOverlayClosedUptimeMs = AtomicLong(0L)
    private val listeners = CopyOnWriteArraySet<() -> Unit>()

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun markLaunchPending(nowUptimeMs: Long = SystemClock.uptimeMillis()) {
        launchPendingUntilMs.set(nowUptimeMs + LAUNCH_PENDING_TIMEOUT_MS)
        notifyListeners()
    }

    fun clearLaunchPending() {
        if (launchPendingUntilMs.getAndSet(0L) != 0L) {
            notifyListeners()
        }
    }

    fun onOverlayStarted() {
        launchPendingUntilMs.set(0L)
        activeCount.incrementAndGet()
        notifyListeners()
    }

    fun onOverlayStopped(nowUptimeMs: Long = SystemClock.uptimeMillis()) {
        val remaining = activeCount.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
        if (remaining == 0) {
            lastOverlayClosedUptimeMs.set(nowUptimeMs)
        }
        notifyListeners()
    }

    fun hasActiveOverlay(): Boolean = activeCount.get() > 0

    fun isOverlayOrLaunchPending(nowUptimeMs: Long = SystemClock.uptimeMillis()): Boolean {
        if (activeCount.get() > 0) return true
        val pendingUntil = launchPendingUntilMs.get()
        if (pendingUntil > nowUptimeMs) return true
        if (pendingUntil != 0L) {
            launchPendingUntilMs.compareAndSet(pendingUntil, 0L)
        }
        return false
    }

    fun isWithinCloseSettleWindow(nowUptimeMs: Long = SystemClock.uptimeMillis()): Boolean {
        val closedAt = lastOverlayClosedUptimeMs.get()
        if (closedAt <= 0L) return false
        val elapsed = nowUptimeMs - closedAt
        return elapsed in 0L until OVERLAY_CLOSE_SETTLE_MS
    }

    internal fun resetForTest() {
        activeCount.set(0)
        launchPendingUntilMs.set(0L)
        lastOverlayClosedUptimeMs.set(0L)
        listeners.clear()
    }

    private fun notifyListeners() {
        listeners.forEach { runCatching { it() } }
    }
}
