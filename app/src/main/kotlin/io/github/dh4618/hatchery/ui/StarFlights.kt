package io.github.dh4618.hatchery.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.dh4618.hatchery.core.Sprites
import io.github.dh4618.hatchery.model.StarFlight
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** Ticking a task earns a star, and the star flies from the checkbox to the counter so you
 *  can see where it went; a bought egg flies the same way from the store to the Pet tab. Nothing about a flight is stored; it is gone when it lands.
 *
 *  Thrown, not dragged: it travels the straight line between the two points in whole hops,
 *  while a rise and fall bends that line into an arc, and it pops on launch and blinks out on
 *  arrival — the iOS app's three motions, on one clock. */
@Composable
fun StarFlightLayer() {
    val model = LocalModel.current
    if (model.flights.isEmpty()) return
    var now by remember { mutableLongStateOf(model.clock()) }
    LaunchedEffect(Unit) {
        while (true) withFrameMillis { now = model.clock() }
    }
    Box(Modifier.fillMaxSize()) {
        for (flight in model.flights.toList()) Star(flight, now - flight.start)
    }
}

@Composable
private fun Star(f: StarFlight, elapsed: Long) {
    val density = LocalDensity.current
    val p = maxOf(0.0, elapsed.toDouble() / StarFlight.DURATION_MS)
    // Travel: stepped over the first 92%, then sitting on the counter.
    val q = min(1.0, p / 0.92)
    val travel = if (p >= 0.92) 1.0 else floor(q * f.steps) / f.steps
    // Arc: sixteen held heights, a parabola peaking at 46%, down again by 92%.
    val k = min(16, (p / 0.0575).toInt())
    val fall = if (k <= 8) 1 - (1 - k / 8.0).pow(2) else 1 - ((k - 8) / 8.0).pow(2)
    val rise = if (k >= 16) 0.0 else fall
    val x = f.from.x + (f.to.x - f.from.x) * travel
    val y = f.from.y + (f.to.y - f.from.y) * travel - f.lift * rise
    val size = if (f.egg) 40.dp else 27.dp
    val half = with(density) { (size / 2).toPx() }
    Box(
        Modifier
            .offset { IntOffset((x - half).roundToInt(), (y - half).roundToInt()) }
            .scale(if (p < 0.10) 0.667f else 1f)
            .alpha(if (p < 0.97) 1f else 0f),
    ) {
        if (f.egg) {
            Box(Modifier.size(size), contentAlignment = Alignment.Center) { EggBox(size) }
        } else {
            PixelImage(Sprites.star, size)
            PixelImage(Sprites.plusOne, 21.dp, Modifier.offset(x = 24.dp, y = (-12).dp))
        }
    }
}
