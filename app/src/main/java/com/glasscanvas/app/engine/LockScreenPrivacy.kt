package com.glasscanvas.app.engine

import android.app.KeyguardManager
import android.content.ContentResolver
import android.provider.Settings

/**
 * Decides whether notification text must be left out of the wallpaper, mirroring the system's own
 * "sensitive notifications on lock screen" setting.
 */
object LockScreenPrivacy {
    // Not part of the public SDK constants, but readable by apps.
    private const val SHOW_NOTIFICATIONS = "lock_screen_show_notifications"
    private const val ALLOW_PRIVATE_NOTIFICATIONS = "lock_screen_allow_private_notifications"

    fun shouldHideNotificationText(keyguard: KeyguardManager?, resolver: ContentResolver): Boolean {
        if (keyguard == null || !keyguard.isKeyguardLocked) return false
        return shouldHideNotificationText(
            isLocked = true,
            isSecure = keyguard.isKeyguardSecure,
            showNotifications = readFlag(resolver, SHOW_NOTIFICATIONS),
            allowPrivate = readFlag(resolver, ALLOW_PRIVATE_NOTIFICATIONS)
        )
    }

    /** Unreadable settings are passed as `null` and count as "hide". */
    internal fun shouldHideNotificationText(
        isLocked: Boolean,
        isSecure: Boolean,
        showNotifications: Boolean?,
        allowPrivate: Boolean?
    ): Boolean = isLocked && isSecure && !(showNotifications == true && allowPrivate == true)

    private fun readFlag(resolver: ContentResolver, name: String): Boolean? =
        runCatching { Settings.Secure.getInt(resolver, name) != 0 }.getOrNull()
}
