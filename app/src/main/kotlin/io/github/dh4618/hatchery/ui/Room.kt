package io.github.dh4618.hatchery.ui

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.Icons
import io.github.dh4618.hatchery.core.Scenes
import io.github.dh4618.hatchery.core.RoomScene
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import io.github.dh4618.hatchery.core.FloorShadow
import io.github.dh4618.hatchery.core.Shadows
import io.github.dh4618.hatchery.core.Catalogue
import io.github.dh4618.hatchery.core.ClutchSpot
import io.github.dh4618.hatchery.core.Item
import io.github.dh4618.hatchery.core.Layer
import io.github.dh4618.hatchery.core.Placement
import io.github.dh4618.hatchery.core.Resident
import io.github.dh4618.hatchery.core.Roaming
import io.github.dh4618.hatchery.core.Room
import io.github.dh4618.hatchery.core.Sprites
import io.github.dh4618.hatchery.core.Sleep
import io.github.dh4618.hatchery.core.Stage
import io.github.dh4618.hatchery.model.LocalWorld
import kotlinx.coroutines.delay
import kotlin.math.ceil
import kotlin.math.roundToInt

// The room: the wallpaper, every piece of furniture at its own depth, and everyone you have
// opened — eggs in the nest, creatures on the floor.
//
// Drawn on the 128×72 base-pixel canvas the art was made on, at a whole number of the
// screen's own pixels per art pixel — about 3dp where the screen is wide enough for the whole
// scene, 2dp below — and as wide as the screen, so the scene spreads rather than sitting in
// an island. Everything placed here comes from the catalogue in the core: a new piece of
// furniture is an entry there and an image in the drawables, not a change to this file.

@Composable
fun RoomView() {
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val target = if (maxWidth >= 384.dp) 3f else 2f
        // One art pixel, in screen pixels: whole, so every pixel of the art is the same size.
        val sPx = maxOf(1, (target * density.density).roundToInt())
        val widthPx = constraints.maxWidth
        val heightPx = Room.BASE_HEIGHT * sPx
        Box(Modifier.fillMaxWidth().height(with(density) { heightPx.toDp() }).clipToBounds()) {
            RoomScene(widthPx, sPx)
            SceneSwitcher(Modifier.align(Alignment.TopCenter).padding(top = 6.dp))
        }
    }
}

private class Spot(val centre: Double, val dx: Int = 0, val top: Int, val depth: Float)

@Composable
private fun RoomScene(widthPx: Int, sPx: Int) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val density = LocalDensity.current
    val now by rememberClock()
    var petted by remember { mutableStateOf<Pair<String, Double>?>(null) }
    LaunchedEffect(petted) {
        val at = petted ?: return@LaunchedEffect
        delay((PetMotion.PETTED * 1000).toLong())
        if (petted == at) petted = null
    }
    val s = with(density) { sPx.toDp() }
    val game = world.game
    // The room on screen. One you no longer have (a sync from a phone that never bought it)
    // falls back to the living room.
    val scene = Scenes.scene(model.viewingScene)?.takeIf { game.ownsScene(it.id) } ?: Scenes.all.first()
    val living = scene.isLivingRoom
    val furnishing = game.furnishing
    // The nest, the carpet and the wallpaper are the living room's; every room has its own
    // decorations.
    val nest = if (living) Catalogue.item(furnishing.slots["nest"]) else null
    val wall = Catalogue.item(furnishing.slots["wallpaper"])
    // Eggs sit in the living room's nest; each room has the pets that live in it, no more than
    // it has space for at a time.
    val onFloor = game.showing(scene.id, model.roomVisit).map { it.id }.toSet()
    val residents = game.residents.filter { if (it.stage == Stage.EGG) living else it.id in onFloor }
    val clutch = residents.filter { it.stage == Stage.EGG }.sortedBy { it.id }
    val spots = Placement.clutchSpots(nest, clutch.size)
    val walkers = residents.filter { it.stage != Stage.EGG }
    // Every hatched pet has the run of the floor, the carpet included: none is tied to a piece
    // of furniture, and choosing one moves nobody. Awake, each walks about it (Roaming, below);
    // one standing still (asleep, or with less motion) stands at a spot that changes with every
    // visit to the tab, as if it moved about while nobody was looking.
    val roomW = widthPx.toDouble() / sPx
    val area = Placement.playArea(nest?.at, nest?.pieces?.firstOrNull()?.w ?: 0, roomW)
    val placed = Placement.scattered(
        walkers.map { it.id }, area, model.roomVisit,
        keep = model.roomKeep,
    )
    // Remembered, so a pet asleep next time stays here.
    model.roomSpots = placed.toMap()
    val lanes = Placement.lanes(placed.map { it.second })
    val floorSpots = placed.indices.associate { i ->
        placed[i].first to (placed[i].second to if (lanes[i] == Placement.Lane.BACK) Room.BACK_LANE else Room.FRONT_LANE)
    }
    val items = ((if (living) Catalogue.slots.mapNotNull { furnishing.slots[it] } else emptyList()) + furnishing.accessories)
        .mapNotNull { Catalogue.item(it) }.filter { it.scene == scene.id }
    val shade = Color.Black.copy(alpha = if (p.isDark) 0.38f else 0.2f)
    val pieces = items.flatMap { item -> item.pieces.map { item to it } }
        .filter { !it.second.overNested || clutch.isNotEmpty() }
        .sortedBy { it.second.layer }

    Box(Modifier.fillMaxSize()) {
        if (living) Wallpaper(if (wall != null && !wall.themed) wall.id.replace('-', '_') else model.theme.roomTile, widthPx, sPx, s)
        else Backdrop(scene, p.isDark, widthPx, sPx, s)
        for ((item, piece) in pieces) {
            val x = ((item.at ?: 0.5) * widthPx - piece.w * sPx / 2.0).roundToInt()
            ArtImage(piece.art, piece.w, piece.h, s, Modifier.zIndex(piece.layer.toFloat()).offset { IntOffset(x, piece.y * sPx) })
        }
        // A decoration just bought sparkles where it stands, once.
        model.arrived?.takeIf { !it.isRoom }?.let { new -> items.firstOrNull { it.id == new.id } }?.let { item ->
            val piece = item.pieces.first()
            ArrivalSparkles(
                ((item.at ?: 0.5) * widthPx).roundToInt(), (piece.y * sPx + piece.h * sPx / 2),
                maxOf(piece.w, piece.h) * sPx / 2, Modifier.zIndex(150f),
            )
        }
        // Shadows on the floor (Shadows in core): under every piece that stands on it, over the
        // rug, under everything else.
        for (item in items) {
            val (shadow, feet) = Shadows.item(item) ?: continue
            FloorOval(((item.at ?: 0.5) * widthPx).roundToInt(), feet * sPx, shadow, sPx, shade)
        }
        // Siblings of the furniture, so one table of depths orders the lot: an egg goes under
        // the nest's near rim, and every pet stands in front of the furniture.
        for (who in residents) {
            val half = Room.SPRITE * sPx / 2
            // Asleep, with "Pets can sleep" on, in its sleeping hours (Sleep in core): it stays
            // where it stands, and a tap does nothing.
            val asleep = model.petsSleep && Sleep.isAsleep(who.species, who.stage, model.hour)
            val walks = who.stage != Stage.EGG && !model.reduceMotion && !asleep
            // Awake, it walks from spot to spot anywhere on the floor it has (Roaming in core):
            // the whole floor in a room with no nest, the part beside the nest in the living room.
            val roam = if (walks) Roaming.at(who.id, now, area, roomW) else null
            val place = roam?.let { Spot(it.x, 0, it.top, depth(it.top)) } ?: spot(who, clutch, spots, nest, floorSpots)
            val x = (place.centre * widthPx).roundToInt() - half + place.dx * sPx
            val y = place.top * sPx
            // Its shadow follows its walk but not its bob, so it stays on the floor; an egg sits
            // in the nest's.
            if (who.stage != Stage.EGG) {
                val sprite = Sprites.sprite(who.species, who.stage)
                val box = Sprites.contentBox(sprite.rows, sprite.w, sprite.h)
                val shadow = Shadows.pet(box.w, who.species in Sprites.floating)
                FloorOval(x + (box.x * 2 + box.w) * sPx / 2, y + (box.y + box.h + shadow.drop) * sPx, shadow, sPx, shade)
            }
            ResidentView(
                who, s, now, petted?.takeIf { it.first == who.id }?.second, asleep,
                Modifier.zIndex(place.depth).offset { IntOffset(x, y) },
            ) { petted = who.id to model.clock() / 1000.0 }
            // Which one is on show, when there is a choice, alone in this room or not: a pointer
            // that goes with it, bobbing
            // just above the middle of its head, in front of everyone. The zzz of a pet asleep
            // starts below it and rises to its right, clear of it.
            if (who.id == game.activeId && game.residents.size > 1 && petted?.first != who.id) {
                val sprite = Sprites.sprite(who.species, who.stage)
                val box = Sprites.contentBox(sprite.rows, sprite.w, sprite.h)
                val arrow = Sprites.pointer
                val ax = x + ((Sprites.headMiddle(sprite) - arrow.w / 2.0) * sPx).toInt()
                val bob = if (model.reduceMotion) 0 else PetMotion.hover(0u, now)
                val ay = y + (box.y - arrow.h - 3 + bob) * sPx
                PixelImage(arrow, s * arrow.w, Modifier.zIndex(140f).offset { IntOffset(ax, ay) }, fit = PixelFit.CANVAS)
            }
        }
    }
}

/** Where someone is, and how far forward. Eggs are in the nest, at their place in the
 *  clutch, under its near rim; everyone else is spread over the floor at alternating depths. On the floor, whoever stands further down the room
 *  is nearer, so they overlap the ones behind. */
private fun spot(who: Resident, clutch: List<Resident>, spots: List<ClutchSpot>, nest: Item?, floor: Map<String, Pair<Double, Int>>): Spot {
    if (who.stage == Stage.EGG && nest != null) {
        val seat = clutch.indexOfFirst { it.id == who.id }.coerceAtLeast(0)
        val spot = spots.getOrNull(seat)
        return Spot(nest.at ?: 0.25, spot?.dx ?: 0, (nest.seatY ?: 37) + (spot?.dy ?: 0), (Layer.NESTED + seat).toFloat())
    }
    val place = floor[who.id]
    val (top, centre) = when {
        place != null -> place.second to place.first
        else -> Room.FRONT_LANE to 0.5
    }
    // The furniture's front layer sits under every pet; the stack above it is by depth.
    return Spot(centre, 0, top, depth(top))
}

/** Further down the room is nearer: in front of whoever stands behind. */
private fun depth(top: Int): Float = (Layer.PETS + maxOf(0, top - Roaming.BACK)).toFloat()

@Composable
private fun ResidentView(who: Resident, s: Dp, now: Double, pettedAt: Double?, asleep: Boolean, modifier: Modifier, pet: () -> Unit) {
    val world = LocalWorld.current
    val lang = LocalLang.current
    val sprite = Sprites.sprite(who.species, who.stage)
    val box = Sprites.contentBox(sprite.rows, sprite.w, sprite.h)
    val name = world.creatureName(who.species, lang)
    Box(modifier.size(s * sprite.w, s * sprite.h)) {
        PetSprite(
            sprite, s * sprite.w, who.seed, who.stage == Stage.EGG, now, pettedAt = pettedAt, asleep = asleep,
            floats = who.species in Sprites.floating,
        )
        // What a tap lands on: the pixels it draws, not the empty corners of its canvas — in
        // the nest the eggs' boxes overlap almost completely.
        Box(
            Modifier.offset(s * box.x, s * box.y).size(s * box.w, s * box.h)
                .clickable(remember { MutableInteractionSource() }, indication = null, enabled = !asleep, role = Role.Button, onClick = pet)
                .semantics { contentDescription = lang.t(if (asleep) "game.asleepAria" else "game.petAria", mapOf("name" to name)) },
        )
    }
}

/** A bought room's own scene: its wall over its floor, each 128 wide and repeated across the
 *  room's width, the night drawing in the dark theme. */
@Composable
private fun Backdrop(scene: RoomScene, night: Boolean, widthPx: Int, sPx: Int, s: Dp) {
    val tile = Room.BASE_WIDTH * sPx
    val n = ceil(widthPx.toDouble() / tile).toInt()
    Column {
        Row { repeat(n) { scene.wallArt(night)?.let { ArtImage(it, Room.BASE_WIDTH, Scenes.WALL_HEIGHT, s) } } }
        Row { repeat(n) { scene.floorArt(night)?.let { ArtImage(it, Room.BASE_WIDTH, Scenes.FLOOR_HEIGHT, s) } } }
    }
}

/** Which room is on screen, with the way to the others, over the top of the room: only once
 *  there is more than one. */
@Composable
private fun SceneSwitcher(modifier: Modifier) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val scenes = world.game.scenes
    if (scenes.size < 2) return
    val at = scenes.indexOfFirst { it.id == model.viewingScene }.coerceAtLeast(0)
    val scene = scenes[at]
    Row(
        modifier.zIndex(200f).background(p.surfaceColor.copy(alpha = 0.88f), CircleShape).padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconAction(Icons.Outlined.ChevronLeft, lang.t("common.previous"), { model.showRoom(scenes[(at + scenes.size - 1) % scenes.size].id) }, size = 18.dp)
        // The room's name, and a dot for each room you have: where you are among them.
        Column(Modifier.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(lang.t("scene.${scene.id}"), style = p.pixel(12, FontWeight.SemiBold))
                // Just bought: "New", once.
                if (model.arrived?.let { it.isRoom && it.id == scene.id } == true) {
                    Text(
                        lang.t("room.new"), Modifier.background(p.accentColor, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 1.dp),
                        style = p.pixel(10, FontWeight.Bold).copy(color = p.onAccentColor),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                scenes.forEachIndexed { i, _ ->
                    Box(Modifier.size(5.dp).background(if (i == at) p.inkColor else p.lineColor, CircleShape))
                }
            }
        }
        IconAction(Icons.Outlined.ChevronRight, lang.t("common.next"), { model.showRoom(scenes[(at + 1) % scenes.size].id) }, size = 18.dp)
    }
}

/** The wall: one tile, repeated across the room's width. */
@Composable
private fun Wallpaper(name: String, widthPx: Int, sPx: Int, s: Dp) {
    val tile = Room.TILE_WIDTH * sPx
    Row {
        repeat(ceil(widthPx.toDouble() / tile).toInt()) { ArtImage(name, Room.TILE_WIDTH, Room.BASE_HEIGHT, s) }
    }
}

/** A shadow on the floor: its rows in base pixels, the middle one at `y`, centred on `cx` (both
 *  in screen pixels). Over the rug and under everything that stands. */
@Composable
private fun FloorOval(cx: Int, y: Int, shadow: FloorShadow, sPx: Int, shade: Color) {
    val color = shade.copy(alpha = shade.alpha * shadow.strength.toFloat())
    val rows = shadow.rows
    Canvas(Modifier.zIndex(Layer.FLOOR + 0.5f).offset { IntOffset(cx - shadow.width * sPx / 2, y - sPx) }.size(1.dp)) {
        rows.forEachIndexed { i, w ->
            drawRect(color, topLeft = Offset((shadow.width - w) / 2f * sPx, i * sPx.toFloat()), size = Size(w * sPx.toFloat(), sPx.toFloat()))
        }
    }
}
