package com.glasscanvas.app.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class LockScreenPrivacyTest {

    private fun hidden(locked: Boolean = true, secure: Boolean = true, show: Boolean? = true, private: Boolean? = true) =
        LockScreenPrivacy.shouldHideNotificationText(locked, secure, show, private)

    @Test
    fun `text follows the system setting while securely locked`() {
        assertEquals(false, hidden())
        assertEquals(true, hidden(private = false))
        assertEquals(true, hidden(show = false))
    }

    @Test
    fun `unreadable settings hide the text`() {
        assertEquals(true, hidden(private = null))
        assertEquals(true, hidden(show = null))
    }

    @Test
    fun `text is shown when unlocked or without a secure lock`() {
        assertEquals(false, hidden(locked = false, private = false))
        assertEquals(false, hidden(secure = false, private = false))
    }
}
