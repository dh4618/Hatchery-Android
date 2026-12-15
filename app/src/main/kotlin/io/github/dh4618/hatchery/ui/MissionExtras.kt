@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package io.github.dh4618.hatchery.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.dh4618.hatchery.core.MissionChest
import io.github.dh4618.hatchery.core.Missions
import io.github.dh4618.hatchery.core.Sprites
import io.github.dh4618.hatchery.model.LocalWorld

// The don't-forget extras (docs/missions/MISSIONS-PLAN.md in the iOS repository, section 6):
// a finished mission's chest, Plan today, and the pet's note. The iOS app's
// MissionExtras.swift; the rules are the core's (MissionExtras.kt).

/** A mission achieved: a "done" card and its chest, over everything until collected, as a
 *  quest reward is. */
@Composable
fun MissionChestPopup(chest: MissionChest) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    BackHandler {}
    // Timed by the frames drawn, so the pop plays out whatever the clock says.
    var elapsed by remember(chest) { mutableLongStateOf(0L) }
    LaunchedEffect(chest) {
        val start = withFrameMillis { it }
        while (elapsed < 1000) withFrameMillis { elapsed = it - start }
    }
    val e = elapsed / 1000.0
    Box(
        Modifier.fillMaxSize()
            .background(p.bgColor.copy(alpha = 0.88f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .semantics { contentDescription = lang.t("chest.missionTitle") },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Box(Modifier.height(120.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (e < 0.7) for (i in 0 until 8) {
                    Box(Modifier.rotate(i * 45f).offset(y = (-minOf(110.0, 20 + e * 160)).dp).size(6.dp).background(p.accentColor))
                }
                val pop = if (e < 0.12) 0.4f else if (e < 0.25) 1.18f else if (e < 0.4) 0.94f else 1f
                PixelImage(if (e < 0.5) Sprites.chest else Sprites.chestOpen, 84.dp, Modifier.scale(pop), tint = p.accent)
            }
            Text(lang.t("chest.missionTitle"), Modifier.padding(top = 12.dp), style = p.pixel(30, FontWeight.Bold).copy(color = p.accentColor))
            Text(
                lang.t(if (chest.tasks == 1) "chest.missionTasksOne" else "chest.missionTasks", mapOf("name" to chest.name, "n" to "${chest.tasks}")),
                style = p.ui(16, FontWeight.SemiBold).copy(textAlign = TextAlign.Center),
            )
            chest.started?.let {
                Text(lang.t("chest.missionStarted", mapOf("date" to lang.shortDate(it))), Modifier.padding(top = 2.dp), style = p.ui(13).copy(color = p.mutedColor))
            }
            Text(
                if (chest.stars == 1) lang.t("chest.missionStarsOne") else lang.t("chest.missionStars", mapOf("n" to "${chest.stars}")),
                Modifier.padding(top = 6.dp), style = p.pixel(15, FontWeight.SemiBold).copy(color = p.accentColor),
            )
            Box(Modifier.padding(top = 18.dp)) {
                CollectButton(lang.t("quest.collect"), large = true) { from -> model.collect(chest, from) }
            }
        }
    }
}

/** On a mission's page, once everything in it is done and it isn't yet achieved. */
@Composable
fun MissionDoneOffer(missionId: String, modifier: Modifier = Modifier) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.accentSoft).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PixelImage(Sprites.chest, 26.dp, tint = p.accent)
        Text(lang.t("mission.allDone"), Modifier.weight(1f), style = p.ui(13))
        FilledButton(lang.t("mission.achieve"), { model.achieve(missionId) })
    }
}

/** Plan today: what is missed, due soon or waiting long, in Up next's order, the urgent ones
 *  ticked to start with. "Add to today" plans the ticked ones; "Not today" closes it. */
@Composable
fun PlanDaySheet() {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val plan = world.planToday
    var picked by remember { mutableStateOf<Set<String>?>(null) }
    val chosen = picked ?: plan.preticked
    val close = { model.showPlanDay = false }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = p.surfaceColor) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text(lang.headline(world.today), style = p.ui(13).copy(color = p.mutedColor))
            Text(lang.t("planDay.title"), Modifier.padding(top = 2.dp), style = p.display(24))
            Text(lang.t("planDay.hint"), Modifier.padding(top = 4.dp), style = p.ui(13).copy(color = p.mutedColor))
            Column(Modifier.padding(top = 10.dp).heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                for (item in plan.items) {
                    val on = item.id in chosen
                    Row(
                        Modifier.fillMaxWidth().hairline(p).clickable { picked = if (on) chosen - item.id else chosen + item.id }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CheckCircle(on)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.name, style = p.ui(15, FontWeight.Medium))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                                world.goal(item.missionId)?.let { MissionTag(it) }
                                item.deadline?.let { DeadlineText(it) }
                                val missed = item.missedOn
                                if (missed != null) {
                                    Text(lang.t("waiting.missed", mapOf("date" to lang.shortDate(missed))), style = p.ui(11, FontWeight.SemiBold).copy(color = p.accentColor))
                                } else {
                                    Missions.waited(item.addedOn, world.today)?.let {
                                        Text(lang.t("waiting.weeks", mapOf("n" to "${maxOf(1, it / 7)}")), style = p.ui(11).copy(color = p.mutedColor))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                QuietButton(lang.t("planDay.notToday"), close)
                FilledButton(
                    lang.t("planDay.add", mapOf("n" to "${chosen.size}")),
                    { model.planAll(plan.items.filter { it.id in chosen }) },
                    Modifier.weight(1f), enabled = chosen.isNotEmpty(), size = 15,
                )
            }
        }
    }
}

/** The pet's note, under the room: the most urgent task with no day, once a day. "+ Today"
 *  plans it; "Later" puts the note away until tomorrow. */
@Composable
fun PetNote(modifier: Modifier = Modifier) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    if (model.noteLaterDay == world.today) return
    val (species, stage) = world.rememberingPet ?: return
    val item = world.upNext.firstOrNull() ?: return
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surfaceColor).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PixelImage(Sprites.sprite(species, stage), 40.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(lang.t("note.title", mapOf("pet" to world.creatureName(species, lang))), style = p.pixel(13, FontWeight.SemiBold).copy(color = p.mutedColor))
            Text(item.name, style = p.ui(16, FontWeight.SemiBold))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                world.goal(item.missionId)?.let { MissionTag(it) }
                item.deadline?.let { DeadlineText(it) }
            }
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledButton(lang.t("upNext.today"), { model.plan(item, world.today) })
                QuietButton(lang.t("note.later"), { model.noteLater() })
            }
        }
    }
}
