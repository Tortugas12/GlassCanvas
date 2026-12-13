package com.glasscanvas.app.data.telemetry

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.os.IBinder
import android.os.SystemClock
import android.view.KeyEvent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

interface MediaWaker {
    suspend fun warmInBackground(packageName: String): Boolean
    suspend fun wakeAndPlay(packageName: String): Boolean
}

class MediaBackgroundWaker(context: Context) : MediaWaker {
    private val appContext = context.applicationContext
    private val mutex = Mutex()

    /**
     * Warms a media app purely in the background so it publishes its MediaSession.
     * NEVER launches a foreground Activity and NEVER dispatches Play.
     */
    override suspend fun warmInBackground(packageName: String): Boolean {
        if (packageName.isBlank()) return false
        return mutex.withLock {
            if (warmViaMediaBrowser(packageName, sendPlay = false)) {
                return@withLock true
            }
            bindSessionService(packageName, keepAliveMs = WARM_KEEP_ALIVE_MS)
        }
    }

    /**
     * Cold-starts / wakes a pinned background media app and dispatches Play.
     * Stage 1: MediaBrowser connect -> MediaController.transportControls.play()
     * Stage 2: MediaSessionService / MediaSession2Service bind
     * Stage 3: Targeted ACTION_MEDIA_BUTTON (KEYCODE_MEDIA_PLAY) broadcast
     */
    override suspend fun wakeAndPlay(packageName: String): Boolean {
        if (packageName.isBlank()) return false
        return mutex.withLock {
            if (warmViaMediaBrowser(packageName, sendPlay = true)) {
                return@withLock true
            }
            val bound = bindSessionService(packageName, keepAliveMs = PLAY_BIND_SETTLE_MS)
            val broadcasted = sendTargetedMediaPlayBroadcast(packageName)
            bound || broadcasted
        }
    }

    private suspend fun warmViaMediaBrowser(packageName: String, sendPlay: Boolean): Boolean {
        val serviceComponent = findServiceComponent(packageName, ACTION_MEDIA_BROWSER_SERVICE)
            ?: return false

        val connectedSignal = CompletableDeferred<Boolean>()
        var browser: MediaBrowser? = null

        return try {
            withContext(Dispatchers.Main) {
                val callback = object : MediaBrowser.ConnectionCallback() {
                    override fun onConnected() {
                        if (!connectedSignal.isCompleted) {
                            connectedSignal.complete(true)
                        }
                    }

                    override fun onConnectionFailed() {
                        if (!connectedSignal.isCompleted) {
                            connectedSignal.complete(false)
                        }
                    }

                    override fun onConnectionSuspended() {
                        if (!connectedSignal.isCompleted) {
                            connectedSignal.complete(false)
                        }
                    }
                }
                browser = MediaBrowser(appContext, serviceComponent, callback, null).also {
                    it.connect()
                }
            }

            val connected = withTimeoutOrNull(CONNECT_TIMEOUT_MS) { connectedSignal.await() } == true
            if (!connected) {
                false
            } else {
                if (sendPlay) {
                    val token = withContext(Dispatchers.Main) {
                        runCatching { browser?.sessionToken }.getOrNull()
                    }
                    if (token != null) {
                        runCatching {
                            MediaController(appContext, token).transportControls.play()
                        }
                        delay(PLAY_SETTLE_MS)
                        true
                    } else {
                        false
                    }
                } else {
                    delay(WARM_KEEP_ALIVE_MS)
                    true
                }
            }
        } catch (_: Throwable) {
            false
        } finally {
            val activeBrowser = browser
            if (activeBrowser != null) {
                withContext(Dispatchers.Main) {
                    runCatching { activeBrowser.disconnect() }
                }
            }
        }
    }

    private suspend fun bindSessionService(packageName: String, keepAliveMs: Long): Boolean {
        val component = findServiceComponent(packageName, ACTION_MEDIA3_SESSION_SERVICE)
            ?: findServiceComponent(packageName, ACTION_MEDIA_SESSION2_SERVICE)
            ?: return false

        val intent = Intent().setComponent(component)
        val connectedSignal = CompletableDeferred<Boolean>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                if (!connectedSignal.isCompleted) connectedSignal.complete(true)
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                if (!connectedSignal.isCompleted) connectedSignal.complete(false)
            }

            override fun onBindingDied(name: ComponentName?) {
                if (!connectedSignal.isCompleted) connectedSignal.complete(false)
            }

            override fun onNullBinding(name: ComponentName?) {
                if (!connectedSignal.isCompleted) connectedSignal.complete(false)
            }
        }

        val bound = runCatching {
            appContext.bindService(intent, connection, Context.BIND_AUTO_CREATE)
        }.getOrDefault(false)

        if (!bound) return false

        return try {
            withTimeoutOrNull(CONNECT_TIMEOUT_MS) { connectedSignal.await() }
            delay(keepAliveMs)
            true
        } finally {
            runCatching { appContext.unbindService(connection) }
        }
    }

    private fun sendTargetedMediaPlayBroadcast(packageName: String): Boolean {
        val pm = appContext.packageManager
        val queryIntent = Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(packageName)
        val receivers = runCatching {
            pm.queryBroadcastReceivers(queryIntent, PackageManager.ResolveInfoFlags.of(0L))
        }.getOrDefault(emptyList())

        if (receivers.isEmpty()) return false

        val eventTime = SystemClock.uptimeMillis()
        var sentAny = false
        for (resolveInfo in receivers) {
            val activityInfo = resolveInfo.activityInfo ?: continue
            val component = ComponentName(activityInfo.packageName, activityInfo.name)
            val downEvent = KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY, 0)
            val upEvent = KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY, 0)
            val downOk = runCatching {
                appContext.sendBroadcast(
                    Intent(Intent.ACTION_MEDIA_BUTTON)
                        .setComponent(component)
                        .putExtra(Intent.EXTRA_KEY_EVENT, downEvent)
                )
                true
            }.getOrDefault(false)
            val upOk = runCatching {
                appContext.sendBroadcast(
                    Intent(Intent.ACTION_MEDIA_BUTTON)
                        .setComponent(component)
                        .putExtra(Intent.EXTRA_KEY_EVENT, upEvent)
                )
                true
            }.getOrDefault(false)
            if (downOk || upOk) sentAny = true
        }
        return sentAny
    }

    private fun findServiceComponent(packageName: String, action: String): ComponentName? {
        val pm = appContext.packageManager
        val intent = Intent(action).setPackage(packageName)
        val matches = runCatching {
            pm.queryIntentServices(intent, PackageManager.ResolveInfoFlags.of(0L))
        }.getOrDefault(emptyList())
        val serviceInfo = matches.firstOrNull()?.serviceInfo ?: return null
        return ComponentName(serviceInfo.packageName, serviceInfo.name)
    }

    companion object {
        const val ACTION_MEDIA_BROWSER_SERVICE = "android.media.browse.MediaBrowserService"
        const val ACTION_MEDIA3_SESSION_SERVICE = "androidx.media3.session.MediaSessionService"
        const val ACTION_MEDIA_SESSION2_SERVICE = "android.media.MediaSession2Service"
        const val CONNECT_TIMEOUT_MS = 2_000L
        const val WARM_KEEP_ALIVE_MS = 2_500L
        const val PLAY_BIND_SETTLE_MS = 800L
        const val PLAY_SETTLE_MS = 600L
    }
}
