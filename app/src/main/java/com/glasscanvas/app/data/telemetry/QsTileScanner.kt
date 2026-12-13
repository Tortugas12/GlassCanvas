package com.glasscanvas.app.data.telemetry

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable

data class InstalledQsTileEntry(
    val componentName: String,
    val packageName: String,
    val label: String
)

class QsTileScanner(context: Context) {
    private val appContext = context.applicationContext

    fun listInstalledQsTiles(): List<InstalledQsTileEntry> {
        val pm = appContext.packageManager
        val intent = Intent(ACTION_QS_TILE)
        val resolved = runCatching {
            pm.queryIntentServices(intent, PackageManager.ResolveInfoFlags.of(0L))
        }.getOrDefault(emptyList())

        return resolved
            .mapNotNull { info ->
                val serviceInfo = info.serviceInfo ?: return@mapNotNull null
                val pkg = serviceInfo.packageName ?: return@mapNotNull null
                val cls = serviceInfo.name ?: return@mapNotNull null
                val componentName = ComponentName(pkg, cls).flattenToShortString()
                val label = info.loadLabel(pm).toString().trim().takeIf { it.isNotBlank() }
                    ?: runCatching {
                        val appInfo = pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0L))
                        pm.getApplicationLabel(appInfo).toString().trim()
                    }.getOrNull()?.takeIf { it.isNotBlank() }
                    ?: cls.substringAfterLast('.')
                InstalledQsTileEntry(
                    componentName = componentName,
                    packageName = pkg,
                    label = label
                )
            }
            .distinctBy { it.componentName }
            .sortedBy { it.label.lowercase() }
    }

    fun loadTileIcon(componentName: String): Drawable? {
        val pm = appContext.packageManager
        val cn = ComponentName.unflattenFromString(componentName) ?: return null
        return runCatching {
            val serviceInfo = pm.getServiceInfo(cn, PackageManager.ComponentInfoFlags.of(0L))
            serviceInfo.loadIcon(pm)
        }.getOrNull() ?: runCatching {
            pm.getApplicationIcon(cn.packageName)
        }.getOrNull()
    }

    companion object {
        const val ACTION_QS_TILE = "android.service.quicksettings.action.QS_TILE"
    }
}
