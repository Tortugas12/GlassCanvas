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

    @Test
    fun `evaluateMathOrNull supports powers implied multiplication and thousands separators`() {
        val expected = mapOf(
            "2^10" to "1024",
            "2^3^2" to "512",
            "-2^2" to "-4",
            "(-2)^2" to "4",
            "2^-1" to "0.5",
            "3*2^2" to "12",
            "2(3)" to "6",
            "(1+2)(3+4)" to "21",
            "6/2(3)" to "9",
            "1,000+1" to "1001",
            "1,234,567.5+0.5" to "1234568",
            "2^100" to "1.2676506E+30",
            "10^-9" to "1E-9"
        )
        expected.forEach { (query, result) ->
            assertEquals(query, result, GlobalSearchEngine.evaluateMathOrNull(query))
        }
    }

    @Test
    fun `evaluateMathOrNull rejects commas out of place and powers without a real result`() {
        listOf("1,5+1", "1000,000+1", "1,0000+1", "1,00+1", ",100+1", "1,000", "2^", "2()", "9^9^9", "(-8)^0.5", "0^-1")
            .forEach { query -> assertNull(query, GlobalSearchEngine.evaluateMathOrNull(query)) }
    }
}
