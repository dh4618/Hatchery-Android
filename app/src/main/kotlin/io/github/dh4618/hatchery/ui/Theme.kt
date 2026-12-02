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

// The four colour themes, the iOS app's palettes exactly. A palette is nine colours and five
// goal colours; everything else on screen is derived from those, so a theme is one entry here
// and nothing anywhere else.

enum class ThemeId(val raw: String, val nameKey: String) {
    ROSE_PINE_DAWN("rose-pine-dawn", "theme.rosePineDawn"),
    WA_IRO("wa-iro", "theme.waIro"),
    DRACULA("dracula", "theme.dracula"),
    SWISS("swiss", "theme.swiss");

    val palette: Palette
        get() = when (this) {
            ROSE_PINE_DAWN -> Palette(
                bg = 0xFAF4ED, surface = 0xFFFAF3, ink = 0x575279, muted = 0x797593, line = 0xF2E9E1,
                accent = 0xA9536A, onAccent = 0xFFFFFF, danger = 0xB4637A,
                goals = listOf(0x286983, 0x56949F, 0xD7827E, 0x907AA9, 0xEA9D34),
            )
            WA_IRO -> Palette(
                bg = 0xF3EEE1, surface = 0xFBF8F0, ink = 0x2E2930, muted = 0x6E6458, line = 0xE3DBC8,
                accent = 0x5F7034, onAccent = 0xFFFFFF, danger = 0xB7282E,
                goals = listOf(0x2B4B65, 0x6A7B3A, 0xC0702A, 0x884898, 0x9E7A3B),
            )
            DRACULA -> Palette(
                bg = 0x282A36, surface = 0x343746, ink = 0xF8F8F2, muted = 0xA9AECB, line = 0x44475A,
                accent = 0xBD93F9, onAccent = 0x282A36, danger = 0xFF5555,
                goals = listOf(0x8BE9FD, 0x50FA7B, 0xFFB86C, 0xFF79C6, 0xF1FA8C), isDark = true,
            )
            // Black, white and one red. The one theme whose headings are a grotesque rather
            // than a serif, set bold and tight the way the style wants.
            SWISS -> Palette(
                bg = 0xFFFFFF, surface = 0xF2F2F2, ink = 0x111111, muted = 0x5C5C5C, line = 0xE3E3E3,
                accent = 0xE30613, onAccent = 0xFFFFFF, danger = 0xE30613,
                goals = listOf(0x111111, 0x0057B8, 0xE30613, 0x8C8C8C, 0xF2A900), serifDisplay = false,
            )
        }

    /** The room's plain wall has a tile drawn for each theme. */
    val roomTile: String get() = "room_tile_${raw.replace('-', '_')}"

    companion object {
        val fallback = ROSE_PINE_DAWN
        fun of(raw: String?): ThemeId? = entries.firstOrNull { it.raw == raw }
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
    /** Headings in a serif; Swiss turns this off. */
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
     *  every theme. */
    fun pixel(size: Int, weight: FontWeight = FontWeight.Normal): TextStyle =
        TextStyle(fontFamily = PixelFace, fontWeight = weight, fontSize = size.sp, fontFeatureSettings = "tnum", color = inkColor)

    /** Tracking for headings: Swiss is set tight. */
    val displayTracking: TextUnit get() = if (serifDisplay) 0.em else (-0.02).em
}

/** Pixelify Sans, one variable font file, named at each weight the app uses. */
private val PixelFace = FontFamily(
    listOf(400, 500, 600, 700).map { w ->
        Font(R.font.pixelify_sans, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    },
)

val LocalPalette = staticCompositionLocalOf { ThemeId.fallback.palette }
