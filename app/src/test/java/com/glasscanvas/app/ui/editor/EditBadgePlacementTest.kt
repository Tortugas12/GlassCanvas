package com.glasscanvas.app.ui.editor

import com.glasscanvas.app.domain.layout.CanvasRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EditBadgePlacementTest {

    private fun place(vararg cards: CanvasRect) = placeEditBadges(
        cards = cards.toList(),
        badgeSize = 28f,
        inset = 6f,
        canvasWidth = 400f,
        canvasHeight = 800f
    )

    private fun overlaps(a: BadgePosition, b: BadgePosition) =
        kotlin.math.abs(a.x - b.x) < 28f && kotlin.math.abs(a.y - b.y) < 28f

    @Test
    fun `cards apart keep their button in the top right corner`() {
        val badges = place(CanvasRect(0f, 0f, 200f, 100f), CanvasRect(0f, 300f, 200f, 100f))

        assertEquals(listOf(BadgePosition(166f, 6f), BadgePosition(166f, 306f)), badges)
    }

    @Test
    fun `the front card of a stack keeps the corner and the one behind moves aside`() {
        val card = CanvasRect(0f, 0f, 200f, 100f)

        assertEquals(listOf(BadgePosition(132f, 6f), BadgePosition(166f, 6f)), place(card, card))
    }

    @Test
    fun `a tall stack of narrow cards wraps to new lines without overlap`() {
        val badges = place(*Array(9) { CanvasRect(10f, 10f, 80f, 40f) })

        for (i in badges.indices) {
            for (j in 0 until i) assertTrue("$i and $j overlap", !overlaps(badges[i], badges[j]))
        }
    }

    @Test
    fun `buttons stay on screen for cards past the edge or smaller than the button`() {
        val badges = place(CanvasRect(390f, 790f, 200f, 100f), CanvasRect(-50f, -20f, 20f, 20f))

        badges.forEach { badge ->
            assertTrue("$badge", badge.x in 0f..372f && badge.y in 0f..772f)
        }
    }
}
