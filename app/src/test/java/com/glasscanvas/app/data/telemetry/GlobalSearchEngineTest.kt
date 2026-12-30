package com.glasscanvas.app.data.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlobalSearchEngineTest {

    @Test
    fun `evaluateMathOrNull computes arithmetic expressions with precedence and parentheses`() {
        assertEquals("7", GlobalSearchEngine.evaluateMathOrNull("2 + 5"))
        assertEquals("14", GlobalSearchEngine.evaluateMathOrNull("2 + 3 * 4"))
        assertEquals("20", GlobalSearchEngine.evaluateMathOrNull("(2 + 3) * 4"))
        assertEquals("3.5", GlobalSearchEngine.evaluateMathOrNull("7 / 2"))
        assertEquals("-6", GlobalSearchEngine.evaluateMathOrNull("-2 * 3"))
        assertEquals("6.25", GlobalSearchEngine.evaluateMathOrNull("2.5 * 2.5"))
    }

    @Test
    fun `evaluateMathOrNull rejects bare numbers invalid syntax and division by zero`() {
        assertNull(GlobalSearchEngine.evaluateMathOrNull(""))
        assertNull(GlobalSearchEngine.evaluateMathOrNull("42"))
        assertNull(GlobalSearchEngine.evaluateMathOrNull("2 +"))
        assertNull(GlobalSearchEngine.evaluateMathOrNull("2 + abc"))
        assertNull(GlobalSearchEngine.evaluateMathOrNull("10 / 0"))
        assertNull(GlobalSearchEngine.evaluateMathOrNull("(2 + 3"))
    }

    @Test
    fun `isDirectUrl and buildWebIntentUri distinguish URLs from web queries`() {
        assertTrue(GlobalSearchEngine.isDirectUrl("github.com/Tortugas12"))
        assertTrue(GlobalSearchEngine.isDirectUrl("https://developer.android.com"))
        assertFalse(GlobalSearchEngine.isDirectUrl("android wallpaper"))
        assertFalse(GlobalSearchEngine.isDirectUrl("2 + 2"))

        assertEquals(
            "https://github.com/Tortugas12",
            GlobalSearchEngine.buildWebIntentUri("github.com/Tortugas12")
        )
        assertEquals(
            "https://developer.android.com",
            GlobalSearchEngine.buildWebIntentUri("https://developer.android.com")
        )
        assertEquals(
            "https://www.google.com/search?q=android+wallpaper",
            GlobalSearchEngine.buildWebIntentUri("android wallpaper")
        )
        assertNull(GlobalSearchEngine.buildWebIntentUri("   "))
    }

    @Test
    fun `rankApps prioritizes prefix matches before substring and package matches`() {
        val apps = listOf(
            InstalledAppEntry("com.example.cameratools", "Photo Tools"),
            InstalledAppEntry("com.android.camera", "Camera"),
            InstalledAppEntry("com.example.mycamera", "My Camera"),
            InstalledAppEntry("com.example.notes", "Notes")
        )
        val ranked = GlobalSearchEngine.rankApps(apps, "cam")
        assertEquals("com.android.camera", ranked.first().packageName)
        assertEquals(
            setOf("com.android.camera", "com.example.cameratools", "com.example.mycamera"),
            ranked.map { it.packageName }.toSet()
        )
        assertEquals(1, GlobalSearchEngine.rankApps(apps, "cam", limit = 1).size)
        assertTrue(GlobalSearchEngine.rankApps(apps, "  ").isEmpty())
    }

    @Test
    fun `evaluateMathOrNull gives up on endless nesting instead of crashing`() {
        assertEquals("3", GlobalSearchEngine.evaluateMathOrNull("(".repeat(20) + "1 + 2" + ")".repeat(20)))
        assertNull(GlobalSearchEngine.evaluateMathOrNull("(".repeat(100_000)))
        assertNull(GlobalSearchEngine.evaluateMathOrNull("1" + "-".repeat(100_000) + "1"))
    }
}
