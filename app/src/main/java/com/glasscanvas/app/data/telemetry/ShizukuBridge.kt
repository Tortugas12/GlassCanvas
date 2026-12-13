package com.glasscanvas.app.data.telemetry

import android.content.Context
import android.content.pm.PackageManager
import java.util.concurrent.TimeUnit
import rikka.shizuku.Shizuku

enum class ShizukuStatus {
    NOT_INSTALLED,
    NOT_RUNNING,
    PERMISSION_NEEDED,
    READY
}

class ShizukuBridge(context: Context) {
    private val appContext = context.applicationContext

    fun status(): ShizukuStatus {
        val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!binderAlive) {
            return if (isShizukuPackageInstalled()) {
                ShizukuStatus.NOT_RUNNING
            } else {
                ShizukuStatus.NOT_INSTALLED
            }
        }
        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        return if (granted) ShizukuStatus.READY else ShizukuStatus.PERMISSION_NEEDED
    }

    fun requestPermission(requestCode: Int = DEFAULT_REQUEST_CODE): Boolean {
        if (status() != ShizukuStatus.PERMISSION_NEEDED) return false
        return runCatching {
            Shizuku.requestPermission(requestCode)
            true
        }.getOrDefault(false)
    }

    fun runShellCommand(vararg args: String, timeoutMs: Long = DEFAULT_TIMEOUT_MS): Boolean {
        if (args.isEmpty() || status() != ShizukuStatus.READY) return false
        return runCatching {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            ).apply {
                isAccessible = true
            }
            val process = method.invoke(null, args, null, null) as? Process ?: return false
            try {
                val finished = process.waitFor(timeoutMs.coerceAtLeast(250L), TimeUnit.MILLISECONDS)
                if (!finished) {
                    process.destroyForcibly()
                    false
                } else {
                    process.exitValue() == 0
                }
            } finally {
                runCatching { process.inputStream.close() }
                runCatching { process.errorStream.close() }
                runCatching { process.outputStream.close() }
                runCatching { process.destroy() }
            }
        }.getOrDefault(false)
    }

    fun clickQsTile(componentName: String): Boolean {
        if (componentName.isBlank()) return false
        return runShellCommand("cmd", "statusbar", "click-tile", componentName)
    }

    fun setWifiEnabled(enabled: Boolean): Boolean =
        runShellCommand("svc", "wifi", if (enabled) "enable" else "disable")

    fun setBluetoothEnabled(enabled: Boolean): Boolean =
        runShellCommand("svc", "bluetooth", if (enabled) "enable" else "disable")

    fun setPowerSaverEnabled(enabled: Boolean): Boolean =
        runShellCommand("cmd", "power", "set-mode", if (enabled) "1" else "0")

    fun setAutoRotateEnabled(enabled: Boolean): Boolean =
        runShellCommand(
            "settings",
            "put",
            "system",
            "accelerometer_rotation",
            if (enabled) "1" else "0"
        )

    private fun isShizukuPackageInstalled(): Boolean = runCatching {
        appContext.packageManager.getPackageInfo(
            SHIZUKU_MANAGER_PACKAGE,
            PackageManager.PackageInfoFlags.of(0L)
        )
        true
    }.getOrDefault(false)

    companion object {
        const val DEFAULT_REQUEST_CODE = 1001
        private const val DEFAULT_TIMEOUT_MS = 2500L
        const val SHIZUKU_MANAGER_PACKAGE = "moe.shizuku.privileged.api"
    }
}
