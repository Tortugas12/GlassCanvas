package com.glasscanvas.app.engine

import android.app.ActivityManager.RunningAppProcessInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserMessageTest {
    @Test
    fun `android drops toasts from a wallpaper but not from an open window`() {
        assertFalse(isToastDropped(RunningAppProcessInfo.IMPORTANCE_FOREGROUND))
        assertTrue(isToastDropped(RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE))
        assertTrue(isToastDropped(RunningAppProcessInfo.IMPORTANCE_VISIBLE))
        assertTrue(isToastDropped(RunningAppProcessInfo.IMPORTANCE_PERCEPTIBLE))
    }
}
