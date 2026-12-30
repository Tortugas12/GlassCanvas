package com.glasscanvas.app.data.telemetry

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.graphics.scale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val TAG = "MediaSession"

data class MediaPlaybackSnapshot(
    val hasActiveSession: Boolean = false,
    val packageName: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val albumArt: Bitmap? = null,
    val playbackSpeed: Float = 1f,
    val lastPositionUpdateElapsedMs: Long = 0L
) {
    fun interpolatedPositionMs(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Long {
        val base = positionMs.coerceAtLeast(0L)
        val interpolated = if (isPlaying && lastPositionUpdateElapsedMs > 0L) {
            val elapsed = (nowElapsedMs - lastPositionUpdateElapsedMs).coerceAtLeast(0L)
            val speed = if (playbackSpeed.isFinite()) playbackSpeed.coerceAtLeast(0f) else 1f
            base + (elapsed * speed).toLong()
        } else {
            base
        }
        return if (durationMs > 0L) {
            interpolated.coerceIn(0L, durationMs)
        } else {
            interpolated.coerceAtLeast(0L)
        }
    }
}

internal interface MediaControllerHandle {
    val tokenId: Any
    val packageName: String
    val isPlaying: Boolean
    val isBuffering: Boolean
    fun toSnapshot(): MediaPlaybackSnapshot
    fun play()
    fun pause()
    fun skipToPrevious()
    fun skipToNext()
    fun seekTo(positionMs: Long)
    fun registerCallback(onChanged: () -> Unit, onDestroyed: () -> Unit)
    fun unregisterCallback()
}

internal interface MediaSessionBackend {
    fun startObserving(onSessionsChanged: (List<MediaControllerHandle>) -> Unit): Boolean
    fun stopObserving()
    fun getActiveSessions(): List<MediaControllerHandle>
    fun resolveAppLabel(packageName: String): String
}

private class AndroidMediaControllerHandle(
    private val controller: MediaController
) : MediaControllerHandle {
    private var callback: MediaController.Callback? = null

    override val tokenId: Any get() = controller.sessionToken
    override val packageName: String get() = controller.packageName.orEmpty()
    override val isPlaying: Boolean
        get() = controller.playbackState?.state == PlaybackState.STATE_PLAYING
    override val isBuffering: Boolean
        get() = controller.playbackState?.state == PlaybackState.STATE_BUFFERING

    override fun toSnapshot(): MediaPlaybackSnapshot {
        val meta = controller.metadata
        val state = controller.playbackState
        val rawArt = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)

        val rawSpeed = state?.playbackSpeed ?: 1f
        val safeSpeed = if (rawSpeed.isFinite() && rawSpeed > 0f) rawSpeed else 1f
        val lastUpdateElapsedMs = state?.lastPositionUpdateTime?.coerceAtLeast(0L) ?: 0L

        return MediaPlaybackSnapshot(
            hasActiveSession = true,
            packageName = packageName,
            title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(),
            artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
            album = meta?.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty(),
            isPlaying = state?.state == PlaybackState.STATE_PLAYING,
            positionMs = state?.position?.coerceAtLeast(0L) ?: 0L,
            durationMs = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L,
            albumArt = rawArt?.let { MediaSessionController.downscaleBitmap(it, MediaSessionController.MAX_ALBUM_ART_PX) },
            playbackSpeed = safeSpeed,
            lastPositionUpdateElapsedMs = lastUpdateElapsedMs
        )
    }

    override fun play() {
        runCatching { controller.transportControls.play() }
    }

    override fun pause() {
        runCatching { controller.transportControls.pause() }
    }

    override fun skipToPrevious() {
        runCatching { controller.transportControls.skipToPrevious() }
    }

    override fun skipToNext() {
        runCatching { controller.transportControls.skipToNext() }
    }

    override fun seekTo(positionMs: Long) {
        runCatching { controller.transportControls.seekTo(positionMs.coerceAtLeast(0L)) }
    }

    override fun registerCallback(onChanged: () -> Unit, onDestroyed: () -> Unit) {
        unregisterCallback()
        val cb = object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) {
                onChanged()
            }

            override fun onPlaybackStateChanged(state: PlaybackState?) {
                onChanged()
            }

            override fun onSessionDestroyed() {
                onDestroyed()
            }
        }
        callback = cb
        // An explicit handler: callers may be on threads that have no Looper.
        runCatching { controller.registerCallback(cb, Handler(Looper.getMainLooper())) }
            .onFailure { Log.w(TAG, "Could not observe the media controller", it) }
    }

    override fun unregisterCallback() {
        callback?.let { cb ->
            runCatching { controller.unregisterCallback(cb) }
        }
        callback = null
    }
}

private class AndroidMediaSessionBackend(context: Context) : MediaSessionBackend {
    private val appContext = context.applicationContext
    private val listenerComponent = ComponentName(appContext, GlassNotificationListenerService::class.java)
    private val scanner = InstalledMediaAppScanner(appContext)
    private var activeListener: MediaSessionManager.OnActiveSessionsChangedListener? = null

    override fun startObserving(onSessionsChanged: (List<MediaControllerHandle>) -> Unit): Boolean {
        val manager = appContext.getSystemService(MediaSessionManager::class.java) ?: return false
        return runCatching {
            val listener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
                onSessionsChanged(controllers.orEmpty().map(::AndroidMediaControllerHandle))
            }
            manager.addOnActiveSessionsChangedListener(
                listener,
                listenerComponent,
                Handler(Looper.getMainLooper())
            )
            activeListener = listener
            true
        }.onFailure {
            Log.w(TAG, "Could not observe media sessions; notification access may be off", it)
        }.getOrDefault(false)
    }

    override fun stopObserving() {
        val listener = activeListener ?: return
        val manager = appContext.getSystemService(MediaSessionManager::class.java)
        runCatching { manager?.removeOnActiveSessionsChangedListener(listener) }
        activeListener = null
    }

    override fun getActiveSessions(): List<MediaControllerHandle> {
        val manager = appContext.getSystemService(MediaSessionManager::class.java) ?: return emptyList()
        return runCatching {
            manager.getActiveSessions(listenerComponent).map(::AndroidMediaControllerHandle)
        }.getOrDefault(emptyList())
    }

    override fun resolveAppLabel(packageName: String): String = scanner.resolveDisplayName(packageName)
}

class MediaSessionController internal constructor(
    private val backend: MediaSessionBackend,
    private val mediaBackgroundWaker: MediaWaker,
    private val scope: CoroutineScope,
    private val clockMs: () -> Long,
    private val elapsedRealtimeMs: () -> Long = { SystemClock.elapsedRealtime() }
) {
    constructor(
        context: Context,
        scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    ) : this(
        backend = AndroidMediaSessionBackend(context.applicationContext),
        mediaBackgroundWaker = MediaBackgroundWaker(context.applicationContext),
        scope = scope,
        clockMs = { SystemClock.uptimeMillis() }
    )

    private val _mediaFlow = MutableStateFlow(MediaPlaybackSnapshot())
    val mediaFlow: StateFlow<MediaPlaybackSnapshot> = _mediaFlow.asStateFlow()

    private var activeControllers: List<MediaControllerHandle> = emptyList()
    private var activeController: MediaControllerHandle? = null
    private var isStarted = false

    @Volatile
    var pinnedPackage: String? = null
        private set

    @Volatile
    private var lastSwitchEpochMs: Long = 0L

    fun start() {
        if (isStarted) return
        val started = backend.startObserving { controllers ->
            selectBestController(controllers)
        }
        if (started) {
            isStarted = true
            selectBestController(backend.getActiveSessions())
        } else if (pinnedPackage == null) {
            _mediaFlow.value = MediaPlaybackSnapshot()
        }
    }

    fun stop() {
        if (isStarted) {
            backend.stopObserving()
            isStarted = false
        }
        detachController(resetState = false)
        activeControllers = emptyList()
    }

    /** Observing needs notification access, so start over whenever that access (re)connects. */
    fun restart() {
        stop()
        start()
    }

    fun refreshActiveSession() {
        selectBestController(backend.getActiveSessions())
    }

    fun activeSessionPackages(): Set<String> =
        activeControllers.map { it.packageName }.filter { it.isNotBlank() }.toSet()

    fun pauseAllOtherPlayingSources(keepPackage: String) {
        val currentSessions = backend.getActiveSessions()
        val combined = LinkedHashMap<Any, MediaControllerHandle>()
        for (c in activeControllers) combined[c.tokenId] = c
        for (c in currentSessions) combined[c.tokenId] = c
        for (controller in combined.values) {
            if (controller.packageName != keepPackage && (controller.isPlaying || controller.isBuffering)) {
                controller.pause()
            }
        }
    }

    suspend fun switchToPackage(packageName: String) {
        val target = packageName.trim()
        if (target.isBlank()) return

        pauseAllOtherPlayingSources(keepPackage = target)
        pinnedPackage = target
        lastSwitchEpochMs = clockMs()

        val sessions = backend.getActiveSessions()
        if (sessions.isNotEmpty()) {
            activeControllers = sessions
        }

        val matching = activeControllers.firstOrNull { it.packageName == target }
        if (matching != null) {
            attachController(matching)
            publishFromController(matching)
            return
        }

        detachController(resetState = false)
        val label = backend.resolveAppLabel(target).ifBlank { target }
        _mediaFlow.value = MediaPlaybackSnapshot(
            hasActiveSession = false,
            packageName = target,
            title = label,
            artist = "Ready to play",
            isPlaying = false
        )

        mediaBackgroundWaker.warmInBackground(target)
        selectBestController(backend.getActiveSessions())
    }

    fun skipToPrevious() {
        activeController?.skipToPrevious()
    }

    fun playPause() {
        val controller = activeController
        if (controller != null) {
            if (controller.isPlaying) {
                controller.pause()
            } else {
                controller.play()
            }
            return
        }
        val targetPkg = pinnedPackage ?: _mediaFlow.value.packageName.takeIf { it.isNotBlank() }
        if (targetPkg != null) {
            scope.launch {
                mediaBackgroundWaker.wakeAndPlay(targetPkg)
                refreshActiveSession()
            }
        }
    }

    fun skipToNext() {
        activeController?.skipToNext()
    }

    fun seekTo(positionMs: Long) {
        val controller = activeController ?: return
        val current = _mediaFlow.value
        val clamped = if (current.durationMs > 0L) {
            positionMs.coerceIn(0L, current.durationMs)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        controller.seekTo(clamped)
        publishFromController(controller)
    }

    fun seekBy(deltaMs: Long, nowElapsedMs: Long = elapsedRealtimeMs()) {
        val current = _mediaFlow.value
        val maxDuration = current.durationMs.coerceAtLeast(0L)
        val basePos = current.interpolatedPositionMs(nowElapsedMs)
        val target = if (maxDuration > 0L) {
            (basePos + deltaMs).coerceIn(0L, maxDuration)
        } else {
            (basePos + deltaMs).coerceAtLeast(0L)
        }
        seekTo(target)
    }

    internal fun onSessionsChangedForTest(controllers: List<MediaControllerHandle>) {
        selectBestController(controllers)
    }

    private fun isWithinSwitchGracePeriod(nowMs: Long = clockMs()): Boolean {
        val pinned = pinnedPackage ?: return false
        if (pinned.isBlank()) return false
        val elapsed = nowMs - lastSwitchEpochMs
        return elapsed in 0L..SOURCE_SWITCH_GRACE_PERIOD_MS
    }

    private fun selectBestController(controllers: List<MediaControllerHandle>) {
        activeControllers = controllers
        val pinned = pinnedPackage

        if (pinned != null) {
            val pinnedMatch = controllers.firstOrNull { it.packageName == pinned && it.isPlaying }
                ?: controllers.firstOrNull { it.packageName == pinned }

            if (pinnedMatch != null) {
                attachController(pinnedMatch)
                publishFromController(pinnedMatch)
                return
            }

            if (isWithinSwitchGracePeriod()) {
                // Keep the newly pinned source protected against stale outgoing callbacks.
                if (activeController?.packageName != pinned) {
                    detachController(resetState = false)
                }
                return
            }

            // Grace period elapsed: allow a genuinely playing other session to take over.
            val playingOther = controllers.firstOrNull { it.isPlaying }
            if (playingOther != null) {
                pinnedPackage = null
                attachController(playingOther)
                publishFromController(playingOther)
                return
            }

            // No other app is playing: keep the pinned selection ready if still shown.
            if (_mediaFlow.value.packageName == pinned) {
                detachController(resetState = false)
                return
            }
        }

        val chosen = controllers.firstOrNull { it.isPlaying } ?: controllers.firstOrNull()
        if (chosen == null) {
            detachController(resetState = true)
            return
        }
        attachController(chosen)
        publishFromController(chosen)
    }

    private fun attachController(chosen: MediaControllerHandle) {
        if (activeController?.tokenId == chosen.tokenId) return
        detachController(resetState = false)
        activeController = chosen
        chosen.registerCallback(
            onChanged = {
                if (activeController?.tokenId != chosen.tokenId) return@registerCallback
                if (isWithinSwitchGracePeriod() && chosen.packageName != pinnedPackage) return@registerCallback
                publishFromController(chosen)
            },
            onDestroyed = {
                if (activeController?.tokenId != chosen.tokenId) return@registerCallback
                detachController(resetState = !isWithinSwitchGracePeriod())
                refreshActiveSession()
            }
        )
    }

    private fun detachController(resetState: Boolean = true) {
        activeController?.unregisterCallback()
        activeController = null
        if (resetState) {
            _mediaFlow.value = MediaPlaybackSnapshot()
        }
    }

    private fun publishFromController(controller: MediaControllerHandle?) {
        if (controller == null) {
            _mediaFlow.value = MediaPlaybackSnapshot()
            return
        }
        _mediaFlow.value = controller.toSnapshot()
    }

    companion object {
        const val MAX_ALBUM_ART_PX = 256
        const val SOURCE_SWITCH_GRACE_PERIOD_MS = 15_000L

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
