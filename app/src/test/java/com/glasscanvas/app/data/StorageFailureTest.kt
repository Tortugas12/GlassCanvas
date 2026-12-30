package com.glasscanvas.app.data

import android.database.SQLException
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageFailureTest {

    @Test
    fun `disk errors become a result and bugs still surface`() = runTest {
        assertNull(storageOrNull<String> { throw IOException("full") })
        assertNull(storageOrNull<String> { throw SQLException() })
        assertFalse(storageWrite { throw IOException("full") })
        assertTrue(storageWrite { })
        val bug = runCatching { storageWrite { error("bug") } }.exceptionOrNull()
        assertTrue(bug is IllegalStateException)
    }

    @Test
    fun `a failing flow resumes when the disk recovers`() = runTest {
        var attempts = 0
        val source = flow {
            attempts++
            if (attempts < 3) throw IOException("full")
            emit("layout")
        }
        assertEquals(listOf("layout"), source.retryOnStorageFailure().toList())
        assertEquals(3, attempts)
        val broken = flow<String> { error("bug") }
        assertTrue(runCatching { broken.retryOnStorageFailure().first() }.isFailure)
    }
}
