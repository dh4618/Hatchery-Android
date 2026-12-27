package io.github.dh4618.hatchery.ui

import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.dh4618.hatchery.R
import io.github.dh4618.hatchery.core.PixelBox
import io.github.dh4618.hatchery.core.Sprite
import io.github.dh4618.hatchery.core.Sprites
import java.util.IdentityHashMap
import kotlin.math.roundToInt

// Drawing the pixel art: a sprite's frame becomes a bitmap once, and is drawn scaled with no
// smoothing, so the pixels stay square at any size.
//
// A creature's palette is used as drawn: recolouring the art per theme would wreck it, and
// each creature carries its own outline so it reads on every palette. The app's own furniture
// — the star, the +1 — is drawn in "currentColor", which is the tint asked for.

enum class Frame { STILL, ALT, HAPPY }

enum class PixelFit {
    /** Crop to the drawn pixels and fill the size with those: an icon, a shop row. */
    CONTENT,
    /** Keep the whole canvas, so stages sit at their true relative sizes and an egg's wobble
     *  frame is not undone by cropping. */
    CANVAS,
}

fun Sprite.pixels(frame: Frame): List<String> = when (frame) {
    Frame.STILL -> rows
    Frame.ALT -> alt ?: rows
    Frame.HAPPY -> happy ?: rows
}

object PixelCache {
    // By identity: every sprite is one of the core's own, made once.
    private val images = IdentityHashMap<Sprite, HashMap<Pair<Frame, Int>, ImageBitmap>>()

    fun image(sprite: Sprite, frame: Frame, tint: Int): ImageBitmap =
        images.getOrPut(sprite) { HashMap() }.getOrPut(frame to tint) { draw(sprite.pixels(frame), sprite, tint) }

    private fun draw(rows: List<String>, sprite: Sprite, tint: Int): ImageBitmap {
        val colours = sprite.palette.map { hex(it) ?: tint }
        val argb = IntArray(sprite.w * sprite.h)
        rows.forEachIndexed { y, row ->
            if (y >= sprite.h) return@forEachIndexed
            row.forEachIndexed { x, ch ->
                val i = Sprites.ALPHABET.indexOf(ch)
                if (x < sprite.w && ch != '.' && i >= 0 && i < colours.size) argb[y * sprite.w + x] = (0xFF shl 24) or colours[i]
            }
        }
        return Bitmap.createBitmap(argb, sprite.w, sprite.h, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    /** "#RRGGBB"; null for anything else, which takes the tint. */
    private fun hex(paint: String): Int? =
        if (paint.startsWith("#") && paint.length == 7) paint.substring(1).toIntOrNull(16) else null
}

/** A sprite, `size` across its larger side. */
@Composable
fun PixelImage(
    sprite: Sprite,
    size: Dp,
    modifier: Modifier = Modifier,
    fit: PixelFit = PixelFit.CONTENT,
    frame: Frame = Frame.STILL,
    /** What "currentColor" paints in; null means the theme's accent. */
    tint: Int? = null,
    /** Below 1 drains the colour: 0.45 is the store's not-yet-yours egg. */
    saturation: Float = 1f,
) {
    val palette = LocalPalette.current
    val rows = sprite.pixels(frame)
    val box = if (fit == PixelFit.CANVAS) PixelBox(0, 0, sprite.w, sprite.h) else Sprites.contentBox(rows, sprite.w, sprite.h)
    val image = PixelCache.image(sprite, frame, tint ?: palette.accent)
    val scale = size / maxOf(1, maxOf(box.w, box.h))
    val filter = if (saturation < 1f) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(saturation) }) else null
    Canvas(modifier.size(scale * box.w, scale * box.h)) {
        drawImage(
            image,
            srcOffset = IntOffset(box.x, box.y),
            srcSize = IntSize(box.w, box.h),
            dstSize = IntSize(this.size.width.roundToInt(), this.size.height.roundToInt()),
            colorFilter = filter,
            filterQuality = FilterQuality.None,
        )
    }
}

/** A picture of the room's, drawn at a scale without smoothing. */
@Composable
fun ArtImage(name: String, w: Int, h: Int, scale: Dp, modifier: Modifier = Modifier) {
    val image = ImageBitmap.imageResource(art(name))
    Canvas(modifier.size(scale * w, scale * h)) {
        drawImage(image, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.None)
    }
}

/** The egg blind box (art/box/egg_box.png), shut: as big as fits `height` with every pixel of
 *  it the same size. */
@Composable
fun EggBox(height: Dp) = ArtImage("egg_box", 32, 36, wholeScale(height, 36))

/** One frame of a strip of them, side by side in one picture: the zzz's four, square unless
 *  a height says otherwise. */
@Composable
fun ArtFrame(name: String, frameSize: Int, frame: Int, scale: Dp, modifier: Modifier = Modifier, frameHeight: Int = frameSize) {
    val image = ImageBitmap.imageResource(art(name))
    Canvas(modifier.size(scale * frameSize, scale * frameHeight)) {
        drawImage(
            image, srcOffset = IntOffset(frame * frameSize, 0), srcSize = IntSize(frameSize, frameHeight),
            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.None,
        )
    }
}

/** The drawable for an art name the catalogue uses (the list is ArtDrawables.kt, made from the
 *  art itself). A name with no picture shows the plain wall rather than nothing at all. */
@DrawableRes
fun art(name: String): Int = artDrawable(name) ?: R.drawable.room_tile_light

/** How big one pixel of art can be drawn so that `base` of them fit in `box`: a whole number
 *  of the screen's own pixels, at least one, so every art pixel is the same size. */
@Composable
fun wholeScale(box: Dp, base: Int): Dp = with(LocalDensity.current) {
    maxOf(1, (box.toPx() / base).toInt()).toDp()
}
