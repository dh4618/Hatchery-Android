package io.github.dh4618.hatchery.core

// The glyphs: the star that stands for a completed task, and the "+1" that rides with it.
// Drawn in "currentColor", so each takes the colour of whatever it is drawn in, and small
// enough to write by hand. The creatures are drawn as sheets instead (CreatureArt.kt).

internal object SpriteGlyphs {
    /** The star that stands for a completed task. */
    val star = Sprite(
        w = 9,
        h = 9,
        palette = listOf("currentColor"),
        rows = listOf(
            "....0....",
            "...000...",
            "...000...",
            "000000000",
            ".0000000.",
            "..00000..",
            "..00.00..",
            ".00...00.",
            ".0.....0.",
        )
    )

    /** A pet's rarity, as one to three of these: one for Common, two for Rare, three for
     *  Legendary. A twinkle rather than the star, which already means "a task done". */
    val sparkle = Sprite(
        w = 7,
        h = 7,
        palette = listOf("currentColor"),
        rows = listOf(
            "...0...",
            "...0...",
            "..000..",
            "0000000",
            "..000..",
            "...0...",
            "...0...",
        )
    )

    /** The all-done bonus: a chest, shut until it is collected, then open. One colour, like the
     *  star: a gap for the seam under the lid and a notch for the lock. */
    val chest = Sprite(
        w = 12,
        h = 10,
        palette = listOf("currentColor"),
        rows = listOf(
            "..00000000..",
            ".0000000000.",
            "000000000000",
            "000000000000",
            "............",
            "00000..00000",
            "00000..00000",
            "000000000000",
            "000000000000",
            "000000000000",
        )
    )

    val chestOpen = Sprite(
        w = 12,
        h = 10,
        palette = listOf("currentColor"),
        rows = listOf(
            ".0000000000.",
            "000000000000",
            "............",
            "............",
            "000000000000",
            "0..........0",
            "000000000000",
            "000000000000",
            "000000000000",
            "000000000000",
        )
    )

    /** The same star drawn small, rather than scaled by a fraction. */
    val starSmall = Sprite(
        w = 7,
        h = 7,
        palette = listOf("currentColor"),
        rows = listOf(
            "...0...",
            "..000..",
            "0000000",
            ".00000.",
            "..000..",
            ".00.00.",
            ".0...0.",
        )
    )

    /** "+1", drawn rather than typeset, to ride with a flying star. */
    val plusOne = Sprite(
        w = 7,
        h = 5,
        palette = listOf("currentColor"),
        rows = listOf(
            ".....0.",
            ".0..00.",
            "000..0.",
            ".0...0.",
            "....000",
        )
    )

    /** The pointer over the pet on show, in its room: the accent, with a dark edge so it shows on any wall. */
    val pointer = Sprite(
        w = 9,
        h = 6,
        palette = listOf("#2B1D27", "currentColor"),
        rows = listOf(
            "000000000",
            "011111110",
            ".0111110.",
            "..01110..",
            "...010...",
            "....0....",
        )
    )
}
