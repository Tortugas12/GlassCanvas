package com.glasscanvas.app.data.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstalledMediaAppScannerTest {

    @Test
    fun `curated allowlist contains 25 known media apps`() {
        assertEquals(25, InstalledMediaAppScanner.KNOWN_MEDIA_PACKAGES.size)
        assertTrue(InstalledMediaAppScanner.isKnownMediaApp("com.spotify.music"))
        assertTrue(InstalledMediaAppScanner.isKnownMediaApp("com.google.android.apps.youtube.music"))
        assertTrue(InstalledMediaAppScanner.isKnownMediaApp("com.apple.android.music"))
        assertTrue(InstalledMediaAppScanner.isKnownMediaApp("org.videolan.vlc"))
        assertFalse(InstalledMediaAppScanner.isKnownMediaApp("com.android.systemui"))
    }

    @Test
    fun `denylist filters out system and non-media packages`() {
        assertTrue(InstalledMediaAppScanner.isDenylisted("com.android.systemui"))
        assertTrue(InstalledMediaAppScanner.isDenylisted("com.android.bluetooth"))
        assertTrue(InstalledMediaAppScanner.isDenylisted("com.google.android.gms"))
        assertTrue(InstalledMediaAppScanner.isDenylisted("com.android.providers.media"))
        assertTrue(InstalledMediaAppScanner.isDenylisted("com.glasscanvas.app"))
        assertTrue(InstalledMediaAppScanner.isDenylisted(""))
        assertFalse(InstalledMediaAppScanner.isDenylisted("com.spotify.music"))
        assertFalse(InstalledMediaAppScanner.isDenylisted("com.custom.player"))
    }

    @Test
    fun `applyUserOrdering prioritizes pinned order hides excluded apps and sorts remaining`() {
        val discovered = listOf(
            MediaAppInfo("com.android.systemui", "System UI"),
            MediaAppInfo("com.custom.beta", "Beta Player"),
            MediaAppInfo("org.videolan.vlc", "VLC"),
            MediaAppInfo("com.spotify.music", "Spotify"),
            MediaAppInfo("com.apple.android.music", "Apple Music"),
            MediaAppInfo("com.custom.alpha", "Alpha Player"),
            MediaAppInfo("com.spotify.music", "Spotify Duplicate")
        )

        val ordered = InstalledMediaAppScanner.applyUserOrdering(
            discovered = discovered,
            pinned = listOf("org.videolan.vlc", "com.custom.beta"),
            hidden = setOf("com.apple.android.music")
        )

        assertEquals(
            listOf(
                "org.videolan.vlc",
                "com.custom.beta",
                "com.spotify.music",
                "com.custom.alpha"
            ),
            ordered.map { it.packageName }
        )
        assertTrue(ordered[0].isPinned)
        assertTrue(ordered[1].isPinned)
        assertFalse(ordered[2].isPinned)
        assertFalse(ordered[3].isPinned)
    }

    @Test
    fun `hidden overrides pinned packages`() {
        val discovered = listOf(
            MediaAppInfo("com.spotify.music", "Spotify"),
            MediaAppInfo("org.videolan.vlc", "VLC")
        )
        val ordered = InstalledMediaAppScanner.applyUserOrdering(
            discovered = discovered,
            pinned = listOf("com.spotify.music"),
            hidden = setOf("com.spotify.music")
        )
        assertEquals(listOf("org.videolan.vlc"), ordered.map { it.packageName })
    }
}
