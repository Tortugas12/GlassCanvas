package com.glasscanvas.app.data.telemetry

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import androidx.core.graphics.scale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MediaPlaybackSnapshot(
    val hasActiveSession: Boolean = false,
    val packageName: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val albumArt: Bitmap? = null
)

class MediaSessionController(context: Context) {
    private val appContext = context.applicationContext
    private val listenerComponent = ComponentName(appContext, GlassNotificationListenerService::class.java)
    private val _mediaFlow = MutableStateFlow(MediaPlaybackSnapshot())
    val mediaFlow: StateFlow<MediaPlaybackSnapshot> = _mediaFlow.asStateFlow()

    private var activeController: MediaController? = null
    private var isStarted = false

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            publishFromController(activeController)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            publishFromController(activeController)
        }

        override fun onSessionDestroyed() {
            detachController()
            refreshActiveSession()
        }
    }

    private val sessionsChangedListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        selectBestController(controllers.orEmpty())
    }

    fun start() {
        if (isStarted) return
        val manager = appContext.getSystemService(MediaSessionManager::class.java) ?: return
        runCatching {
            manager.addOnActiveSessionsChangedListener(sessionsChangedListener, listenerComponent)
            isStarted = true
            selectBestController(manager.getActiveSessions(listenerComponent))
        }.onFailure {
            _mediaFlow.value = MediaPlaybackSnapshot()
        }
    }

    fun stop() {
        if (isStarted) {
            val manager = appContext.getSystemService(MediaSessionManager::class.java)
            runCatching { manager?.removeOnActiveSessionsChangedListener(sessionsChangedListener) }
            isStarted = false
        }
        detachController()
    }

    fun refreshActiveSession() {
        val manager = appContext.getSystemService(MediaSessionManager::class.java) ?: return
        runCatching {
            selectBestController(manager.getActiveSessions(listenerComponent))
        }.onFailure {
            detachController()
        }
    }

    fun skipToPrevious() {
        runCatching { activeController?.transportControls?.skipToPrevious() }
    }

    fun playPause() {
        val controller = activeController ?: return
        val playing = controller.playbackState?.state == PlaybackState.STATE_PLAYING
        runCatching {
            if (playing) {
                controller.transportControls.pause()
            } else {
                controller.transportControls.play()
            }
        }
    }

    fun skipToNext() {
        runCatching { activeController?.transportControls?.skipToNext() }
    }

    private fun selectBestController(controllers: List<MediaController>) {
        val chosen = controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.firstOrNull()

        if (chosen == null) {
            detachController()
            return
        }
        if (activeController?.sessionToken != chosen.sessionToken) {
            detachController(resetState = false)
            activeController = chosen
            runCatching { chosen.registerCallback(controllerCallback) }
        }
        publishFromController(chosen)
    }

    private fun detachController(resetState: Boolean = true) {
        activeController?.let { controller ->
            runCatching { controller.unregisterCallback(controllerCallback) }
        }
        activeController = null
        if (resetState) {
            _mediaFlow.value = MediaPlaybackSnapshot()
        }
    }

    private fun publishFromController(controller: MediaController?) {
        if (controller == null) {
            _mediaFlow.value = MediaPlaybackSnapshot()
            return
        }
        val meta = controller.metadata
        val state = controller.playbackState
        val rawArt = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)

        _mediaFlow.value = MediaPlaybackSnapshot(
            hasActiveSession = true,
            packageName = controller.packageName.orEmpty(),
            title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(),
            artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
            album = meta?.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty(),
            isPlaying = state?.state == PlaybackState.STATE_PLAYING,
            positionMs = state?.position?.coerceAtLeast(0L) ?: 0L,
            durationMs = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L,
            albumArt = rawArt?.let { downscaleBitmap(it, MAX_ALBUM_ART_PX) }
        )
    }

    companion object {
        const val MAX_ALBUM_ART_PX = 256

        fun downscaleBitmap(source: Bitmap, maxEdgePx: Int = MAX_ALBUM_ART_PX): Bitmap {
            val w = source.width
            val h = source.height
            val longest = max(w, h)
            if (longest <= maxEdgePx || w <= 0 || h <= 0) return source
            val scale = maxEdgePx.toFloat() / longest.toFloat()
            val targetW = (w * scale).roundToInt().coerceAtLeast(1)
            val targetH = (h * scale).roundToInt().coerceAtLeast(1)
            return source.scale(targetW, targetH)
        }
    }
}
