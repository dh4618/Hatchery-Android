package io.github.dh4618.hatchery.core

import kotlin.math.roundToInt

// Shadows on the room's floor: a flat pixel oval under each hatched pet and each piece of
// furniture that stands on the floor, so they read as standing in the room rather than pasted
// on it. Three rows, `width - 4`, `width`, `width - 4` base pixels wide, the middle one at the
// thing's feet. A shadow stays on the floor while a pet bobs; under a pet that floats it is
// narrower, fainter and a little lower, so the pet visibly hovers. The iOS app's
// Shadows.swift, rule for rule.

data class FloorShadow(
    /** Its middle row's width, in base pixels. */
    val width: Int,
    /** How far below the feet its middle row is, in base pixels. */
    val drop: Int,
    /** How dark, as a share of the theme's shadow colour. */
    val strength: Double,
) {
    /** Each row's width, top to bottom. */
    val rows: List<Int> get() = listOf(width - 4, width, width - 4)
}

object Shadows {
    /** Narrower than this and the oval loses its shape. */
    const val MIN_WIDTH = 12

    /** Under a pet whose drawn pixels are `contentWidth` wide: most of its width, at its feet.
     *  An egg, in the nest, has none of its own. */
    fun pet(contentWidth: Int, floats: Boolean): FloorShadow =
        if (floats) FloorShadow(maxOf(MIN_WIDTH, (contentWidth * 0.6).roundToInt()), 3, 0.7)
        else FloorShadow(maxOf(MIN_WIDTH, (contentWidth * 0.85).roundToInt()), 0, 1.0)

    /** Under a piece of furniture that stands on the floor: its width less four, its middle row
     *  on the piece's bottom row. Null for what lies flat or is not on the floor: a rug, the
     *  wallpaper. */
    fun item(item: Item): Pair<FloorShadow, Int>? {
        if (item.slot == "carpet" || item.slot == "wallpaper") return null
        val bottom = item.pieces.maxOfOrNull { it.y + it.h } ?: return null
        return FloorShadow(item.width - 4, 0, 1.0) to bottom - 1
    }
}
