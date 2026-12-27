package io.github.dh4618.hatchery.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.github.dh4618.hatchery.core.Achievements
import kotlin.math.ceil
import kotlin.math.roundToInt

/** How long a hint shows, if nothing closes it sooner. */
internal const val HINT_SHOWN_MS = 4000L

/** The greyed-out pet whose hint is showing, if any. */
internal class Peek {
    var unmet by mutableStateOf<Achievements.Unmet?>(null)
    /** The top of what can be seen of the page, in the window. */
    var top by mutableFloatStateOf(0f)
    /** The tap going on was on a greyed-out pet, which has already moved the hint or closed it. */
    var taken = false

    fun tap(next: Achievements.Unmet) {
        unmet = if (unmet == next) null else next
        taken = true
    }
}

/** A tap anywhere closes the hint, and still does whatever else it does. Judged once everything
 *  under the finger has had the tap, so one on another greyed-out pet has moved the hint. */
internal fun Modifier.closesOnTap(peek: Peek): Modifier = pointerInput(peek) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        peek.taken = false
        do { val event = awaitPointerEvent(PointerEventPass.Final) } while (event.changes.any { it.pressed })
        if (!peek.taken) peek.unmet = null
    }
}

/** What it would take to meet a pet, said over its card like a speech bubble: in the Undo bar's
 *  colours, with a sprite's corners, a tail pointing at the card. Lies over the grid, whose
 *  cards are squares, three to a row: `at` is which of them.
 *
 *  Over the middle of the card, kept within the grid's sides; under the card when there is no
 *  space above it. The tail is centred on the edge they share, half behind the bubble, so it
 *  points either way. */
@Composable
internal fun HintBubble(text: String, at: Int, peek: Peek) {
    val p = LocalPalette.current
    val reduce = LocalModel.current.reduceMotion
    var gridTop by remember { mutableFloatStateOf(0f) }
    val alpha = remember(at) { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(at) { alpha.animateTo(1f, tween(150)) }
    // On the bubble and its tail, not on what holds them: that has no height, and text in a layer
    // with none isn't drawn.
    val fade = Modifier.graphicsLayer { this.alpha = alpha.value }
    // A text that wraps takes all the width it may; this one is as wide as its longest line.
    val style = p.ui(14).copy(color = p.bgColor)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val lines = with(density) { measurer.measure(text, style, constraints = Constraints(maxWidth = 206.dp.roundToPx())) }
    val wide = with(density) { ceil((0 until lines.lineCount).maxOf { lines.getLineRight(it) } + 1).toDp() }
    Layout(
        content = {
            Box(
                // Its own tap, so it doesn't reach the card behind.
                fade.pointerInput(peek) { detectTapGestures { peek.unmet = null } }.drawBehind {
                    val u = 2.dp.toPx()
                    drawRect(p.inkColor, Offset(u, 0f), Size(size.width - 2 * u, size.height))
                    drawRect(p.inkColor, Offset(0f, u), Size(size.width, size.height - 2 * u))
                }.padding(horizontal = 12.dp, vertical = 10.dp),
            ) { Text(text, Modifier.width(wide), style = style) }
            Canvas(fade.size(14.dp)) {
                val u = 2.dp.toPx()
                listOf(1, 3, 5, 7, 5, 3, 1).forEachIndexed { row, w ->
                    drawRect(p.inkColor, Offset((size.width - w * u) / 2, row * u), Size(w * u, u))
                }
            }
        },
        // The card itself says it, to TalkBack.
        modifier = Modifier.onGloballyPositioned { gridTop = it.positionInWindow().y }.clearAndSetSemantics { },
    ) { parts, limits ->
        val (bubble, tail) = parts.map { it.measure(Constraints(maxWidth = limits.maxWidth)) }
        layout(limits.maxWidth, 0) {
            val space = 8.dp.toPx()
            val side = (limits.maxWidth - 2 * space) / 3
            val middle = at % 3 * (side + space) + side / 2
            val cardTop = at / 3 * (side + space)
            val above = gridTop + cardTop - space - bubble.height >= peek.top + 4.dp.toPx()
            val edge = if (above) cardTop - space else cardTop + side + space
            val x = (middle - bubble.width / 2f).coerceIn(0f, (limits.maxWidth - bubble.width).coerceAtLeast(0).toFloat())
            bubble.place(x.roundToInt(), (if (above) edge - bubble.height else edge).roundToInt())
            tail.place((middle - tail.width / 2f).roundToInt(), (edge - tail.height / 2f).roundToInt())
        }
    }
}
