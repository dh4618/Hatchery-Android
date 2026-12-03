package io.github.dh4618.hatchery.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.dh4618.hatchery.core.Tier
import kotlin.math.roundToInt

// A pet's card dressed for its tier, so a rarer pet looks the part: on the collection card,
// the Feeding card and the hatch card.
//
//   Common     the plain game card, as every other card
//   Rare       a pale blue card with a pixel dot pattern, a blue frame and blue sparkles
//   Legendary  a pale gold card with a diamond pattern, a gold frame and gold sparkles
//
// The iOS app draws the same (Hatchery/Views/Pet/TierCard.swift), with the same colours.

/** The colours of a tier's card, in one theme. */
data class TierLook(val background: Color, val pattern: Color, val frame: Color, val sparkle: Color) {
    companion object {
        /** Null for Common, which keeps the plain card. */
        fun of(tier: Tier, dark: Boolean): TierLook? = when (tier) {
            Tier.COMMON -> null
            Tier.RARE -> if (dark) TierLook(hexColor(0x313A52), hexColor(0x46557A), hexColor(0x8BA3DA), hexColor(0x8BA3DA))
                else TierLook(hexColor(0xEEF1F8), hexColor(0xC9D5EE), hexColor(0x9FB4E0), hexColor(0x9FB4E0))
            Tier.LEGENDARY -> if (dark) TierLook(hexColor(0x3F3A2B), hexColor(0x564C31), hexColor(0xE0B347), hexColor(0xF1C75A))
                else TierLook(hexColor(0xFCF3DE), hexColor(0xF5E2B4), hexColor(0xD9A93B), hexColor(0xE3B23C))
        }

        /** Where the four sparkles sit, as shares of the card: near the corners, clear of the pet. */
        val sparkles = listOf(0.14f to 0.16f, 0.78f to 0.22f, 0.24f to 0.74f, 0.84f to 0.82f)
    }
}

/** `pixelCard`, dressed for a tier: plain for Common, patterned with sparkles for Rare and
 *  Legendary. A chosen card keeps the accent frame, so the one on show is still clear among
 *  the rare ones. */
fun Modifier.tierCard(palette: Palette, tier: Tier?, on: Boolean = false, padding: Dp = 0.dp): Modifier {
    val look = tier?.let { TierLook.of(it, palette.isDark) } ?: return pixelCard(palette, on, padding)
    val frame = if (on) palette.accentColor else look.frame
    return this.padding(2.dp)
        .drawBehind {
            val u = 1.dp.toPx()
            val w = 2 * u
            drawRect(frame, Offset(0f, -w), Size(size.width, w))
            drawRect(frame, Offset(0f, size.height), Size(size.width, w))
            drawRect(frame, Offset(-w, 0f), Size(w, size.height))
            drawRect(frame, Offset(size.width, 0f), Size(w, size.height))
            drawRect(look.background, Offset.Zero, size)
            if (tier == Tier.LEGENDARY) {
                // Diamonds on a 12-point grid, every other row shifted by half.
                var row = 0
                var y = 0f
                while (y <= size.height + 6 * u) {
                    var x = if (row % 2 == 0) 0f else 6 * u
                    while (x <= size.width + 6 * u) {
                        val d = Path().apply {
                            moveTo(x, y - 3 * u); lineTo(x + 3 * u, y); lineTo(x, y + 3 * u); lineTo(x - 3 * u, y); close()
                        }
                        drawPath(d, look.pattern)
                        x += 12 * u
                    }
                    y += 6 * u
                    row++
                }
            } else {
                // Two-point dots on a 10-point grid.
                var y = 4 * u
                while (y <= size.height) {
                    var x = 4 * u
                    while (x <= size.width) {
                        drawRect(look.pattern, Offset(x, y), Size(2 * u, 2 * u))
                        x += 10 * u
                    }
                    y += 10 * u
                }
            }
            // Pixel sparkles: a plus three points thick and nine across.
            for ((sx, sy) in TierLook.sparkles) {
                val cx = (size.width * sx).roundToInt().toFloat()
                val cy = (size.height * sy).roundToInt().toFloat()
                drawRect(look.sparkle, Offset(cx - 4.5f * u, cy - 1.5f * u), Size(9 * u, 3 * u))
                drawRect(look.sparkle, Offset(cx - 1.5f * u, cy - 4.5f * u), Size(3 * u, 9 * u))
            }
        }
        .padding(padding)
}
