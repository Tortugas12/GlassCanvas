package com.glasscanvas.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundLoadTest {

    private val queue = ArrayDeque<Runnable>()
    private val loadedKeys = mutableListOf<String>()
    private var finishedCount = 0
    private val photos = BackgroundLoad<String, String>(
        background = { queue += it },
        deliver = { it.run() },
        onFinished = { finishedCount++ },
        load = { key ->
            loadedKeys += key
            if (key == "broken") throw OutOfMemoryError() else "photo $key"
        }
    )

    private fun runQueue() {
        while (queue.isNotEmpty()) queue.removeFirst().run()
    }

    @Test
    fun `drawing never waits for the load and loads each value once`() {
        assertNull(photos.get("a"))
        assertNull(photos.get("a"))
        assertTrue(loadedKeys.isEmpty())

        runQueue()

        assertEquals("photo a", photos.get("a"))
        assertEquals(listOf("a"), loadedKeys)
        assertEquals(1, finishedCount)
    }

    @Test
    fun `the previous value stays until the new one is ready`() {
        photos.get("a")
        runQueue()

        assertEquals("photo a", photos.get("b"))
        runQueue()
        assertEquals("photo b", photos.get("b"))
    }

    @Test
    fun `a result that is no longer wanted is dropped`() {
        photos.get("a")
        runQueue()
        photos.get("b")
        photos.get("a")
        runQueue()

        assertEquals("photo a", photos.get("a"))
        assertEquals(1, finishedCount)
    }

    @Test
    fun `a failed load is reported once and not repeated`() {
        photos.get("broken")
        assertFalse(photos.hasFailed("broken"))
        runQueue()

        assertTrue(photos.hasFailed("broken"))
        assertNull(photos.get("broken"))
        runQueue()
        assertEquals(listOf("broken"), loadedKeys)
        assertEquals(1, finishedCount)
    }
}
