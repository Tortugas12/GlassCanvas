package com.glasscanvas.app.data.telemetry

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MediaSeekInterpolationTest {

    private class FakeSeekHandle(
        override val tokenId: Any = "tok-1",
        override val packageName: String = "com.spotify.music",
        override var isPlaying: Boolean = true,
        override var isBuffering: Boolean = false,
        var positionMs: Long = 30_000L,
        var durationMs: Long = 180_000L,
        var playbackSpeed: Float = 1f,
        var lastUpdateElapsedMs: Long = 1_000L
    ) : MediaControllerHandle {
        val seekCalls = mutableListOf<Long>()

        override fun toSnapshot(): MediaPlaybackSnapshot = MediaPlaybackSnapshot(
            hasActiveSession = true,
            packageName = packageName,
            title = "Track",
            artist = "Artist",
            isPlaying = isPlaying,
            positionMs = positionMs,
            durationMs = durationMs,
            playbackSpeed = playbackSpeed,
            lastPositionUpdateElapsedMs = lastUpdateElapsedMs
        )

        override fun play() = Unit
        override fun pause() = Unit
        override fun skipToPrevious() = Unit
        override fun skipToNext() = Unit
        override fun seekTo(positionMs: Long) {
            seekCalls += positionMs
            this.positionMs = positionMs
        }

        override fun registerCallback(onChanged: () -> Unit, onDestroyed: () -> Unit) = Unit
        override fun unregisterCallback() = Unit
    }

    private class StaticBackend(
        private val handle: MediaControllerHandle
    ) : MediaSessionBackend {
        override fun startObserving(onSessionsChanged: (List<MediaControllerHandle>) -> Unit): Boolean = true
        override fun stopObserving() = Unit
        override fun getActiveSessions(): List<MediaControllerHandle> = listOf(handle)
        override fun resolveAppLabel(packageName: String): String = packageName
    }

    private class NoopWaker : MediaWaker {
        override suspend fun warmInBackground(packageName: String): Boolean = true
        override suspend fun wakeAndPlay(packageName: String): Boolean = true
    }

    @Test
    fun `interpolatedPositionMs advances by playbackSpeed when playing and clamps to duration`() {
        val snapshot = MediaPlaybackSnapshot(
            hasActiveSession = true,
            isPlaying = true,
            positionMs = 30_000L,
            durationMs = 60_000L,
            playbackSpeed = 1.5f,
            lastPositionUpdateElapsedMs = 10_000L
        )

        assertEquals(45_000L, snapshot.interpolatedPositionMs(nowElapsedMs = 20_000L))
        assertEquals(60_000L, snapshot.interpolatedPositionMs(nowElapsedMs = 40_000L))
    }

    @Test
    fun `interpolatedPositionMs stays fixed when paused or missing update timestamp`() {
        val paused = MediaPlaybackSnapshot(
            hasActiveSession = true,
            isPlaying = false,
            positionMs = 42_000L,
            durationMs = 120_000L,
            playbackSpeed = 1f,
            lastPositionUpdateElapsedMs = 10_000L
        )
        assertEquals(42_000L, paused.interpolatedPositionMs(nowElapsedMs = 25_000L))

        val noTimestamp = paused.copy(isPlaying = true, lastPositionUpdateElapsedMs = 0L)
        assertEquals(42_000L, noTimestamp.interpolatedPositionMs(nowElapsedMs = 25_000L))
    }

    @Test
    fun `seekBy skips backward and forward 15s and clamps within track bounds`() = runTest {
        var elapsedNow = 5_000L
        val handle = FakeSeekHandle(
            isPlaying = true,
            positionMs = 20_000L,
            durationMs = 50_000L,
            playbackSpeed = 1f,
            lastUpdateElapsedMs = 5_000L
        )
        val controller = MediaSessionController(
            backend = StaticBackend(handle),
            mediaBackgroundWaker = NoopWaker(),
            scope = this,
            clockMs = { elapsedNow },
            elapsedRealtimeMs = { elapsedNow }
        )
        controller.start()

        controller.seekBy(-15_000L)
        assertEquals(5_000L, handle.seekCalls.last())
        assertEquals(5_000L, controller.mediaFlow.value.positionMs)

        controller.seekBy(-15_000L)
        assertEquals(0L, handle.seekCalls.last())

        handle.positionMs = 40_000L
        handle.lastUpdateElapsedMs = 5_000L
        controller.refreshActiveSession()
        controller.seekBy(15_000L)
        assertEquals(50_000L, handle.seekCalls.last())
    }
}
