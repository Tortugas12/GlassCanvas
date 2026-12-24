package com.glasscanvas.app.engine

import android.app.Activity
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.annotation.RequiresApi
import java.util.concurrent.atomic.AtomicInteger

object BalLaunchHelper {
    private val requestCodeCounter = AtomicInteger(10_000)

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

    fun startActivitySafely(context: Context, intent: Intent): Boolean {
        val launchIntent = Intent(intent).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        if (context !is Activity) {
            val sentViaPendingIntent = runCatching {
                val pi = PendingIntent.getActivity(
                    context,
                    requestCodeCounter.incrementAndGet(),
                    launchIntent,
                    PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
                )
                sendPendingIntent(pi)
            }.getOrDefault(false)
            if (sentViaPendingIntent) return true
        }
        return runCatching {
            val options = buildPendingIntentBalBundle()
            if (options != null) {
                context.startActivity(launchIntent, options)
            } else {
                context.startActivity(launchIntent)
            }
            true
        }.getOrDefault(false)
    }
}

