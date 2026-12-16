package io.github.dh4618.hatchery.ui

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import io.github.dh4618.hatchery.core.Scenes
import io.github.dh4618.hatchery.core.RoomScene
import kotlinx.coroutines.delay
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.Icon
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.Icons
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.dh4618.hatchery.core.Catalogue
import io.github.dh4618.hatchery.core.EggBlock
import io.github.dh4618.hatchery.core.Game
import io.github.dh4618.hatchery.core.Item
import io.github.dh4618.hatchery.core.Room
import io.github.dh4618.hatchery.core.Sprites
import io.github.dh4618.hatchery.core.eggBlock
import io.github.dh4618.hatchery.model.LocalWorld

/** What stars are for. The balance is shown large at the top: this is the page where the
 *  number is the point, and the header's copy is a glance.
 *
 *  Furniture rows come from the catalogue in the core, so a new item appears here, priced and
 *  named, without this file changing. */
@Composable
fun StorePage() {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val balance = world.balance
    val spaces = world.game.eggsLeft
    // An egg is only sold while there is a new pet for it to hold.
    val block = world.game.eggBlock()
    var eggAt by remember { mutableStateOf<Offset?>(null) }
    var justBought by remember { mutableStateOf(false) }
    // Only just after buying: coming back to the store later doesn't say it again.
    LaunchedEffect(model.eggsBought) {
        val left = 3000 - (model.clock() - model.eggBoughtAt)
        if (model.eggsBought == 0 || left <= 0) return@LaunchedEffect
        justBought = true
        delay(left)
        justBought = false
    }
    TabScaffold {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 2.dp, bottom = 30.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PixelImage(Sprites.star, 18.dp)
                Text("${countedStars(balance)}", style = p.pixel(28, FontWeight.SemiBold).copy(color = p.accentColor))
                Text(lang.t("game.starsLabel"), style = p.ui(12).copy(color = p.mutedColor))
            }

            FieldLabel(lang.t("game.store"), Modifier.padding(top = 20.dp, bottom = 6.dp))
            Row(Modifier.fillMaxWidth().pixelCard(p, padding = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    Modifier.size(56.dp).alpha(0.75f).onGloballyPositioned { eggAt = it.boundsInRoot().center },
                    contentAlignment = Alignment.Center,
                ) {
                    PixelImage(Sprites.mysteryEgg, 56.dp, saturation = 0.45f)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(lang.t("game.mysteryEgg"), style = p.pixel(17, FontWeight.SemiBold))
                    // The cap, in the open: a limit you only meet when the button stops
                    // working feels like a fault.
                    Text(lang.t("game.eggSpaces", mapOf("n" to "$spaces", "max" to "${Game.MAX_EGGS}")), style = p.ui(12).copy(color = p.mutedColor))
                    // Where the egg went, for a few seconds after buying it.
                    AnimatedVisibility(justBought, enter = fadeIn(), exit = fadeOut()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Outlined.Check, null, tint = p.accentColor, modifier = Modifier.size(14.dp))
                            Text(lang.t("game.eggAdded"), style = p.ui(12, FontWeight.Medium).copy(color = p.accentColor))
                        }
                    }
                }
                FilledButton({ model.buyEgg(eggAt) }, enabled = block == null && spaces > 0 && balance >= Game.EGG_PRICE) {
                    StarPrice(Game.EGG_PRICE, p.onAccentColor, tint = p.onAccent)
                }
            }
            // Two reasons the button can be off that need words: no new pet for an egg to hold,
            // or a full shelf — in that order, since room doesn't help the first. Too few stars
            // needs none: the greyed price says it.
            if (block != null) {
                Hint(blockText(block, lang), Modifier.padding(top = 6.dp))
            } else if (spaces == 0) {
                Hint(lang.t("game.eggsFull", mapOf("max" to "${Game.MAX_EGGS}")), Modifier.padding(top = 6.dp))
            }
            Hint(lang.t("game.storeHint"), Modifier.padding(top = 14.dp))

            // Rooms: more places for pets to live, each with its own scene.
            FieldLabel(lang.t("game.rooms"), Modifier.padding(top = 20.dp, bottom = 6.dp))
            Hint(lang.t("game.roomsHint", mapOf("n" to "${Scenes.CAPACITY}")), Modifier.padding(bottom = 10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (scene in Scenes.all.filter { !it.isLivingRoom }) SceneRow(scene, balance)
            }

            // Decorations for the rooms you have, each for its own room.
            val forSale = Catalogue.forSale.filter { world.game.ownsScene(it.scene) }
            if (forSale.isNotEmpty()) {
                FieldLabel(lang.t("game.furniture"), Modifier.padding(top = 20.dp, bottom = 10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (item in forSale) ItemRow(item, balance)
                }
            }
        }
    }
}

@Composable
private fun ItemRow(item: Item, balance: Int) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val party = rememberCelebration(item.id)
    Row(Modifier.fillMaxWidth().celebrating(party).pixelCard(p, on = party < 1f, padding = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(56.dp).clipToBounds(), contentAlignment = Alignment.Center) { Thumb(item) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(lang.t("item.${item.id}"), style = p.pixel(17, FontWeight.SemiBold))
            // Which room it goes in, once there is more than one; until then, what kind of thing.
            Text(
                if (world.game.scenes.size > 1) lang.t("scene.${item.scene}") else lang.t("slot.${item.slot}"),
                style = p.ui(12).copy(color = p.mutedColor),
            )
        }
        // Bought once, and no selling it back, so an owned row is a label rather than a dead
        // button.
        if (world.game.isOwned(item.id)) {
            OwnedStamp(item.id)
        } else {
            FilledButton({ model.buyItem(item.id) }, enabled = balance >= item.price) {
                StarPrice(item.price, p.onAccentColor, tint = p.onAccent)
            }
        }
    }
}

/** A room for sale: a look at its scene, its name, and its price or that it is yours. */
@Composable
private fun SceneRow(scene: RoomScene, balance: Int) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val party = rememberCelebration(scene.id)
    Row(Modifier.fillMaxWidth().celebrating(party).pixelCard(p, on = party < 1f, padding = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        // The scene itself, small: its wall over its floor, a whole scale that fits.
        Column(Modifier.clip(RoundedCornerShape(6.dp))) {
            val s = wholeScale(64.dp, Room.BASE_WIDTH)
            scene.wallArt(p.isDark)?.let { ArtImage(it, Room.BASE_WIDTH, Scenes.WALL_HEIGHT, s) }
            scene.floorArt(p.isDark)?.let { ArtImage(it, Room.BASE_WIDTH, Scenes.FLOOR_HEIGHT, s) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(lang.t("scene.${scene.id}"), style = p.pixel(17, FontWeight.SemiBold))
            Text(lang.t("game.roomSpace", mapOf("n" to "${Scenes.CAPACITY}")), style = p.ui(12).copy(color = p.mutedColor))
        }
        if (world.game.ownsScene(scene.id)) {
            OwnedStamp(scene.id)
        } else {
            FilledButton({ model.buyScene(scene.id) }, enabled = balance >= scene.price) {
                StarPrice(scene.price, p.onAccentColor, tint = p.onAccent)
            }
        }
    }
}

/** The art at the largest whole scale that fits the box. A wallpaper is its tile; any other
 *  item is its first piece. */
@Composable
private fun Thumb(item: Item) {
    val model = LocalModel.current
    if (item.slot == "wallpaper") {
        ArtImage(model.theme.roomTile, Room.TILE_WIDTH, Room.BASE_HEIGHT, wholeScale(56.dp, Room.BASE_HEIGHT))
    } else {
        val piece = item.pieces.firstOrNull() ?: return
        ArtImage(piece.art, piece.w, piece.h, wholeScale(56.dp, maxOf(piece.w, piece.h)))
    }
}

private fun blockText(block: EggBlock, lang: Lang): String = when (block) {
    EggBlock.Held -> lang.t("game.eggHeld")
    is EggBlock.Rare -> if (block.need == 1) lang.t("game.eggRareOne") else lang.t("game.eggRare", block.need)
    EggBlock.Legendary -> lang.t("game.eggLegendary")
    EggBlock.All -> lang.t("game.eggAll")
}
