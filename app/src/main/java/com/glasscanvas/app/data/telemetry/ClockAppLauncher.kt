package com.glasscanvas.app.data.telemetry

import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.widget.Toast
import com.glasscanvas.app.engine.BalLaunchHelper

data class NextAlarmInfo(
    val triggerEpochMs: Long,
    val showIntent: PendingIntent? = null
)

object ClockAppLauncher {

    val KNOWN_CLOCK_PACKAGES = listOf(
        "com.sec.android.app.clockpackage", // Samsung Clock
        "com.google.android.deskclock",     // Google Clock
        "com.android.deskclock",            // AOSP Clock
        "com.oneplus.deskclock",            // OnePlus Clock
        "com.coloros.alarmclock",           // OPPO / ColorOS Clock
        "com.oppo.alarmclock",
        "com.miui.clock",                   // Xiaomi Clock
        "com.asus.deskclock",
        "com.huawei.deskclock"
    )

    fun readNextAlarm(context: Context): NextAlarmInfo? = runCatching {
        val am = context.getSystemService(AlarmManager::class.java) ?: return null
        val info = am.nextAlarmClock ?: return null
        if (info.triggerTime <= 0L) return null
        val showIntent = info.showIntent ?: return null
        if (!isRealClockAlarmCreator(showIntent.creatorPackage, showIntent.isActivity)) return null
        NextAlarmInfo(
            triggerEpochMs = info.triggerTime,
            showIntent = showIntent
        )
    }.getOrNull()

    fun isRealClockAlarmCreator(
        creatorPackage: String?,
        isActivityIntent: Boolean = true
    ): Boolean {
        if (!isActivityIntent) return false
        if (creatorPackage.isNullOrBlank()) return false
        return isAlarmNotificationPackage(creatorPackage)
    }

    fun openClockApp(context: Context): Boolean {
        val showAlarms = Intent(AlarmClock.ACTION_SHOW_ALARMS)
        if (launchExternalIntent(context, showAlarms)) return true

        val nextAlarmShowIntent = readNextAlarm(context)?.showIntent
        if (nextAlarmShowIntent != null && BalLaunchHelper.sendPendingIntent(nextAlarmShowIntent)) {
            return true
        }

        val pm = context.packageManager
        for (pkg in KNOWN_CLOCK_PACKAGES) {
            val launchIntent = runCatching { pm.getLaunchIntentForPackage(pkg) }.getOrNull()
            if (launchIntent != null && launchExternalIntent(context, launchIntent)) {
                return true
            }
        }

        val discoveredClockPkg = runCatching {
            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(launcherIntent, 0)
                .mapNotNull { it.activityInfo?.packageName }
                .firstOrNull { isAlarmNotificationPackage(it) }
        }.getOrNull()
        if (discoveredClockPkg != null) {
            val launchIntent = runCatching { pm.getLaunchIntentForPackage(discoveredClockPkg) }.getOrNull()
            if (launchIntent != null && launchExternalIntent(context, launchIntent)) {
                return true
            }
        }

        Toast.makeText(context.applicationContext, "Clock app unavailable", Toast.LENGTH_SHORT).show()
        return false
    }

    fun openSetAlarm(
        context: Context,
        hour: Int? = null,
        minute: Int? = null,
        message: String? = null,
        skipUi: Boolean = false
    ): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            if (hour != null) putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            if (minute != null) putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            if (!message.isNullOrBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, message)
            putExtra(AlarmClock.EXTRA_SKIP_UI, skipUi && hour != null && minute != null)
        }
        if (launchExternalIntent(context, intent)) return true
        if (skipUi) return false
        return openClockApp(context)
    }

    fun isAlarmNotificationPackage(packageName: String): Boolean {
        if (packageName.isBlank()) return false
        val lower = packageName.lowercase()
        return KNOWN_CLOCK_PACKAGES.any { it.equals(packageName, ignoreCase = true) } ||
            lower.contains("clock") ||
            lower.contains("alarm")
    }

    private fun launchExternalIntent(context: Context, intent: Intent): Boolean = runCatching {
        val launchIntent = Intent(intent).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (context is Activity) {
            context.startActivity(launchIntent)
            true
        } else {
            BalLaunchHelper.startActivitySafely(context, launchIntent)
        }
    }.getOrDefault(false)
}
