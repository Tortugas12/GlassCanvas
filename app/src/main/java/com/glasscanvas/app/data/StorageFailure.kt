package com.glasscanvas.app.data

import android.database.SQLException
import android.util.Log
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.retryWhen

private const val TAG = "GlassCanvasStorage"
private const val READ_RETRY_MS = 5_000L

/** True for what a full or failing disk throws, as opposed to a bug. */
fun Throwable.isStorageFailure(): Boolean = this is SQLException || this is IOException

/** Runs [block], or logs and returns `null` when the disk is full or failing. */
suspend fun <T : Any> storageOrNull(block: suspend () -> T?): T? = try {
    block()
} catch (ex: Exception) {
    if (!ex.isStorageFailure()) throw ex
    Log.w(TAG, "Storage failed", ex)
    null
}

/** Runs a write and says whether it worked. */
suspend fun storageWrite(block: suspend () -> Unit): Boolean = storageOrNull {
    block()
    true
} ?: false

/** Collectors keep the last value while the disk is failing, and get new ones once it recovers. */
fun <T> Flow<T>.retryOnStorageFailure(): Flow<T> = retryWhen { cause, _ ->
    cause.isStorageFailure().also { willRetry ->
        if (willRetry) {
            Log.w(TAG, "Storage read failed", cause)
            delay(READ_RETRY_MS)
        }
    }
}
