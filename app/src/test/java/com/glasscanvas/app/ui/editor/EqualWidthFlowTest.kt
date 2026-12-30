package com.glasscanvas.app.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Test

class EqualWidthFlowTest {

    @Test
    fun `items share one line while the widest fits`() {
        assertEquals(4, columnsThatFit(itemCount = 4, widestItem = 70, gap = 6, availableWidth = 300))
        assertEquals(3, columnsThatFit(itemCount = 3, widestItem = 96, gap = 6, availableWidth = 300))
    }

    @Test
    fun `four items wrap two by two instead of three and one`() {
        assertEquals(2, columnsThatFit(itemCount = 4, widestItem = 90, gap = 6, availableWidth = 300))
    }

    @Test
    fun `there is always at least one column`() {
        assertEquals(1, columnsThatFit(itemCount = 3, widestItem = 400, gap = 6, availableWidth = 300))
        assertEquals(1, columnsThatFit(itemCount = 0, widestItem = 0, gap = 6, availableWidth = 300))
    }
}
