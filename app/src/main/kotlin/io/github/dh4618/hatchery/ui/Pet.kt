package io.github.dh4618.hatchery.ui

import androidx.activity.compose.BackHandler
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.material3.Icon
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import io.github.dh4618.hatchery.model.AppModel
import io.github.dh4618.hatchery.model.AppTab
import io.github.dh4618.hatchery.core.Scenes
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import io.github.dh4618.hatchery.core.Owned
import io.github.dh4618.hatchery.core.Achievements
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.dh4618.hatchery.core.Game
import io.github.dh4618.hatchery.core.Seeds
import io.github.dh4618.hatchery.core.Sprites
import io.github.dh4618.hatchery.core.Stage
import io.github.dh4618.hatchery.core.Tier
import io.github.dh4618.hatchery.model.LocalWorld
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** A stage change, shown for two seconds: the thing the stars were for. */
private data class Tada(val species: String, val stage: Stage, val at: Double)

/** Where completed tasks turn into something: the room, the one you are feeding, what you
 *  own, and every picture collected. It only ever reads the task log; nothing in here can
 *  tick a task, which keeps the report and the streak honest while this sits on top. */
@Composable
fun PetPage() {
    val model = LocalModel.current
    val world = LocalWorld.current
    val lang = LocalLang.current
    var tada by remember { mutableStateOf<Tada?>(null) }
    // Watches every entry's stage, not only the one on show, so it does not quietly depend
    // on feeding growing only that one.
    val stages = world.game.collection.associate { it.id to it.stage }
    var before by remember { mutableStateOf(stages) }
    LaunchedEffect(stages) {
        val changed = stages.entries.firstOrNull { (id, stage) -> before[id] != null && before[id] != stage }
        before = stages
        val species = changed?.let { c -> world.game.collection.firstOrNull { it.id == c.key }?.species } ?: return@LaunchedEffect
        val shown = Tada(species, changed.value, model.clock() / 1000.0)
        tada = shown
        delay(2200)
        if (tada == shown) tada = null
    }
    // The tab opens on the room the pet on show lives in.
    // Pets a room can't fit move first, to rooms with space.
    // Something just bought opens on its room instead.
    LaunchedEffect(Unit) {
        model.settleRooms()
        if (!model.showUnseen()) model.world().game.let { g -> g.activeId?.let { model.viewingScene = g.homeOf(it) } }
        model.showBox()
    }
    // Up to the Feeding card, at once rather than gliding: a hatching or an opened box covers the
    // page meanwhile, and is gone to show the pet on show there and in its room.
    val scroll = rememberScrollState()
    var called by remember { mutableIntStateOf(model.roomCalls) }
    LaunchedEffect(model.roomCalls) {
        if (model.roomCalls != called) scroll.scrollTo(0)
        called = model.roomCalls
    }
    // The room stays put while the rest scrolls under it: whoever you tap below, you see up here.
    // On a phone on its side it would leave nothing to scroll, so there it goes with the page.
    val pinned = LocalConfiguration.current.screenHeightDp >= 560
    val peek = remember { Peek() }
    LaunchedEffect(peek.unmet) {
        if (peek.unmet == null) return@LaunchedEffect
        // Scrolling closes a hint, or a few seconds.
        withTimeoutOrNull(HINT_SHOWN_MS) { snapshotFlow { scroll.value }.drop(1).first() }
        peek.unmet = null
    }
    Box(Modifier.fillMaxSize().closesOnTap(peek)) {
        TabScaffold {
            if (pinned) RoomView()
            Column(Modifier.fillMaxSize().onGloballyPositioned { peek.top = it.positionInWindow().y }.verticalScroll(scroll).padding(bottom = 30.dp)) {
                if (!pinned) RoomView()
                RoomStatus()
                BoxCard(Modifier.padding(horizontal = 20.dp).padding(top = 16.dp))
                MovedNote(Modifier.padding(horizontal = 20.dp).padding(top = 16.dp))
                PetNote(Modifier.padding(horizontal = 20.dp).padding(top = 16.dp))
                Column(Modifier.padding(horizontal = 20.dp).padding(top = 16.dp)) {
                    FieldLabel(lang.t("game.raising"), Modifier.padding(top = 2.dp, bottom = 6.dp))
                    FeedingCard()
                    FieldLabel(lang.t("game.collection"), Modifier.padding(top = 20.dp, bottom = 6.dp))
                    CollectionGrid(peek)
                    FieldLabel(lang.t("game.album"), Modifier.padding(top = 20.dp, bottom = 6.dp))
                    AlbumList()
                }
            }
        }
        val box = model.unboxed
        if (box != null) key(box.id) { UnboxView(box) { model.unboxed = null } }
        else tada?.let { TadaView(it) { tada = null } }
    }
    if (model.noRoomToHatch) NoRoomDialog()
}

/** Under the room, once there is more than one: how many of its spaces are taken. A room can
 *  hold more than it has space for (a living room from before rooms, or two hatcheries
 *  joined) when no other room has space: then they take turns on the floor, and the way to
 *  another room is the store. */
@Composable
private fun RoomStatus() {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val game = world.game
    val scene = Scenes.scene(model.viewingScene)?.takeIf { game.ownsScene(it.id) } ?: Scenes.all.first()
    val n = game.livingIn(scene.id).size
    val counts = mapOf("n" to "$n", "cap" to "${Scenes.CAPACITY}")
    if (n > Scenes.CAPACITY) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { model.tab = AppTab.STORE }.padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(lang.t("game.overfull", counts), Modifier.weight(1f), style = p.ui(13).copy(color = p.mutedColor))
            Text(lang.t("tab.store") + " ›", style = p.ui(13, FontWeight.SemiBold).copy(color = p.accentColor))
        }
    } else if (game.scenes.size > 1) {
        Text(lang.t("game.spaces", counts), Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = p.ui(13).copy(color = p.mutedColor))
    }
}

/** The blind boxes still shut, first on the page and nowhere else until they are opened, one at
 *  a time, the first bought first. */
@Composable
private fun BoxCard(modifier: Modifier) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val boxes = LocalWorld.current.game.eggs.filter { it.species == null }
    val next = boxes.firstOrNull() ?: return
    Row(
        modifier.fillMaxWidth().pixelCard(p, on = true, padding = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        EggBox(72.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (boxes.size == 1) lang.t("box.one") else lang.t("box.many", mapOf("n" to "${boxes.size}")),
                style = p.pixel(17, FontWeight.SemiBold),
            )
            Text(lang.t("box.inside"), style = p.ui(12).copy(color = p.mutedColor))
        }
        FilledButton({ model.open(next.id) }) { FilledText(lang.t("game.open"), 15, pixel = true) }
    }
}

/** "Blip moved to the Garden, where there's more room.": after `settleRooms` moved someone. */
@Composable
private fun MovedNote(modifier: Modifier) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val moves = model.moved ?: return
    val rows = world.game.collection.associateBy { it.id }
    fun name(id: String) = world.creatureName(rows[id]?.species, lang)
    val text = moves.groupBy { it.to }.entries.joinToString(" ") { (room, here) ->
        val names = here.map { name(it.id) }
        val vars = mapOf("room" to lang.t("scene.$room"))
        if (names.size == 1) lang.t("moved.one", vars + ("name" to names[0]))
        else lang.t("moved.many", vars + ("names" to names.dropLast(1).joinToString(lang.t("moved.comma")) + lang.t("moved.and") + names.last()))
    }
    val first = rows[moves.first().id]
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surfaceColor).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (first?.species != null) PixelImage(Sprites.sprite(first.species, first.stage), 40.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(text, style = p.ui(15))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledButton(lang.t("moved.go"), {
                    model.showRoom(moves.first().to)
                    model.moved = null
                })
                QuietButton(lang.t("moved.ok"), { model.moved = null })
            }
        }
    }
}

/** An egg about to hatch with every room full: it can't until there is space, and the way to a
 *  new room is the store. */
@Composable
private fun NoRoomDialog() {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val close = { model.noRoomToHatch = false }
    AlertDialog(
        onDismissRequest = close,
        containerColor = p.surfaceColor,
        title = { Text(lang.t("hatch.noRoomTitle"), style = p.ui(17, FontWeight.SemiBold)) },
        text = { Text(lang.t("hatch.noRoomBody"), style = p.ui(14)) },
        confirmButton = {
            TextButton({ close(); model.tab = AppTab.STORE }) {
                Text(lang.t("hatch.toStore"), style = p.ui(14, FontWeight.SemiBold).copy(color = p.accentColor))
            }
        },
        dismissButton = {
            TextButton(close) { Text(lang.t("common.cancel"), style = p.ui(14).copy(color = p.mutedColor)) }
        },
    )
}

/** Where the pet on show lives, and the way to move it to another room with space: only once
 *  there is more than one room. */
@Composable
private fun LivesIn(id: String) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val game = world.game
    if (game.scenes.size < 2) return
    var menu by remember { mutableStateOf(false) }
    val home = game.homeOf(id)
    Box(Modifier.padding(top = 4.dp)) {
        Row(
            Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button) { menu = true }.padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(lang.t("game.livesIn"), style = p.ui(12).copy(color = p.mutedColor))
            Text(lang.t("scene.$home"), style = p.ui(12, FontWeight.SemiBold).copy(color = p.accentColor))
            Icon(Icons.Outlined.ExpandMore, null, tint = p.accentColor, modifier = Modifier.size(14.dp))
        }
        DropdownMenu(menu, { menu = false }, containerColor = p.surfaceColor) {
            for (scene in game.scenes) {
                val here = scene.id == home
                val full = !here && !game.hasSpace(scene.id)
                DropdownMenuItem(
                    text = {
                        Text(
                            lang.t("scene.${scene.id}") + if (full) " · " + lang.t("game.full") else "",
                            style = p.ui(15, if (here) FontWeight.SemiBold else FontWeight.Normal).copy(color = if (here) p.accentColor else if (full) p.mutedColor else p.inkColor),
                        )
                    },
                    enabled = !full,
                    onClick = { menu = false; if (!here) model.moveTo(scene.id) },
                )
            }
        }
    }
}

@Composable
private fun FeedingCard() {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val game = world.game
    val active = game.activeEntry
    val species = active?.species
    if (active == null || species == null) {
        EmptyNote(lang.t("game.nothingRaising"))
        return
    }
    val tier = Tier.of(species)
    val stage = Game.stage(active.progress, tier, active.species)
    val step = Game.nextStage(active.progress, tier, active.species)
    val balance = world.balance
    val canFeed = step != null && balance >= Game.FEED_COST
    val now by rememberClock()
    val name = world.creatureName(species, lang)
    Row(Modifier.fillMaxWidth().tierCard(p, tier, padding = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        PetSprite(
            Sprites.sprite(species, stage), 96.dp, Seeds.fromId(active.id), stage == Stage.EGG, now,
            modifier = Modifier.semantics { contentDescription = name }, floats = species in Sprites.floating,
        )
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(name, style = p.pixel(17, FontWeight.SemiBold))
                TierBadge(tier, 14.dp)
            }
            Text(lang.t("stage.${stage.raw}"), Modifier.padding(top = 1.dp), style = p.pixel(12).copy(color = p.accentColor))
            if (stage != Stage.EGG) LivesIn(active.id)
            // Every pet's card is the same size, whatever it shows, so choosing another pet never
            // moves what is under it: two lines are kept for the line about the pet, and room for
            // the bar and the button once it is fully grown.
            //
            // A line about the pet, once it has hatched: an opened egg is not named yet, and
            // this would name it. A pet drawn without one has none.
            val about = if (stage != Stage.EGG) lang.maybe("about.$species") else null
            Text(
                about ?: "", Modifier.padding(top = 4.dp).then(if (about == null) Modifier.clearAndSetSemantics {} else Modifier),
                style = p.ui(12).copy(color = p.mutedColor), minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            val grown = step == null
            Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(6.dp).alpha(if (grown) 0f else 1f).clip(CircleShape).background(p.lineColor)) {
                Box(Modifier.fillMaxWidth((step?.done ?: 0).toFloat() / maxOf(1, step?.need ?: 1)).height(6.dp).clip(CircleShape).background(p.accentColor))
            }
            Text(
                if (step != null) lang.t("game.toNext", mapOf("done" to "${step.done}", "need" to "${step.need}", "stage" to lang.t("stage.${step.into.raw}")))
                else lang.t("game.fullyGrown"),
                Modifier.padding(top = 5.dp), style = p.ui(12).copy(color = p.mutedColor),
            )
            // An egg is not fed, it is hatched: same star, same step, the right verb.
            FilledButton(
                { model.feed() },
                Modifier.padding(top = 10.dp).fillMaxWidth().alpha(if (grown) 0f else 1f).then(if (grown) Modifier.clearAndSetSemantics {} else Modifier),
                enabled = canFeed,
            ) {
                FilledText(lang.t(if (stage == Stage.EGG) "game.hatch" else "game.feed"), 14, pixel = true)
                StarPrice(Game.FEED_COST, p.onAccentColor, tint = p.onAccent)
            }
        }
    }
}

@Composable
private fun CollectionGrid(peek: Peek) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val game = world.game
    // What is still in its blind box is not here yet: it has a card of its own (BoxCard).
    val rows = game.collection.filter { it.species != null }
    if (rows.isNotEmpty()) Hint(lang.t("game.collectionHint"), Modifier.padding(bottom = 8.dp))
    // An earned egg with no space for it yet. It arrives, with its popup, when a hatch makes room.
    if (world.gift != null && !world.giftFits) {
        Text(
            lang.t("gift.doorstep"),
            Modifier.fillMaxWidth().padding(bottom = 10.dp).background(p.accentSoft, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
            style = p.ui(13, FontWeight.SemiBold).copy(color = p.accentColor),
        )
    }
    // What it would take to meet it: a hint, for a pet from a hidden achievement.
    fun hint(unmet: Achievements.Unmet) = lang.t(unmet.from?.let { "hint.$it" } ?: "dex.fromEgg")
    // What you own, then every pet not yet met.
    val cells: List<Any> = rows + world.dex
    // The bubble is over what comes after the grid, when it is under the last row.
    Box(Modifier.zIndex(1f)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (line in cells.chunked(3)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (cell in line) {
                        if (cell is Achievements.Unmet) {
                            // Greyed out: its shape and nothing else. Tapping says only what it would
                            // take to meet it, in a bubble over its card.
                            val shown = peek.unmet == cell
                            Box(
                                Modifier.weight(1f).pixelCard(p, frame = if (shown) p.mutedColor else p.lineColor).aspectRatio(1f)
                                    .clickable { peek.tap(cell) }
                                    .clearAndSetSemantics {
                                        contentDescription = lang.t("dex.unknown")
                                        if (shown) stateDescription = hint(cell)
                                    }
                                    .padding(6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                PixelImage(Sprites.sprite(cell.species, Stage.ADULT).silhouette, 56.dp, Modifier.alpha(0.45f), fit = PixelFit.CANVAS, tint = p.muted)
                            }
                            continue
                        }
                        val row = cell as Owned
                        val species = row.species ?: continue
                        // The card is the button: tapping a pet puts it on show.
                        val on = game.activeId == row.id
                        Column(
                            Modifier.weight(1f).tierCard(p, row.tier, on = on).aspectRatio(1f)
                                .clickable(role = Role.RadioButton) { model.select(row.id) }
                                .semantics {
                                    selected = on
                                    contentDescription = "${world.creatureName(species, lang)} · ${lang.t("tier.${(row.tier ?: Tier.COMMON).raw}")} · ${lang.t("stage.${row.stage.raw}")}"
                                }
                                .padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                        ) {
                            PixelImage(Sprites.sprite(species, row.stage), 56.dp, fit = PixelFit.CANVAS)
                            // Rarity shows as soon as the egg is opened, before the name does.
                            row.tier?.let { TierBadge(it) }
                            // Fully grown, it has earned its name, and the card shows it.
                            if (Game.isFullyGrown(row.progress, row.tier ?: Tier.COMMON, row.species)) {
                                Text(world.creatureName(species, lang), style = p.pixel(12, FontWeight.SemiBold).copy(color = p.mutedColor), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        peek.unmet?.let { unmet ->
            val at = cells.indexOf(unmet)
            if (at >= 0) HintBubble(hint(unmet), at, peek)
        }
    }
}

@Composable
private fun AlbumList() {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val game = world.game
    val album = game.album
    if (album.isEmpty()) {
        EmptyNote(lang.t("game.albumEmpty"))
        return
    }
    // Says which of the two modes the icon is in, so "nothing is ringed" reads as "the plain
    // egg" rather than as nothing having been set.
    Hint(lang.t(if (game.icon != null) "game.pinHint" else "game.following"))
    for (row in album) {
        Column(Modifier.fillMaxWidth().hairline(p).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(world.creatureName(row.species, lang), style = p.pixel(13, FontWeight.SemiBold).copy(color = p.mutedColor))
                TierBadge(row.tier, 14.dp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (stage in row.stages) {
                    val pinned = game.isPinned(row.species, stage)
                    // Tapping the pinned picture again clears it, or the plain egg would be
                    // unreachable once anything was pinned.
                    Box(
                        Modifier.pixelCard(p, on = pinned)
                            .clickable { if (pinned) model.unpin() else model.pin(row.species, stage) }
                            .semantics {
                                selected = pinned
                                contentDescription = "${world.creatureName(row.species, lang)} · ${lang.t("stage.${stage.raw}")}"
                            }
                            .padding(8.dp),
                    ) {
                        PixelImage(Sprites.sprite(row.species, stage), 48.dp, fit = PixelFit.CANVAS)
                    }
                }
            }
        }
    }
}

/** A stage change, over the page for two seconds: the thing the stars were for. Hatching
 *  shows both the animal and its name here, for the first time. */
@Composable
private fun TadaView(tada: Tada, close: () -> Unit) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val now by rememberClock()
    val e = if (model.reduceMotion) 10.0 else now - tada.at
    val name = world.creatureName(tada.species, lang)
    Column(
        Modifier.fillMaxSize().background(p.bgColor.copy(alpha = 0.76f))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = close)
            .semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
                contentDescription = "${lang.t("game.tada")} $name"
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(128.dp).scale(pop(e)), contentAlignment = Alignment.Center) {
            val spark = spark(e)
            for (i in 0 until 8) {
                Box(Modifier.size(128.dp).rotate(i * 45f), contentAlignment = Alignment.Center) {
                    Box(Modifier.offset(y = spark.first.dp).size(6.dp).scale(spark.second).alpha(spark.third).background(p.accentColor))
                }
            }
            // On a card dressed for its tier, so a rare hatch looks the part.
            Box(Modifier.tierCard(p, Tier.of(tada.species)).padding(14.dp)) {
                PixelImage(Sprites.sprite(tada.species, tada.stage), 96.dp)
            }
        }
        val (wordScale, wordAlpha) = word(e)
        Text(lang.t("game.tada"), Modifier.padding(top = 12.dp).scale(wordScale).alpha(wordAlpha), style = p.pixel(32, FontWeight.Bold).copy(color = p.accentColor))
        // Just the name: the moment is meeting it, not reading its stage or tier, which the
        // Feeding card and the collection already say.
        Text(name, Modifier.padding(top = 2.dp), style = p.pixel(18, FontWeight.SemiBold))
    }
}

/** A blind box opened: it shakes, and a foil bag slides out and waits. A tap or a swipe tears
 *  it, and the egg inside jumps clear, with its rarity, and hovers until another tap closes it.
 *  Back closes it at any time: the egg is already in the nest. */
@Composable
private fun UnboxView(box: AppModel.Unboxed, close: () -> Unit) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val view = LocalView.current
    // Its own clock: some frames are held for less time than the room's clock takes to tick.
    var now by remember { mutableLongStateOf(model.clock()) }
    if (!model.reduceMotion) LaunchedEffect(Unit) { while (true) withFrameMillis { now = model.clock() } }
    // With less motion there is nothing to play: the egg, at once and still.
    val torn = if (model.reduceMotion) Unboxing.TEARING else box.tornAt?.let { now - it }
    val played = now - box.at
    val told = torn != null && torn >= Unboxing.TEARING
    val sealed = torn == null && played >= Unboxing.SEALED
    val frame = Unboxing.frame(played, torn)
    val tear by rememberUpdatedState {
        if (sealed) {
            model.unboxed = box.copy(tornAt = model.clock())
            // Felt as it tears. Before Android 11 the nearest is a long press's.
            view.performHapticFeedback(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS)
        }
    }
    val tap = {
        when {
            told -> close()
            sealed -> tear()
            // Still in the box: on to the bag.
            torn == null -> model.unboxed = box.copy(at = model.clock() - Unboxing.SEALED)
        }
    }
    BackHandler(onBack = close)
    val tier = Tier.of(box.species)
    val line = lang.t("box.reveal", mapOf("tier" to lang.t("tier.${tier.raw}")))
    val nest = lang.t("box.nest")
    val u = wholeScale(288.dp, 48)
    Column(
        Modifier.fillMaxSize().background(p.bgColor.copy(alpha = 0.96f))
            .pointerInput(Unit) { detectDragGestures(onDragStart = { tear() }) { _, _ -> } }
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = tap)
            .clearAndSetSemantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = if (told) "$line $nest" else lang.t("box.tear")
                onClick { tap(); true }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box {
            ArtFrame("unbox_back", 48, frame, u, frameHeight = 58)
            Unboxing.egg(frame)?.let { (x, y) ->
                PixelImage(Sprites.sprite(box.species, Stage.EGG), u * 24, Modifier.offset(u * x, u * y), fit = PixelFit.CANVAS)
            }
            ArtFrame("unbox_front", 48, frame, u, frameHeight = 58)
        }
        Box(Modifier.padding(horizontal = 24.dp).padding(top = 8.dp), contentAlignment = Alignment.TopCenter) {
            Text(lang.t("box.tear"), Modifier.alpha(if (sealed) 1f else 0f), style = p.pixel(20, FontWeight.SemiBold).copy(textAlign = TextAlign.Center))
            Column(
                Modifier.alpha(if (told) 1f else 0f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(line, style = p.pixel(28, FontWeight.Bold).copy(color = p.accentColor, textAlign = TextAlign.Center))
                TierBadge(tier, 14.dp)
                Text(nest, Modifier.padding(top = 2.dp), style = p.ui(15).copy(textAlign = TextAlign.Center))
            }
        }
    }
}

/** The opening's frames (art/box in the iOS repository): how long each is held, and where the
 *  egg is in it, in pixels of the art, once it shows. The iOS app's numbers, in milliseconds. */
internal object Unboxing {
    /** Frames 0 to 4, once: the box, until the bag is out of it. 5 is the bag, sealed. */
    private val box = listOf(200L, 70L, 70L, 110L, 140L)
    const val SEALED = 590L

    /** Frames 6 to 10, once: the tear, and the egg jumping clear. 11 and 12 then take turns. */
    private val tear = listOf(90L, 90L, 100L, 90L, 140L)
    const val TEARING = 510L
    private const val HOVER = 450L

    fun frame(played: Long, torn: Long?): Int =
        if (torn == null) at(played, box) ?: 5
        else at(torn, tear)?.let { 6 + it } ?: (11 + ((torn - TEARING) / HOVER % 2).toInt())

    /** Which of these it is `e` in; null once they have all played. */
    private fun at(e: Long, holds: List<Long>): Int? {
        var end = 0L
        for ((i, held) in holds.withIndex()) {
            end += held
            if (e < end) return i
        }
        return null
    }

    fun egg(frame: Int): Pair<Int, Int>? = when (frame) {
        8 -> 12 to 15
        9 -> 12 to 11
        10 -> 12 to 3
        11 -> 12 to 7
        12 -> 12 to 6
        else -> null
    }
}

/** A pet's rarity: one sparkle for Common, two for Rare, three for Legendary. Common is quiet,
 *  in the muted ink; the rarer ones take the accent. The word is what a screen reader hears,
 *  and `withName` writes it out too, for the hatch card. */
@Composable
fun TierBadge(tier: Tier, size: Dp = 7.dp, withName: Boolean = false, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val lang = LocalLang.current
    val word = lang.t("tier.${tier.raw}")
    val tint = if (tier == Tier.COMMON) p.muted else p.accent
    Row(
        modifier.clearAndSetSemantics { contentDescription = word },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        repeat(tier.sparkles) { PixelImage(Sprites.sparkle, size, tint = tint) }
        if (withName) {
            Text(word, Modifier.padding(start = 3.dp), style = p.ui(12, FontWeight.SemiBold).copy(color = if (tier == Tier.COMMON) p.mutedColor else p.accentColor))
        }
    }
}

// Held frames, as the iOS app's: each value holds until the next mark.

private fun pop(e: Double): Float {
    val q = e / 0.55
    return when {
        q < 0.22 -> 0.4f
        q < 0.45 -> 1.18f
        q < 0.70 -> 0.94f
        else -> 1f
    }
}

private fun word(e: Double): Pair<Float, Float> {
    val q = e / 0.5
    return when {
        q < 0.34 -> 0.6f to 0f
        q < 0.62 -> 1.12f to 1f
        else -> 1f to 1f
    }
}

/** Rise, size and opacity of the eight sparks. */
private fun spark(e: Double): Triple<Float, Float, Float> {
    val q = e / 0.7
    return when {
        q < 0.14 -> Triple(-20f, 1f, 0f)
        q < 0.42 -> Triple(-52f, 1f, 1f)
        q < 0.70 -> Triple(-80f, 1f, 1f)
        q < 1 -> Triple(-98f, 0.5f, 1f)
        else -> Triple(-110f, 0.5f, 0f)
    }
}
