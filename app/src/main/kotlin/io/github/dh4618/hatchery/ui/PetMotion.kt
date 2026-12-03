package io.github.dh4618.hatchery.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import io.github.dh4618.hatchery.core.Sprite
import io.github.dh4618.hatchery.core.Seeds
import io.github.dh4618.hatchery.core.Sprites
import kotlinx.coroutines.delay
import kotlin.math.floor
import kotlin.math.min

// A creature, drawn and alive: blinking on its own rhythm, bobbing on the spot, and — when
// you pet it — pleased about it, with a heart. Every timing is the iOS app's, and every one
// comes off the creature's id-derived seed, so a roomful is never in step and nobody changes
// gait between redraws.
//
// Everything is stepped: a sprite that glides between positions would give away that it is a
// drawing laid over a page rather than a thing that lives there.

object PetMotion {
    /** How long petting lasts, in seconds: the happy face, and the hop or the shake. */
    const val PETTED = 1.3

    fun seconds(seed: UInt, index: Int, mod: UInt): Double = (Seeds.at(seed, index) % mod).toDouble() / 10

    /** Where a cycle of `duration`, started `delay` seconds before the clock's zero, is at. */
    fun phase(t: Double, duration: Double, delay: Double): Double {
        val x = (t + delay) % duration
        return (if (x < 0) x + duration else x) / duration
    }

    /** The blink: the second frame, uncovered for a moment every few seconds. */
    fun blinking(seed: UInt, t: Double): Boolean {
        val p = phase(t, 4 + seconds(seed, 6, 41u), seconds(seed, 7, 80u))
        return p >= 0.96 && p < 0.99
    }

    /** The idle bob: up one sprite pixel for a fifth of every 1.6 seconds. */
    fun bob(seed: UInt, t: Double): Int {
        val p = phase(t, 1.6, seconds(seed, 8, 16u))
        return if (p >= 0.55 && p < 0.75) -1 else 0
    }

    /** A pet that floats (Sprites.floating) hovers instead of bobbing: 0, up one, up two, up
     *  one, a step every 0.4 seconds. It is drawn above the floor already, and never hops. */
    fun hover(seed: UInt, t: Double): Int =
        listOf(0, -1, -2, -1)[minOf(3, (phase(t, 1.6, seconds(seed, 8, 16u)) * 4).toInt())]

    /** Two hops over 0.8 seconds, in sprite pixels. */
    fun hop(elapsed: Double): Int {
        val p = elapsed / 0.8
        return if ((p >= 0.15 && p < 0.30) || (p >= 0.45 && p < 0.60)) -2 else 0
    }

    /** An egg has no legs: it shakes, a pixel each way, for 0.6 seconds. */
    fun shake(elapsed: Double): Int {
        val p = elapsed / 0.6
        if (p >= 1) return 0
        val marks = listOf(0.12 to -1, 0.25 to 1, 0.37 to -1, 0.50 to 1, 0.62 to -1, 0.75 to 1, 0.87 to 0)
        var x = 0
        for ((at, value) in marks) if (p >= at) x = value
        return x
    }

    /** Asleep: up one sprite pixel for the second half of every 2.5 seconds — breathing. */
    fun breathe(seed: UInt, t: Double): Int = if (phase(t, 2.5, seconds(seed, 8, 16u)) >= 0.5) -1 else 0

    /** The zzz of a pet asleep (art/effects/zzz.png): four 16x16 frames side by side, half a
     *  second each; its top-left one right of the head's centre and fourteen above the top of
     *  the head, from the same anchor as the heart. Reduced motion holds frame 2. */
    const val ZZZ_FRAME = 16
    const val ZZZ_FRAMES = 4
    const val ZZZ_SECONDS = 0.5
    const val ZZZ_DX = 1
    const val ZZZ_DY = -14
    const val ZZZ_STILL = 2
    fun zzzFrame(t: Double): Int = (t / ZZZ_SECONDS).toInt().mod(ZZZ_FRAMES)

    /** The heart's rise over 1.1 seconds, in sprite pixels, and whether it is still showing. */
    fun heart(elapsed: Double): Pair<Int, Boolean> {
        val p = elapsed / 1.1
        if (p >= 1) return -4 to false
        return -min(4, floor(p / 0.2).toInt()) to true
    }
}

/** Seconds, ticking twenty times a second — or once a minute for someone who asked the phone
 *  for less motion, which is as good as still. */
@Composable
fun rememberClock(): State<Double> {
    val model = LocalModel.current
    val clock = remember { mutableDoubleStateOf(model.clock() / 1000.0) }
    LaunchedEffect(model.reduceMotion) {
        val step = if (model.reduceMotion) 60_000L else 50L
        while (true) {
            clock.doubleValue = model.clock() / 1000.0
            delay(step)
        }
    }
    return clock
}

/** A pet at one moment. `size` is its whole 24-pixel canvas. */
@Composable
fun PetSprite(
    sprite: Sprite, size: Dp, seed: UInt, isEgg: Boolean, now: Double, modifier: Modifier = Modifier,
    pettedAt: Double? = null,
    /** Asleep: its blink frame and nothing else, breathing, with the zzz; never petted. */
    asleep: Boolean = false,
    /** Hovers rather than bobs, and is not hopped when petted. */
    floats: Boolean = false,
) {
    val reduce = LocalModel.current.reduceMotion
    val u = size / sprite.w
    val elapsed = if (asleep) null else pettedAt?.let { now - it }
    val happy = elapsed != null
    val frame = when {
        asleep -> if (sprite.hasAltFrame) Frame.ALT else Frame.STILL
        happy && !isEgg && sprite.happy != null -> Frame.HAPPY
        !happy && !reduce && sprite.hasAltFrame && PetMotion.blinking(seed, now) -> Frame.ALT
        else -> Frame.STILL
    }
    val dx = if (reduce || !happy || !isEgg) 0 else PetMotion.shake(elapsed)
    val dy = when {
        reduce -> 0
        asleep -> PetMotion.breathe(seed, now)
        floats && !isEgg -> PetMotion.hover(seed, now)
        happy -> if (isEgg) 0 else PetMotion.hop(elapsed)
        else -> PetMotion.bob(seed, now)
    }
    val (rise, visible) = if (reduce) 0 to happy else PetMotion.heart(elapsed ?: 0.0)
    val head = Sprites.headAnchor(sprite)
    Box(modifier.size(size, u * sprite.h)) {
        PixelImage(sprite, size, Modifier.offset(u * dx, u * dy), fit = PixelFit.CANVAS, frame = frame)
        // Outside what breathes, so it stays put: one 16x16 frame of the four.
        if (asleep) {
            ArtFrame(
                "zzz", PetMotion.ZZZ_FRAME, if (reduce) PetMotion.ZZZ_STILL else PetMotion.zzzFrame(now), u,
                Modifier.offset(u * (head.x + PetMotion.ZZZ_DX), u * (head.y + PetMotion.ZZZ_DY)),
            )
        }
        // Outside what hops, so it rises straight up rather than hopping along.
        if (happy && visible) ArtImage("heart", 7, 6, u, Modifier.offset(u * (head.x - 3), u * (head.y - 8 + rise)))
    }
}
