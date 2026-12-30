package com.glasscanvas.app.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class StatsBarFitTest {

    private fun fit(height: Float, rows: Int = 3, footer: Boolean = true) =
        StatsBarFit.of(rows, footer, availableHeight = height, minRowHeight = 20f, footerHeight = 16f)

    @Test
    fun `everything shows when there is room`() {
        assertEquals(StatsBarFit(rows = 3, showFooter = true), fit(76f))
        assertEquals(StatsBarFit(rows = 3, showFooter = false), fit(200f, footer = false))
    }

    @Test
    fun `the footer goes before any stat, then the last stats go`() {
        assertEquals(StatsBarFit(rows = 3, showFooter = false), fit(66f))
        assertEquals(StatsBarFit(rows = 2, showFooter = false), fit(50f))
        assertEquals(StatsBarFit(rows = 1, showFooter = false), fit(5f))
    }
}
