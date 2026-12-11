package com.glasscanvas.app.engine

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.annotation.RequiresApi

object BalLaunchHelper {

    fun buildPendingIntentBalBundle(): Bundle? {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA -> buildApi36Bundle()
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> buildApi34Bundle()
            else -> null
        }
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun buildApi36Bundle(): Bundle = ActivityOptions.makeBasic()
        .setPendingIntentBackgroundActivityStartMode(
            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE
        )
        .toBundle()

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    @Suppress("DEPRECATION")
    private fun buildApi34Bundle(): Bundle = ActivityOptions.makeBasic()
        .setPendingIntentBackgroundActivityStartMode(
            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
        )
        .toBundle()

    fun sendPendingIntent(pendingIntent: PendingIntent): Boolean = runCatching {
        val options = buildPendingIntentBalBundle()
        if (options != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            pendingIntent.send(options)
        } else {
            pendingIntent.send()
        }
        true
    }.getOrDefault(false)

    fun startActivitySafely(context: Context, intent: Intent): Boolean = runCatching {
        val launchIntent = Intent(intent).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val options = buildPendingIntentBalBundle()
        if (options != null) {
            context.startActivity(launchIntent, options)
        } else {
            context.startActivity(launchIntent)
        }
        true
    }.getOrDefault(false)
}
