package io.github.dh4618.hatchery.core

// Pixel art as data: a palette plus one string per row, where a character indexes the
// palette and "." is transparent, in frames that all share that one palette.
//
// A creature's frames come in named animations, each drawn as a file of its own in the iOS
// repository's art/creatures — fox/adult/fox_adult_blink.png — that animations.json lists:
//
//   egg       idle     still
//             wobble   nudged a pixel one way, then the other
//   creature  idle     eyes open — where it stands and where the heart goes are measured on this
//             blink    eyes shut
//             pet      ^^ and a blush, for when you pet it
//
// The creatures are drawn there and turned into CreatureArt.kt by its
// scripts/make-sprites.py; the star and the "+1" are small enough to write by hand, in
// SpriteGlyphs.kt.

data class Sprite(
    val w: Int,
    val h: Int,
    /** "#RRGGBB" for creatures. The glyphs use "currentColor": the colour of whatever they are
     *  drawn in, so one star serves every theme. */
    val palette: List<String>,
    /** Each animation's frames, by name; a frame is one string per row. */
    val animations: Map<String, List<List<String>>>,
    /** The column the middle of its head is in, for a lopsided pet (Mocha's handle, say): one
     *  whose head isn't in the middle of what it draws. Null when it is. */
    val headX: Int? = null,
) {
    /** A single drawing: a glyph. */
    constructor(w: Int, h: Int, palette: List<String>, rows: List<String>) : this(w, h, palette, mapOf("idle" to listOf(rows)))

    /** An animation's frames, in order; none for an animation it doesn't have. */
    fun frames(name: String): List<List<String>> = animations[name].orEmpty()

    /** The still drawing: the idle frame. */
    val rows: List<String> get() = animations["idle"]?.firstOrNull().orEmpty()

    /** The frame shown now and then, to look alive: a creature's blink, an egg's wobble. */
    val alt: List<String>? get() = (animations["blink"] ?: animations["wobble"])?.firstOrNull()

    /** The petted face. An egg has none: it is shaken instead. */
    val happy: List<String>? get() = animations["pet"]?.firstOrNull()

    val hasAltFrame: Boolean get() = alt != null
}

data class PixelBox(val x: Int, val y: Int, val w: Int, val h: Int)

data class PixelPoint(val x: Int, val y: Int)

object Sprites {
    /** The characters a row may use, each naming its index in the palette. */
    const val ALPHABET = "0123456789abcdefghijklmnopqrstuvwxyz"

    /** In the order the iOS repository's art/creatures/animations.json lists them, which is
     *  also the album's order: `speciesOrder`, generated from it, archived pets included. */
    val speciesIds: List<String> get() = CreatureArt.speciesOrder

    /** The pets no longer found; one already had stays, drawn as ever. */
    val archived: List<String> get() = CreatureArt.archived

    /** The pets that sleep by day rather than by night (Sleep.kt). */
    val nocturnal: List<String> get() = CreatureArt.nocturnal

    /** The pets that float: they hover in place of the idle bob, and never hop (PetMotion). */
    val floating: List<String> get() = CreatureArt.floating

    /** Each species' tier, as animations.json names it (Rarity.kt). */
    val tiers: Map<String, String> get() = CreatureArt.tiers

    /** Which pets come from a hidden achievement instead of the store's eggs (Achievements.kt). */
    val from: Map<String, String> get() = CreatureArt.from

    /** Every creature at every stage. */
    val creatures: Map<String, Map<Stage, Sprite>> get() = CreatureArt.creatures

    /** The star that stands for a completed task. */
    val star: Sprite get() = SpriteGlyphs.star
    /** The same star drawn small, rather than scaled by a fraction. */
    val starSmall: Sprite get() = SpriteGlyphs.starSmall
    /** The all-done bonus's chest, shut and open. */
    val chest: Sprite get() = SpriteGlyphs.chest
    val chestOpen: Sprite get() = SpriteGlyphs.chestOpen
    /** One sparkle of a pet's rarity badge. */
    val sparkle: Sprite get() = SpriteGlyphs.sparkle
    /** "+1", drawn rather than typeset, to ride with a flying star. */
    val plusOne: Sprite get() = SpriteGlyphs.plusOne
    val pointer: Sprite get() = SpriteGlyphs.pointer

    /** The sprite for a species at a stage. An unknown species gives the mystery egg. */
    fun sprite(species: String?, stage: Stage): Sprite {
        val set = species?.let { creatures[it] } ?: return mysteryEgg
        return set[stage] ?: set[Stage.EGG] ?: mysteryEgg
    }

    /** Shown before an egg is opened, and as the app's face before anything is pinned. The
     *  plainest of the four eggs, so it reads as "unknown". */
    val mysteryEgg: Sprite get() = creatures.getValue("inky").getValue(Stage.EGG)

    /** The drawn pixels of a frame, ignoring any transparent margin. */
    fun contentBox(rows: List<String>, w: Int, h: Int): PixelBox {
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
        rows.forEachIndexed { y, row ->
            row.forEachIndexed { x, ch ->
                if (ch != '.') {
                    x0 = minOf(x0, x); x1 = maxOf(x1, x)
                    y0 = minOf(y0, y); y1 = maxOf(y1, y)
                }
            }
        }
        if (x1 < 0) return PixelBox(0, 0, w, h)
        return PixelBox(x0, y0, x1 - x0 + 1, y1 - y0 + 1)
    }

    /** Where a heart appears when you pet a creature: the middle of the top of what it draws,
     *  in the sprite's own pixels. Measured on the still frame, on whole pixels — a centre
     *  between two pixels is rounded right. A lopsided pet's art says where its head is
     *  (`headX`). */
    fun headAnchor(sprite: Sprite): PixelPoint {
        val box = contentBox(sprite.rows, sprite.w, sprite.h)
        val centre = box.x.toDouble() + (box.w - 1).toDouble() / 2
        return PixelPoint(sprite.headX ?: Math.round(centre).toInt(), box.y)
    }

    /** The middle of its head from the left, not rounded to a pixel: where the pointer over the
     *  pet on show goes. */
    fun headMiddle(sprite: Sprite): Double {
        sprite.headX?.let { return it + 0.5 }
        val box = contentBox(sprite.rows, sprite.w, sprite.h)
        return box.x + box.w / 2.0
    }
}
