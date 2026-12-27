package io.github.dh4618.hatchery.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import io.github.dh4618.hatchery.core.Sprites

// The small pieces every screen is built from, styled after the iOS app's.

/** "TIMED", "REPEATED": small capitals over a group. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, size: Int = 11, color: Color? = null) {
    val p = LocalPalette.current
    // "From earlier" is in the accent; everything else in the muted colour.
    Text(text.uppercase(), modifier, style = p.ui(size, FontWeight.SemiBold).copy(color = color ?: p.mutedColor, letterSpacing = 0.1.em), maxLines = 1)
}

/** The label over a field in a form. */
@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Text(text.uppercase(), modifier.fillMaxWidth(), style = p.ui(12, FontWeight.SemiBold).copy(color = p.mutedColor, letterSpacing = 0.05.em))
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Text(text, modifier.fillMaxWidth(), style = p.ui(12).copy(color = p.mutedColor))
}

/** Something with nothing in it yet. */
@Composable
fun EmptyNote(text: String, modifier: Modifier = Modifier, padding: Dp = 10.dp) {
    val p = LocalPalette.current
    Text(
        text, modifier.fillMaxWidth().padding(vertical = padding),
        style = p.ui(13).copy(color = p.mutedColor, textAlign = TextAlign.Center),
    )
}

@Composable
fun TimeBadge(time: String) {
    val p = LocalPalette.current
    Text(
        time,
        Modifier.background(p.mutedSoft, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
        style = p.mono(11).copy(color = p.mutedColor),
    )
}

/** A price: the small drawn star and a number. */
@Composable
fun StarPrice(amount: Int, color: Color, tint: Int? = null) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        PixelImage(Sprites.starSmall, 14.dp, tint = tint)
        // A price is the game's: in the pixel face.
        Text("$amount", style = p.pixel(14, FontWeight.SemiBold).copy(color = color))
    }
}

/** Two or more choices side by side, one of them on. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selection: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(12.dp)
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(shape).border(1.dp, p.lineColor, shape)) {
        options.forEachIndexed { i, (value, label) ->
            val on = value == selection
            Box(
                Modifier.weight(1f)
                    .background(if (on) p.accentColor else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(value) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = p.ui(13, FontWeight.Medium).copy(color = if (on) p.surfaceColor else p.inkColor), maxLines = 1)
            }
            if (i < options.size - 1) Box(Modifier.width(1.dp).fillMaxHeight().background(p.lineColor))
        }
    }
}

/** The quiet bordered button: "Every day", "Add goal", "Open". */
@Composable
fun QuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    accentText: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val p = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shape = RoundedCornerShape(8.dp)
    val color = if (danger) p.dangerColor else if (accentText) p.accentColor else p.mutedColor
    Row(
        modifier
            .alpha(if (enabled) 1f else 0.6f)
            .clip(shape)
            .background(p.bgColor)
            .border(1.dp, if (pressed) p.mutedColor else p.lineColor, shape)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
        Text(text, style = p.ui(12, FontWeight.Medium).copy(color = color), maxLines = 1)
    }
}

/** Filled in the accent: Save, Buy, Feed. */
@Composable
fun FilledButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val p = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Row(
        modifier
            .alpha(if (enabled) (if (pressed) 0.85f else 1f) else 0.4f)
            .clip(RoundedCornerShape(8.dp))
            .background(p.accentColor)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** The words on a filled button, in its colour; `pixel` for a game button such as Feed. */
@Composable
fun FilledText(text: String, size: Int = 13, pixel: Boolean = false) {
    val p = LocalPalette.current
    val style = if (pixel) p.pixel(size, FontWeight.SemiBold) else p.ui(size, FontWeight.SemiBold)
    Text(text, style = style.copy(color = p.onAccentColor), maxLines = 1)
}

@Composable
fun FilledButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, size: Int = 13) =
    FilledButton(onClick, modifier, enabled) { FilledText(text, size) }

/** A pill: a goal filter, a goal choice in the form. */
@Composable
fun Pill(on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.(Color) -> Unit) {
    val p = LocalPalette.current
    Row(
        modifier
            .clip(CircleShape)
            .background(if (on) p.inkColor else p.surfaceColor)
            .border(1.dp, if (on) p.inkColor else p.lineColor, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content(if (on) p.bgColor else p.inkColor)
    }
}

/** A plain icon button in the muted colour. */
@Composable
fun IconAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    danger: Boolean = false,
    tint: Color? = null,
) {
    val p = LocalPalette.current
    Box(
        modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint ?: if (danger) p.dangerColor else p.mutedColor, modifier = Modifier.size(size))
    }
}

/** A card: the surface colour, a hairline round it. */
fun Modifier.card(palette: Palette, radius: Dp = 12.dp, padding: Dp = 14.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return this.clip(shape).background(palette.surfaceColor).border(1.dp, palette.lineColor, shape).padding(padding)
}

/** The game's cards — the collection, the Feeding card, the album, store rows, the quest —
 *  framed like a sprite: a 2dp line on each side and none at the corners, so each corner is a
 *  missing pixel, the outline every pet is drawn with. Drawn just outside the card, as the web
 *  draws it, so nothing inside moves when a card is chosen and its frame turns the accent
 *  colour. Square, unlike `card`, which task lists and settings keep. */
fun Modifier.pixelCard(
    palette: Palette, on: Boolean = false, padding: Dp = 0.dp,
    frame: Color = if (on) palette.accentColor else palette.lineColor,
): Modifier {
    return this.padding(2.dp)
        .drawBehind {
            val w = 2.dp.toPx()
            drawRect(frame, Offset(0f, -w), Size(size.width, w))
            drawRect(frame, Offset(0f, size.height), Size(size.width, w))
            drawRect(frame, Offset(-w, 0f), Size(w, size.height))
            drawRect(frame, Offset(size.width, 0f), Size(w, size.height))
        }
        .background(palette.surfaceColor)
        .padding(padding)
}

/** A hairline under a row. */
fun Modifier.hairline(palette: Palette): Modifier = this.drawBehind {
    val h = 1.dp.toPx()
    drawRect(palette.lineColor, topLeft = Offset(0f, size.height - h), size = androidx.compose.ui.geometry.Size(size.width, h))
}
