package com.glasscanvas.app.ui.editor

import com.glasscanvas.app.domain.layout.CanvasRect

/** Top-left corner of a card's edit button. */
internal data class BadgePosition(val x: Float, val y: Float)

/**
 * Puts each card's edit button in its top right corner. Where cards are stacked, the front card keeps
 * the corner and the buttons of the cards behind it move aside, so that every one can be tapped.
 *
 * @param cards card bounds from back to front.
 */
internal fun placeEditBadges(
    cards: List<CanvasRect>,
    badgeSize: Float,
    inset: Float,
    canvasWidth: Float,
    canvasHeight: Float
): List<BadgePosition> {
    val step = badgeSize + inset
    val maxX = (canvasWidth - badgeSize).coerceAtLeast(0f)
    val maxY = (canvasHeight - badgeSize).coerceAtLeast(0f)
    val taken = mutableListOf<BadgePosition>()

    fun isFree(spot: BadgePosition) = taken.none { other ->
        spot.x < other.x + badgeSize && other.x < spot.x + badgeSize &&
            spot.y < other.y + badgeSize && other.y < spot.y + badgeSize
    }

    fun spots(card: CanvasRect): Sequence<BadgePosition> {
        val minX = card.x.coerceIn(0f, maxX)
        val startX = (card.right - badgeSize - inset).coerceIn(minX, maxX)
        val startY = (card.y + inset).coerceIn(0f, maxY)
        val columns = generateSequence(startX) { it - step }.takeWhile { it >= minX }
        val rows = generateSequence(startY) { it + step }.takeWhile { it <= maxY }
        return rows.flatMap { y -> columns.map { x -> BadgePosition(x, y) } }
    }

    return cards.asReversed().map { card ->
        val spot = spots(card).firstOrNull(::isFree) ?: spots(card).first()
        spot.also { taken += it }
    }.asReversed()
}
