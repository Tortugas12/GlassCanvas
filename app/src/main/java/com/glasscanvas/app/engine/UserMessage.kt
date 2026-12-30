package com.glasscanvas.app.engine

import android.app.Activity
import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast

/**
 * Shows a short message, also from the wallpaper. Android drops toasts of apps that may not post
 * notifications unless the app is in the foreground, and a wallpaper never is.
 */
fun showMessage(context: Context, text: String) {
    val appContext = context.applicationContext
    Handler(Looper.getMainLooper()).post {
        val process = RunningAppProcessInfo().also(ActivityManager::getMyMemoryState)
        val isShownByActivity = isToastDropped(process.importance) &&
            BalLaunchHelper.startActivitySafely(appContext, MessageActivity.intent(appContext, text))
        if (!isShownByActivity) Toast.makeText(appContext, text, Toast.LENGTH_LONG).show()
    }
}

internal fun isToastDropped(importance: Int): Boolean =
    importance != RunningAppProcessInfo.IMPORTANCE_FOREGROUND

/** Invisible. Puts the app in the foreground just long enough for Android to accept a toast. */
class MessageActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A recreated activity has already shown its message.
        if (savedInstanceState != null) finish()
    }

    override fun onResume() {
        super.onResume()
        if (isFinishing) return
        intent.getStringExtra(EXTRA_TEXT)?.let {
            Toast.makeText(applicationContext, it, Toast.LENGTH_LONG).show()
        }
        finish()
    }

    companion object {
        private const val EXTRA_TEXT = "text"

        fun intent(context: Context, text: String): Intent =
            Intent(context, MessageActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
                .putExtra(EXTRA_TEXT, text)
    }
}
