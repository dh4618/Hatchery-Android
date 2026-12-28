package io.github.dh4618.hatchery.ui

import androidx.compose.ui.text.style.TextAlign
import io.github.dh4618.hatchery.core.Game
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.spring
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.dh4618.hatchery.core.Achievements
import io.github.dh4618.hatchery.core.BonusState
import io.github.dh4618.hatchery.core.Sprite
import io.github.dh4618.hatchery.core.Stage
import io.github.dh4618.hatchery.core.Quest
import io.github.dh4618.hatchery.core.Sprites
import io.github.dh4618.hatchery.model.LocalWorld
import kotlinx.coroutines.delay

// The daily quest: tick tasks, reach a milestone, collect its stars. As the web app has it:
//
//   QuestRing     today's progress, drawn round the star in the header's counter
//   QuestSheet    the quest itself, opened from that counter
//   RewardPopup   a reached milestone, which stays until you collect it
//   BonusChest    the all-done bonus, at the end of today's progress bar
//
// The rules are in the core (Quest.kt); nothing here decides anything about stars.

private val GOAL = Quest.milestones.last().at

/** One segment per task up to the last milestone, filled as today's tasks are ticked, round
 *  whatever it holds. */
@Composable
fun QuestRing(ticked: Int, size: Dp = 28.dp, lineWidth: Dp = 2.dp, content: @Composable BoxScope.() -> Unit) {
    val p = LocalPalette.current
    val filled = minOf(ticked, GOAL)
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = lineWidth.toPx()
            val inset = w / 2 + 0.5f
            val span = 360f / GOAL
            val gap = 0.16f * 180f / Math.PI.toFloat()
            for (i in 0 until GOAL) {
                drawArc(
                    color = if (i < filled) p.accentColor else p.mutedColor.copy(alpha = 0.22f),
                    startAngle = -90f + i * span + gap / 2,
                    sweepAngle = span - gap,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(this.size.width - 2 * inset, this.size.height - 2 * inset),
                    style = Stroke(width = w),
                )
            }
        }
        content()
    }
}

/** A button that knows where it is on screen, so the stars it pays can be thrown from it. */
@Composable
internal fun CollectButton(label: String, large: Boolean = false, onCollect: (Offset?) -> Unit) {
    val p = LocalPalette.current
    var centre by remember { mutableStateOf<Offset?>(null) }
    Box(
        Modifier
            .onGloballyPositioned { centre = it.boundsInRoot().center }
            .background(p.accentColor, RoundedCornerShape(if (large) 12.dp else 8.dp))
            .clickable { onCollect(centre) }
            .padding(vertical = if (large) 13.dp else 8.dp, horizontal = if (large) 48.dp else 12.dp),
    ) {
        // The big one closes a popup, in the reading face; the small one sits in a quest row,
        // a game button like a price.
        Text(label, style = (if (large) p.ui(15, FontWeight.SemiBold) else p.pixel(14, FontWeight.SemiBold)).copy(color = p.onAccentColor))
    }
}

/** The quest, opened from the header's counter. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestSheet() {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val quest = world.quest
    ModalBottomSheet(onDismissRequest = { model.showQuest = false }, containerColor = p.surfaceColor) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(lang.t("quest.title"), Modifier.weight(1f), style = p.display(19))
                IconAction(Icons.Outlined.Close, lang.t("common.close"), { model.showQuest = false })
            }
            Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                QuestRing(quest.ticked, 44.dp, 4.dp) {
                    Text("${minOf(quest.ticked, GOAL)}", style = p.pixel(16).copy(color = p.inkColor))
                }
                Column {
                    Text(lang.t(if (quest.ticked == 1) "quest.tickedOne" else "quest.ticked", quest.ticked), style = p.pixel(15, FontWeight.SemiBold))
                    Text(lang.t("quest.collected", mapOf("n" to "${quest.collected}", "max" to "${quest.max}")), style = p.ui(12).copy(color = p.mutedColor))
                }
            }
            for (step in quest.steps) {
                val state = if (step.claimed) BonusState.CLAIMED else if (step.reached) BonusState.READY else BonusState.LOCKED
                QuestRow(
                    name = lang.t(if (step.at == 1) "quest.tickOne" else "quest.tickN", step.at),
                    stars = step.stars, state = state,
                    status = if (step.reached) null else lang.t("quest.toGo", step.at - quest.ticked),
                    progress = if (step.reached) 1f else quest.ticked.toFloat() / step.at,
                ) { from -> model.collect(Quest.Reward(quest.date, step.at, step.stars), from) }
            }
            QuestRow(
                name = lang.t("quest.bonus"), stars = Quest.BONUS_STARS, state = world.bonus, status = null,
                chest = true,
            ) { from -> model.collectBonus(from) }
        }
    }
}

/** A milestone's row is shaded from the left as far as today's ticks have taken it: with one
 *  of three ticked, a third. The bonus chest has no shading. */
@Composable
private fun QuestRow(
    name: String, stars: Int, state: BonusState, status: String?, progress: Float = 0f, chest: Boolean = false,
    note: String? = null, onCollect: (Offset?) -> Unit,
) {
    val p = LocalPalette.current
    val lang = LocalLang.current
    val shade = p.accentColor.copy(alpha = 0.14f)
    Row(
        Modifier.fillMaxWidth().alpha(if (state == BonusState.CLAIMED) 0.6f else 1f)
            .pixelCard(p, on = state == BonusState.READY)
            .drawBehind { drawRect(shade, size = Size(size.width * progress.coerceIn(0f, 1f), size.height)) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (chest) PixelImage(if (state == BonusState.CLAIMED) Sprites.chestOpen else Sprites.chest, 24.dp, tint = p.accent)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(name, style = p.pixel(14, FontWeight.SemiBold))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(stars) { PixelImage(Sprites.starSmall, 14.dp) }
                Text("+$stars", Modifier.padding(start = 3.dp), style = p.pixel(12).copy(color = p.accentColor))
                if (note != null) Text("· $note", style = p.ui(12).copy(color = p.mutedColor))
            }
        }
        when (state) {
            BonusState.CLAIMED -> Text(lang.t("quest.done"), style = p.ui(12).copy(color = p.mutedColor))
            BonusState.READY -> CollectButton(lang.t("quest.collect"), onCollect = onCollect)
            BonusState.LOCKED -> if (status != null) Text(status, style = p.ui(12).copy(color = p.mutedColor))
        }
    }
}

/** A quest milestone reached: a banner under the header says so, then collects it by itself
 *  — its stars fly to the counter — and goes. Nothing to tap, and nothing stops the next tick. */
@Composable
fun RewardBanner(next: Quest.Reward?, modifier: Modifier = Modifier) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    var shown by remember { mutableStateOf<Quest.Reward?>(null) }
    var starAt by remember { mutableStateOf<Offset?>(null) }
    LaunchedEffect(next) {
        if (next == null) {
            // Collected: it stays a moment so it can be read, then goes.
            delay(BANNER_STAYS_MS)
            shown = null
            return@LaunchedEffect
        }
        shown = next
        delay(BANNER_COLLECTS_MS)
        model.collect(next, starAt)
    }
    AnimatedVisibility(
        shown != null, modifier,
        enter = fadeIn() + scaleIn(initialScale = 0.8f, animationSpec = spring(dampingRatio = 0.5f)),
        exit = fadeOut(),
    ) {
        val reward = shown ?: return@AnimatedVisibility
        val one = reward.at == 1
        val whenText = if (reward.date == world.today) lang.t(if (one) "quest.reachedOne" else "quest.reached", reward.at)
        else lang.t(if (one) "quest.reachedOneOn" else "quest.reachedOn", mapOf("n" to "${reward.at}", "date" to lang.shortDate(reward.date)))
        Row(
            Modifier.padding(horizontal = 20.dp).fillMaxWidth().pixelCard(p, on = true, padding = 12.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(reward.stars) { i ->
                    PixelImage(Sprites.star, 22.dp, if (i == 0) Modifier.onGloballyPositioned { starAt = it.boundsInRoot().center } else Modifier)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(lang.t("quest.complete"), style = p.pixel(15, FontWeight.Bold).copy(color = p.accentColor))
                Text(whenText, style = p.ui(12).copy(color = p.mutedColor))
            }
            Text(lang.t(if (reward.stars == 1) "quest.rewardOne" else "quest.reward", reward.stars), style = p.pixel(13, FontWeight.SemiBold).copy(color = p.accentColor))
        }
    }
}

/** How long a reached milestone shows before it collects itself, and stays after. */
private const val BANNER_COLLECTS_MS = 900L
private const val BANNER_STAYS_MS = 1600L

/** The all-done bonus at the end of today's progress bar: shut and quiet until every task
 *  today is ticked, then shaking with a dot on it until it is tapped for the star, then open.
 *  Tapping it any other time opens the quest, which says what it is for. */
@Composable
fun BonusChest(state: BonusState) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    var centre by remember { mutableStateOf<Offset?>(null) }
    var tilt by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state, model.reduceMotion) {
        tilt = 0f
        if (state != BonusState.READY || model.reduceMotion) return@LaunchedEffect
        // A rattle, then a rest, in held frames: every 1.6 seconds, five tilts.
        while (true) {
            for (t in listOf(0f, -8f, 8f, -6f, 6f, 0f)) { tilt = t; delay(96) }
            delay(1600 - 6 * 96L)
        }
    }
    val label = lang.t(when (state) {
        BonusState.READY -> "quest.bonusReady"
        BonusState.CLAIMED -> "quest.bonusClaimed"
        BonusState.LOCKED -> "quest.bonus"
    })
    Box(
        Modifier
            .onGloballyPositioned { centre = it.boundsInRoot().center }
            .clickable { if (state == BonusState.READY) model.collectBonus(centre) else model.showQuest = true }
            .clearAndSetSemantics { contentDescription = label }
            .padding(4.dp),
    ) {
        PixelImage(
            if (state == BonusState.CLAIMED) Sprites.chestOpen else Sprites.chest, 24.dp,
            Modifier.rotate(tilt).alpha(when (state) { BonusState.LOCKED -> 0.55f; BonusState.CLAIMED -> 0.7f; else -> 1f }),
            tint = if (state == BonusState.LOCKED) p.muted else p.accent,
        )
        if (state == BonusState.READY) {
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-3).dp).size(10.dp)
                    .background(p.bgColor, CircleShape).padding(1.dp).background(p.dangerColor, CircleShape),
            )
        }
    }
}

/** A hidden achievement's egg arriving. Like a reward it stays until it is taken in — no tapping
 *  away, and Back does nothing; nothing says which achievement it was for, and the pet's name
 *  stays ??? until it hatches. */
@Composable
fun GiftPopup(gift: Achievements.Gift) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    BackHandler {}
    // Timed by the frames drawn, as the chest's is, so the pop plays out whatever the clock says.
    var elapsed by remember(gift) { mutableLongStateOf(0L) }
    LaunchedEffect(gift) {
        val start = withFrameMillis { it }
        while (elapsed < 1000) withFrameMillis { elapsed = it - start }
    }
    val e = elapsed / 1000.0
    var at by remember { mutableStateOf<Offset?>(null) }
    Box(
        Modifier.fillMaxSize()
            .background(p.bgColor.copy(alpha = 0.94f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .semantics { contentDescription = lang.t("gift.title") },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Box(Modifier.height(130.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (e < 0.7) for (i in 0 until 8) {
                    Box(Modifier.rotate(i * 45f).offset(y = (-minOf(110.0, 20 + e * 160)).dp).size(6.dp).background(p.accentColor))
                }
                val pop = if (e < 0.12) 0.4f else if (e < 0.25) 1.18f else if (e < 0.4) 0.94f else 1f
                Box(Modifier.scale(pop).onGloballyPositioned { at = it.boundsInRoot().center }) {
                    gift.species?.let { PixelImage(Sprites.sprite(it, Stage.EGG), 96.dp) } ?: EggBox(110.dp)
                }
            }
            // The starter comes in its blind box, which flies to the Pet tab to be opened.
            val starter = gift.id == Game.STARTER_GIFT
            Text(lang.t(if (starter) "starter.giftTitle" else "gift.title"), Modifier.padding(top = 12.dp), style = p.pixel(32, FontWeight.Bold).copy(color = p.accentColor))
            if (starter) {
                Text(lang.t("starter.giftBody"), Modifier.padding(top = 4.dp), style = p.ui(16, FontWeight.Medium).copy(textAlign = TextAlign.Center))
            } else {
                Text(lang.t("gift.body"), style = p.pixel(18, FontWeight.SemiBold))
            }
            Box(
                Modifier.padding(top = 18.dp).background(p.accentColor, RoundedCornerShape(12.dp))
                    .clickable { model.acceptGift(gift.id, at) }
                    .padding(vertical = 13.dp, horizontal = 48.dp),
            ) {
                Text(lang.t(if (starter) "starter.gotIt" else "gift.accept"), style = p.ui(15, FontWeight.SemiBold).copy(color = p.onAccentColor))
            }
        }
    }
}

/** A pet not yet met: its shape in one flat colour — whatever it is drawn in. */
val Sprite.silhouette: Sprite get() = Sprite(w, h, palette.map { "currentColor" }, animations)
