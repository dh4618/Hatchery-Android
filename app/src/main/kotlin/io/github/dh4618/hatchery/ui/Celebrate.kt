package io.github.dh4618.hatchery.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.dh4618.hatchery.model.AppModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sign
import kotlin.math.sin

// A purchase in the store, celebrated where it happened: the card pulses and its frame lights
// up, pixel sparkles burst from where the price was, "Owned" lands like a stamp, the phone
// gives a tap, and the star counters count down one star at a time. With less motion, it is
// just "Owned". The iOS app does the same (Hatchery/Views/Celebrate.swift).

/** How long a purchase is celebrated, from the moment it was bought. */
const val CELEBRATION_MS = 900L

/** The purchase of `id`, if it has only just happened. */
@Composable
fun justBought(id: String): AppModel.Bought? {
    val model = LocalModel.current
    return model.bought?.takeIf { it.id == id && model.clock() - it.at < CELEBRATION_MS }
}

/** The card's part: 0 at the purchase, 1 when it is over. Drives the pulse and the frame. */
@Composable
fun rememberCelebration(id: String): Float {
    val model = LocalModel.current
    val fresh = justBought(id)
    val t = remember { Animatable(1f) }
    val view = LocalView.current
    LaunchedEffect(fresh?.at) {
        if (fresh == null) return@LaunchedEffect
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        if (model.reduceMotion) return@LaunchedEffect
        t.snapTo(0f)
        t.animateTo(1f, tween(CELEBRATION_MS.toInt(), easing = LinearEasing))
    }
    return t.value
}

/** The card's pulse and lit frame, from `rememberCelebration`. */
fun Modifier.celebrating(t: Float): Modifier = graphicsLayer {
    // Up and back once, in the first third.
    val k = (t * 3).coerceAtMost(1f)
    val s = 1f + 0.035f * sin(PI * k).toFloat()
    scaleX = s
    scaleY = s
}

/** "Owned": a stamp when it has just been bought, a quiet label after. */
@Composable
fun RowScope.OwnedStamp(id: String) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val fresh = justBought(id)
    val stamp = remember { Animatable(1f) }
    val burst = remember { Animatable(1f) }
    LaunchedEffect(fresh?.at) {
        if (fresh == null || model.reduceMotion) return@LaunchedEffect
        stamp.snapTo(0f)
        burst.snapTo(0f)
        launch { stamp.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMediumLow)) }
        burst.animateTo(1f, tween(700, easing = LinearEasing))
    }
    val sparkle = p.accentColor
    Box(
        Modifier.padding(horizontal = 6.dp).drawBehind {
            val b = burst.value
            if (b >= 1f) return@drawBehind
            // Six held steps, like everything else drawn in pixels.
            val step = floor(b * 6) / 6
            val u = 2.dp.toPx()
            val r = 14.dp.toPx() + 22.dp.toPx() * step
            val alpha = 1f - step
            for (i in 0 until 8) {
                val a = 2 * PI * i / 8 + PI / 8
                val cx = size.width / 2 + (cos(a) * r * 1.4).toFloat()
                val cy = size.height / 2 + (sin(a) * r * 0.8).toFloat()
                val big = i % 2 == 0
                val arm = if (big) 2.5f * u else 1.5f * u
                drawRect(sparkle.copy(alpha = alpha), Offset(cx - arm, cy - u / 2), Size(arm * 2, u))
                drawRect(sparkle.copy(alpha = alpha), Offset(cx - u / 2, cy - arm), Size(u, arm * 2))
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        val k = stamp.value
        Text(
            lang.t("game.owned"),
            Modifier.graphicsLayer {
                val s = 1.8f - 0.8f * k
                scaleX = s
                scaleY = s
                alpha = k.coerceIn(0f, 1f)
                rotationZ = -10f * (1f - k)
            },
            style = p.pixel(12, FontWeight.SemiBold).copy(color = if (fresh != null) p.accentColor else p.mutedColor),
        )
    }
}

/** A number of stars that counts to a new value one star at a time, rather than jumping. */
@Composable
fun countedStars(target: Int): Int {
    val model = LocalModel.current
    var shown by remember { mutableIntStateOf(target) }
    LaunchedEffect(target, model.reduceMotion) {
        if (model.reduceMotion) { shown = target; return@LaunchedEffect }
        while (shown != target) {
            delay(COUNT_STEP_MS)
            shown += (target - shown).sign
        }
    }
    return shown
}

private const val COUNT_STEP_MS = 90L

/** Sparkles bursting out again and again around a point (in screen pixels), from just outside
 *  `reach` of it: something just bought, in its place in the room. White-edged, so they show
 *  on any wall or floor. */
@Composable
fun ArrivalSparkles(cx: Int, cy: Int, reach: Int, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val model = LocalModel.current
    val burst = rememberInfiniteTransition(label = "arrival")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "burst")
    val t = if (model.reduceMotion) 0.3f else burst.value
    val colour = p.accentColor
    Box(modifier.offset { androidx.compose.ui.unit.IntOffset(cx, cy) }.drawBehind {
        val step = floor(t * 6) / 6
        val u = 3.dp.toPx()
        val r = reach + 4.dp.toPx() + 16.dp.toPx() * step
        val alpha = 1f - step * 0.7f
        val edge = Color.White.copy(alpha = alpha)
        for (i in 0 until 8) {
            val a = 2 * PI * i / 8 + PI / 8
            val x = (cos(a) * r).toFloat()
            val y = (sin(a) * r * 0.8).toFloat()
            val arm = if (i % 2 == 0) 2.5f * u else 1.5f * u
            val e = 1.dp.toPx()
            drawRect(edge, Offset(x - arm - e, y - u / 2 - e), Size(arm * 2 + 2 * e, u + 2 * e))
            drawRect(edge, Offset(x - u / 2 - e, y - arm - e), Size(u + 2 * e, arm * 2 + 2 * e))
            drawRect(colour.copy(alpha = alpha), Offset(x - arm, y - u / 2), Size(arm * 2, u))
            drawRect(colour.copy(alpha = alpha), Offset(x - u / 2, y - arm), Size(u, arm * 2))
        }
    })
}
