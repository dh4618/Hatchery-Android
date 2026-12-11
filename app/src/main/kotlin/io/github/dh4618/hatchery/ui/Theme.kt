package io.github.dh4618.hatchery.ui

import androidx.compose.runtime.staticCompositionLocalOf
import io.github.dh4618.hatchery.R
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

// Two themes, Light and Dark: one app in two lights rather than four looks. They share the
// accent — the app's rose, brightened for the dark — the goal colours' order and serif
// headings, so switching between them, by hand or with the time of day, keeps everything where
// it was. The iOS app's palettes exactly. A palette is nine colours and five goal colours;
// everything else on screen is derived from those.

enum class ThemeId(val raw: String, val nameKey: String) {
    LIGHT("light", "theme.light"),
    DARK("dark", "theme.dark");

    val palette: Palette
        get() = when (this) {
            // Swiss's white and greys, with the rose.
            LIGHT -> Palette(
                bg = 0xFFFFFF, surface = 0xF4F2F3, ink = 0x1F1B24, muted = 0x5E5862, line = 0xE6E1E4,
                accent = 0xA9536A, onAccent = 0xFFFFFF, danger = 0xC2413B,
                // Pine, foam, rose, iris, gold; then cornflower, leaf and clay.
                goals = listOf(0x286983, 0x56949F, 0xD7827E, 0x907AA9, 0xEA9D34, 0x4C72B0, 0x5E8D4F, 0x8C6A4F),
            )
            // Dracula's greys, with the same rose brightened to read on them.
            DARK -> Palette(
                bg = 0x282A36, surface = 0x343746, ink = 0xF8F8F2, muted = 0xA9AECB, line = 0x44475A,
                accent = 0xEC8FA8, onAccent = 0x282A36, danger = 0xFF6E6E,
                // Cyan, green, orange, purple, yellow; then blue, sage and tan.
                goals = listOf(0x8BE9FD, 0x50FA7B, 0xFFB86C, 0xBD93F9, 0xF1FA8C, 0x7AA2F7, 0xA6D189, 0xD9B48F), isDark = true,
            )
        }

    /** The room's plain wall and floor: one neutral room, by day for Light and by night for
     *  Dark (art/room/room_tile_light.png, room_tile_dark.png in the iOS repository). */
    val roomTile: String
        get() = when (this) {
            LIGHT -> "room_tile_light"
            DARK -> "room_tile_dark"
        }

    companion object {
        val fallback = LIGHT

        /** A saved theme, including one from before there were only two: Dracula was the dark
         *  one; Rosé Pine Dawn, Wa-iro and Swiss were all light. */
        fun of(raw: String?): ThemeId? {
            if (raw.isNullOrEmpty()) return null
            return entries.firstOrNull { it.raw == raw } ?: if (raw == "dracula") DARK else LIGHT
        }

        /** With the time of day: light from 7:00 until 19:00 by the phone's clock, dark otherwise. */
        const val LIGHT_FROM = 7
        const val DARK_FROM = 19
        fun forHour(hour: Int): ThemeId = if (hour in LIGHT_FROM until DARK_FROM) LIGHT else DARK
    }
}

fun hexColor(hex: Int, alpha: Float = 1f): Color =
    Color(red = (hex shr 16 and 0xFF) / 255f, green = (hex shr 8 and 0xFF) / 255f, blue = (hex and 0xFF) / 255f, alpha = alpha)

/** One theme's colours, as hex so the pixel art can be tinted with them exactly. */
data class Palette(
    val bg: Int,
    val surface: Int,
    val ink: Int,
    val muted: Int,
    val line: Int,
    val accent: Int,
    val onAccent: Int,
    val danger: Int,
    val goals: List<Int>,
    val isDark: Boolean = false,
    /** Headings in a serif. Both themes keep it on. */
    val serifDisplay: Boolean = true,
) {
    val bgColor get() = hexColor(bg)
    val surfaceColor get() = hexColor(surface)
    val inkColor get() = hexColor(ink)
    val mutedColor get() = hexColor(muted)
    val lineColor get() = hexColor(line)
    val accentColor get() = hexColor(accent)
    val onAccentColor get() = hexColor(onAccent)
    val dangerColor get() = hexColor(danger)

    // Tints rather than palette entries, so a theme never states them.
    val accentSoft get() = hexColor(accent, 0.12f)
    val mutedSoft get() = hexColor(muted, 0.12f)
    val scrim get() = hexColor(bg, 0.78f)

    /** A goal's colour by its slot; null — a task with no goal — is muted. */
    fun goal(slot: Int?): Color = if (slot != null && slot in goals.indices) hexColor(goals[slot]) else mutedColor

    // ---- type ----

    /** Headings: the date, titles, the wordmark. */
    fun display(size: Int, weight: FontWeight? = null): TextStyle = TextStyle(
        fontFamily = if (serifDisplay) FontFamily.Serif else FontFamily.SansSerif,
        fontWeight = weight ?: if (serifDisplay) FontWeight.SemiBold else FontWeight.Bold,
        fontSize = size.sp,
        letterSpacing = displayTracking,
        color = inkColor,
    )

    /** Counts and times, so digits don't jitter as they change. */
    fun mono(size: Int, weight: FontWeight = FontWeight.Medium): TextStyle =
        TextStyle(fontFamily = FontFamily.Monospace, fontWeight = weight, fontSize = size.sp, color = inkColor)

    fun ui(size: Int, weight: FontWeight = FontWeight.Normal): TextStyle =
        TextStyle(fontWeight = weight, fontSize = size.sp, color = inkColor)

    /** The game's own type — stars, the quest, rewards, prices, pet names: the parts made of
     *  pixels, and nothing read all day. Pixelify Sans is bundled (res/font) and is
     *  Latin-only, so Chinese falls through to the system face glyph by glyph. The same in
     *  every theme, with no ligatures: its "fi" would read as "A". */
    fun pixel(size: Int, weight: FontWeight = FontWeight.Normal): TextStyle =
        TextStyle(fontFamily = PixelFace, fontWeight = weight, fontSize = size.sp, fontFeatureSettings = "tnum, liga 0", color = inkColor)

    /** Tracking for headings: a grotesque is set tight. */
    val displayTracking: TextUnit get() = if (serifDisplay) 0.em else (-0.02).em
}

/** Pixelify Sans, one variable font file, named at each weight the app uses. */
private val PixelFace = FontFamily(
    listOf(400, 500, 600, 700).map { w ->
        Font(R.font.pixelify_sans, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    },
)

val LocalPalette = staticCompositionLocalOf { ThemeId.fallback.palette }
