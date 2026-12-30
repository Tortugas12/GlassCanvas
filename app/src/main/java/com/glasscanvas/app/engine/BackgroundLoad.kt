package com.glasscanvas.app.engine

import java.util.concurrent.Executor

/**
 * Loads the latest requested value away from the drawing thread. While a new value loads, [get]
 * keeps returning the previous one. Call it from the thread that [deliver] runs on.
 */
internal class BackgroundLoad<K : Any, V : Any>(
    private val background: Executor,
    private val deliver: Executor,
    private val onFinished: () -> Unit,
    private val load: (K) -> V?
) {
    private var loadedKey: K? = null
    private var loadedValue: V? = null
    private var failedKey: K? = null
    private var pendingKey: K? = null

    /** Returns the best value there is right now, and starts loading [key] if that is not it. */
    fun get(key: K): V? {
        if (key == loadedKey || key == failedKey) {
            pendingKey = null
            return if (key == loadedKey) loadedValue else null
        }
        if (key != pendingKey) {
            pendingKey = key
            background.execute {
                val value = runCatching { load(key) }.getOrNull()
                deliver.execute { finish(key, value) }
            }
        }
        return loadedValue
    }

    fun hasFailed(key: K): Boolean = key == failedKey

    private fun finish(key: K, value: V?) {
        // Something else was asked for in the meantime.
        if (key != pendingKey) return
        pendingKey = null
        if (value == null) {
            failedKey = key
        } else {
            loadedKey = key
            loadedValue = value
            failedKey = null
        }
        onFinished()
    }
}
