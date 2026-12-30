package com.glasscanvas.app.data.telemetry

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MediaSessionSwitchTest {

    private class FakeMediaControllerHandle(
        override val tokenId: Any,
        override val packageName: String,
        var title: String,
        var artist: String,
        override var isPlaying: Boolean = false,
        override var isBuffering: Boolean = false
    ) : MediaControllerHandle {
        var playCalls = 0
        var pauseCalls = 0
        var lastSeekPositionMs: Long? = null
        private var onChanged: (() -> Unit)? = null
        private var onDestroyed: (() -> Unit)? = null

        override fun toSnapshot(): MediaPlaybackSnapshot = MediaPlaybackSnapshot(
            hasActiveSession = true,
            packageName = packageName,
            title = title,
            artist = artist,
            isPlaying = isPlaying
        )

        override fun play() {
            playCalls += 1
            isPlaying = true
        }

        override fun pause() {
            pauseCalls += 1
            isPlaying = false
            isBuffering = false
        }

        override fun skipToPrevious() = Unit
        override fun skipToNext() = Unit
        override fun seekTo(positionMs: Long) {
            lastSeekPositionMs = positionMs
        }

        override fun registerCallback(onChanged: () -> Unit, onDestroyed: () -> Unit) {
            this.onChanged = onChanged
            this.onDestroyed = onDestroyed
        }

        override fun unregisterCallback() {
            onChanged = null
            onDestroyed = null
        }

        fun emitMetadataChange() {
            onChanged?.invoke()
        }
    }

    private class FakeBackend : MediaSessionBackend {
        var sessions: List<MediaControllerHandle> = emptyList()
        var accessGranted = true
        var startCalls = 0
        private var listener: ((List<MediaControllerHandle>) -> Unit)? = null

        override fun startObserving(onSessionsChanged: (List<MediaControllerHandle>) -> Unit): Boolean {
            if (!accessGranted) return false
            startCalls += 1
            listener = onSessionsChanged
            return true
        }

        override fun stopObserving() {
            listener = null
        }

        override fun getActiveSessions(): List<MediaControllerHandle> = sessions

        override fun resolveAppLabel(packageName: String): String =
            InstalledMediaAppScanner.KNOWN_MEDIA_PACKAGES[packageName] ?: packageName

        fun notifySessions(newSessions: List<MediaControllerHandle>) {
            sessions = newSessions
            listener?.invoke(newSessions)
        }
    }

    private class FakeWaker : MediaWaker {
        val warmedPackages = mutableListOf<String>()
        val wokenAndPlayedPackages = mutableListOf<String>()

        override suspend fun warmInBackground(packageName: String): Boolean {
            warmedPackages += packageName
            return true
        }

        override suspend fun wakeAndPlay(packageName: String): Boolean {
            wokenAndPlayedPackages += packageName
            return true
        }
    }

    @Test
    fun `switchToPackage pauses outgoing playing source stays paused and ignores stale callbacks during grace period`() = runTest {
        var nowMs = 1_000L
        val spotify = FakeMediaControllerHandle(
            tokenId = "tok-spotify",
            packageName = "com.spotify.music",
            title = "Midnight City",
            artist = "M83",
            isPlaying = true
        )
        val backend = FakeBackend().apply { sessions = listOf(spotify) }
        val waker = FakeWaker()
        val controller = MediaSessionController(
            backend = backend,
            mediaBackgroundWaker = waker,
            scope = this,
            clockMs = { nowMs }
        )

        controller.start()
        assertEquals("com.spotify.music", controller.mediaFlow.value.packageName)
        assertTrue(controller.mediaFlow.value.isPlaying)

        // Switch to cold Apple Music
        controller.switchToPackage("com.apple.android.music")

        // Outgoing Spotify must be paused
        assertEquals(1, spotify.pauseCalls)
        // Warm-up called, NOT wakeAndPlay
        assertEquals(listOf("com.apple.android.music"), waker.warmedPackages)
        assertTrue(waker.wokenAndPlayedPackages.isEmpty())
        // State shows Apple Music paused/ready
        val snap = controller.mediaFlow.value
        assertEquals("com.apple.android.music", snap.packageName)
        assertEquals("Apple Music", snap.title)
        assertFalse(snap.isPlaying)
        assertFalse(snap.hasActiveSession)

        // Simulate stale outgoing Spotify session update 5s later (within 15s grace period)
        nowMs += 5_000L
        spotify.isPlaying = true
        backend.notifySessions(listOf(spotify))
        spotify.emitMetadataChange()

        // Must NOT hijack Apple Music
        assertEquals("com.apple.android.music", controller.mediaFlow.value.packageName)
        assertFalse(controller.mediaFlow.value.isPlaying)

        // When Apple Music publishes its own session (paused) during grace period, accept it
        val apple = FakeMediaControllerHandle(
            tokenId = "tok-apple",
            packageName = "com.apple.android.music",
            title = "Starlight",
            artist = "Muse",
            isPlaying = false
        )
        backend.notifySessions(listOf(spotify, apple))
        assertEquals("com.apple.android.music", controller.mediaFlow.value.packageName)
        assertEquals("Starlight", controller.mediaFlow.value.title)
        assertTrue(controller.mediaFlow.value.hasActiveSession)
        assertFalse(controller.mediaFlow.value.isPlaying)
    }

    @Test
    fun `playPause wakes cold pinned package via wakeAndPlay and grace period expires after 15s`() = runTest {
        var nowMs = 10_000L
        val backend = FakeBackend()
        val waker = FakeWaker()
        val controller = MediaSessionController(
            backend = backend,
            mediaBackgroundWaker = waker,
            scope = this,
            clockMs = { nowMs }
        )
        controller.start()

        controller.switchToPackage("org.videolan.vlc")
        assertEquals(listOf("org.videolan.vlc"), waker.warmedPackages)
        assertTrue(waker.wokenAndPlayedPackages.isEmpty())

        // Tapping Play on cold pinned app dispatches wakeAndPlay
        controller.playPause()
        advanceUntilIdle()
        assertEquals(listOf("org.videolan.vlc"), waker.wokenAndPlayedPackages)

        // After 15s grace period expires, a genuinely playing session can take over
        nowMs += MediaSessionController.SOURCE_SWITCH_GRACE_PERIOD_MS + 1_000L
        val ytMusic = FakeMediaControllerHandle(
            tokenId = "tok-ytm",
            packageName = "com.google.android.apps.youtube.music",
            title = "Dreams",
            artist = "Fleetwood Mac",
            isPlaying = true
        )
        backend.notifySessions(listOf(ytMusic))
        assertEquals("com.google.android.apps.youtube.music", controller.mediaFlow.value.packageName)
        assertTrue(controller.mediaFlow.value.isPlaying)
    }

    @Test
    fun `media shows up once notification access connects and survives a repeated restart`() = runTest {
        val player = FakeMediaControllerHandle("tok", "com.spotify.music", "Song", "Artist", isPlaying = true)
        val backend = FakeBackend().apply {
            sessions = listOf(player)
            accessGranted = false
        }
        val controller = MediaSessionController(
            backend = backend,
            mediaBackgroundWaker = FakeWaker(),
            scope = this,
            clockMs = { 1_000L }
        )

        controller.start()
        assertFalse(controller.mediaFlow.value.hasActiveSession)

        backend.accessGranted = true
        controller.restart()
        assertEquals("Song", controller.mediaFlow.value.title)

        controller.restart()
        assertEquals(2, backend.startCalls)
        player.title = "Next song"
        player.emitMetadataChange()
        assertEquals("Next song", controller.mediaFlow.value.title)
    }
}
