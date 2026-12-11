@file:OptIn(ExperimentalLayoutApi::class)

package io.github.dh4618.hatchery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.dh4618.hatchery.core.Goal
import io.github.dh4618.hatchery.core.Goals
import io.github.dh4618.hatchery.core.isMission
import io.github.dh4618.hatchery.model.CategoryDraft
import io.github.dh4618.hatchery.model.LocalWorld
import io.github.dh4618.hatchery.model.MissionDraft
import io.github.dh4618.hatchery.model.World

// The Plans tab: categories, each holding its missions, repeats and ready-to-add tasks; missions
// with no category on their own; a category's page; and the category form. A category is only
// ever a category: missions sit under one, or under none. The iOS app's PlansPage.swift.

// ---- the list ----

/** Someday first, then each category with what is planned in it, then missions with no
 *  category, then Others, then the achieved ones, folded. */
@Composable
fun PlansList() {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    var menu by remember { mutableStateOf(false) }
    var showAchieved by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 40.dp)) {
        Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(lang.t("missions.title"), Modifier.weight(1f), style = p.display(26, FontWeight.Black))
            Box {
                IconAction(Icons.Filled.Add, lang.t("category.add"), { menu = true }, size = 24.dp, tint = p.inkColor)
                DropdownMenu(menu, { menu = false }, containerColor = p.surfaceColor) {
                    MenuItem(lang.t("missions.new")) { menu = false; model.editingMission = MissionDraft() }
                    MenuItem(lang.t("plans.newCategory")) { menu = false; model.editingCategory = model.newCategory() }
                }
            }
        }
        val open = world.missions.filter { !it.isAchieved }
        val categories = world.categories.filter { !it.isAchieved }
        // Nothing planned at all: the two things there are to make, each in a line.
        if (world.goals.isEmpty() && world.waitingIn(null).isEmpty() && !hasOthers(world)) {
            StartCard(lang.t("missions.new"), lang.t("plans.missionHint"), p.accentColor, Icons.Filled.Flag) { model.editingMission = MissionDraft() }
            StartCard(lang.t("plans.newCategory"), lang.t("plans.categoryHint"), p.goal(0), null) { model.editingCategory = model.newCategory() }
            return@Column
        }
        // Someday shows once something waits in it.
        if (world.waitingIn(null).isNotEmpty()) SomedayCard()
        for (category in categories) CategoryCard(category, open.filter { it.parentId == category.id })
        val known = world.categories.map { it.id }.toSet()
        val loose = open.filter { it.parentId == null || it.parentId !in known }
        if (loose.isNotEmpty()) {
            SectionLabel(lang.t("plans.looseSection"), Modifier.padding(top = 18.dp, bottom = 4.dp))
            for (m in loose) MissionCard(m)
        }
        if (hasOthers(world)) OthersRow(Modifier.padding(top = 10.dp))
        QuietButton(
            lang.t("plans.newCategory"), { model.editingCategory = model.newCategory() },
            Modifier.padding(top = 14.dp).fillMaxWidth(), icon = Icons.Outlined.Add,
        )
        // Achieved missions, and categories achieved before missions existed.
        val achieved = world.achievedGoals
        if (achieved.isNotEmpty()) {
            Row(
                Modifier.padding(top = 14.dp).fillMaxWidth().hairline(p).clickable { showAchieved = !showAchieved }.padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(lang.t("missions.achievedSection", mapOf("n" to "${achieved.size}")), Modifier.weight(1f), style = p.ui(15).copy(color = p.mutedColor))
                Icon(if (showAchieved) Icons.Outlined.ExpandMore else Icons.Outlined.ChevronRight, null, tint = p.mutedColor, modifier = Modifier.size(18.dp))
            }
            if (showAchieved) for (goal in achieved) {
                if (goal.isMission) MissionCard(goal) else AchievedCategoryRow(goal)
            }
        }
    }
}

/** One of the two things to make, on an empty Plans tab: big, with a line saying what it is. */
@Composable
private fun StartCard(title: String, hint: String, color: androidx.compose.ui.graphics.Color, icon: androidx.compose.ui.graphics.vector.ImageVector?, onClick: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.padding(bottom = 12.dp).fillMaxWidth().clip(shape).background(p.bgColor).border(1.dp, p.lineColor, shape)
            .clickable(role = Role.Button, onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            if (icon != null) Icon(icon, null, tint = p.onAccentColor, modifier = Modifier.size(19.dp))
            else Icon(Icons.Outlined.Add, null, tint = p.onAccentColor, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = p.ui(17, FontWeight.SemiBold))
            Text(hint, style = p.ui(13).copy(color = p.mutedColor))
        }
    }
}

/** Whether anything is planned with no category: repeats or Quick add tasks. */
private fun hasOthers(world: World): Boolean =
    world.recurring.any { world.goal(it.goalId) == null && (it.endDate == null || it.endDate!! >= world.today) } ||
        world.presets.any { world.goal(it.goalId) == null }

/** A category: its name, then its missions inside it, then what repeats and what is ready to add,
 *  then a way to start a mission in it. Tapping the head opens its page. */
@Composable
private fun CategoryCard(category: Goal, missions: List<Goal>) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val shape = RoundedCornerShape(14.dp)
    val repeats = world.recurring.filter { it.goalId == category.id && (it.endDate == null || it.endDate!! >= world.today) }
    val ready = world.presets.filter { it.goalId == category.id }
    Column(Modifier.padding(top = 10.dp).fillMaxWidth().clip(shape).background(p.surfaceColor).border(1.dp, p.lineColor, shape)) {
        Row(
            Modifier.fillMaxWidth().clickable { model.missionRoute = category.id }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GoalBadge(category, size = 28.dp)
            Text(category.name, Modifier.weight(1f), style = p.ui(17, FontWeight.SemiBold), maxLines = 2)
            Icon(Icons.Outlined.ChevronRight, null, tint = p.mutedColor, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.padding(horizontal = 10.dp)) {
            for (m in missions) MissionCard(m)
        }
        val muted = p.ui(13).copy(color = p.mutedColor)
        Column(Modifier.padding(horizontal = 14.dp).padding(top = if (missions.isEmpty()) 0.dp else 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (repeats.isNotEmpty()) Text(lang.t("plans.repeatLine", mapOf("names" to repeats.joinToString(", ") { it.name })), style = muted, maxLines = 2)
            if (ready.isNotEmpty()) Text(lang.t("plans.readyLine", mapOf("names" to ready.joinToString(", ") { it.name })), style = muted, maxLines = 2)
            if (missions.isEmpty() && repeats.isEmpty() && ready.isEmpty()) Text(lang.t("plans.nothing"), style = muted)
        }
        Row(
            Modifier.padding(start = 8.dp, top = 4.dp, bottom = 6.dp).clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button) { model.editingMission = MissionDraft(parentId = category.id) }
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(Icons.Outlined.Add, null, tint = p.accentColor, modifier = Modifier.size(16.dp))
            Text(lang.t("plans.addMission"), style = p.ui(14, FontWeight.Medium).copy(color = p.accentColor))
        }
    }
}

/** Others: repeats and ready-to-add tasks with no category, as a plain row. */
@Composable
private fun OthersRow(modifier: Modifier = Modifier) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    Row(
        modifier.fillMaxWidth().hairline(p).clickable { model.missionRoute = Goals.NO_GOAL_ID }.padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(22.dp).background(p.mutedColor, CircleShape))
        Column(Modifier.weight(1f)) {
            Text(lang.t("common.others"), style = p.ui(15, FontWeight.SemiBold))
            Text(lang.t("plans.othersHint"), style = p.ui(12).copy(color = p.mutedColor))
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = p.mutedColor, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun AchievedCategoryRow(goal: Goal) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    Row(
        Modifier.fillMaxWidth().hairline(p).clickable { model.missionRoute = goal.id }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GoalBadge(goal, faded = true)
        Text(goal.name, Modifier.weight(1f), style = p.ui(15).copy(color = p.mutedColor))
        goal.achievedDate?.let { Text(lang.shortDate(it), style = p.mono(11).copy(color = p.mutedColor)) }
        Icon(Icons.Outlined.ChevronRight, null, tint = p.mutedColor, modifier = Modifier.size(18.dp))
    }
}

// ---- a category's page ----

/** One category, or Others when null: its missions, then what repeats in it, what is ready to
 *  add, and everything done in it. */
@Composable
fun CategoryPage(category: Goal?) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    var menu by remember { mutableStateOf(false) }
    BackBar {
        if (category != null) Box {
            Text(
                lang.t("mission.edit"),
                Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { menu = true }.padding(horizontal = 10.dp, vertical = 6.dp),
                style = p.ui(15).copy(color = p.accentColor),
            )
            DropdownMenu(menu, { menu = false }, containerColor = p.surfaceColor) {
                MenuItem(lang.t("category.edit")) { menu = false; model.editingCategory = CategoryDraft.of(category, world.colorSlot(category) ?: 0) }
                MenuItem(lang.t("category.delete"), danger = true) { menu = false; model.deleteGoal(category.id) }
            }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 40.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (category != null) GoalBadge(category, faded = category.isAchieved, size = 40.dp)
            else Box(Modifier.size(40.dp).background(p.mutedColor, CircleShape))
            Text(category?.name ?: lang.t("common.others"), Modifier.weight(1f), style = p.display(26, FontWeight.Black))
        }
        if (category == null) Hint(lang.t("plans.othersHint"), Modifier.padding(top = 8.dp))
        if (category != null && !category.isAchieved) {
            val missions = world.missions.filter { it.parentId == category.id && !it.isAchieved }
            SectionLabel(lang.t("category.missions"), Modifier.padding(top = 20.dp, bottom = 4.dp))
            for (m in missions) MissionCard(m)
            QuietButton(
                lang.t("category.addMission"), { model.editingMission = MissionDraft(parentId = category.id) },
                Modifier.padding(top = 6.dp).fillMaxWidth(), icon = Icons.Outlined.Add,
            )
        }
        GoalDetail(category?.id ?: Goals.NO_GOAL_ID)
    }
}

// ---- the category form ----

/** New category, or changing one: its name, colour and icon. */
@Composable
fun CategoryFormScreen(draft: CategoryDraft) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val name = rememberTextFieldState(draft.name)
    var slot by remember { mutableStateOf(draft.colorSlot) }
    var icon by remember { mutableStateOf(draft.icon) }
    val focus = remember { FocusRequester() }
    val close = { model.editingCategory = null }
    SheetScreen(
        title = lang.t(if (draft.categoryId == null) "plans.newCategory" else "category.edit"),
        onClose = close,
        closeLabel = lang.t("common.cancel"),
        actionLabel = lang.t("common.save"),
        actionEnabled = name.text.isNotBlank(),
        onAction = {
            val id = model.saveCategory(draft.copy(name = name.text.toString(), colorSlot = slot, icon = icon))
            if (id != null) {
                close()
                // A new category opens on its page, ready to fill.
                if (draft.categoryId == null) { model.tab = io.github.dh4618.hatchery.model.AppTab.MISSIONS; model.missionRoute = id }
            }
        },
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Field(lang.t("category.name")) {
                InputBox(name, lang.t("manage.newGoalName"), Modifier.focusRequester(focus))
            }
            Field(lang.t("category.colour")) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (s in 0 until Goals.COLOR_SLOTS) {
                        val on = s == slot
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).border(2.dp, if (on) p.inkColor else p.bgColor, CircleShape).padding(4.dp)
                                .clip(CircleShape).background(p.goal(s)).clickable(role = Role.RadioButton) { slot = s }
                                .semantics { selected = on; contentDescription = lang.t("manage.changeColour") },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (on) Icon(Icons.Outlined.Check, null, tint = p.onAccentColor, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            Field(lang.t("category.icon")) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (row in GoalIcons.all.chunked(6)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (choice in row) {
                                val on = icon == choice.id
                                val shape = RoundedCornerShape(8.dp)
                                Box(
                                    // The same icon again clears it, back to a plain dot.
                                    Modifier.weight(1f).aspectRatio(1f).clip(shape).background(if (on) p.goal(slot) else p.bgColor)
                                        .border(1.dp, if (on) p.goal(slot) else p.lineColor, shape)
                                        .clickable { icon = if (on) null else choice.id }
                                        .semantics { selected = on; contentDescription = lang.t("goalIcon.${choice.id}") },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(choice.vector, null, tint = if (on) p.onAccentColor else p.mutedColor, modifier = Modifier.size(20.dp))
                                }
                            }
                            repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { if (draft.categoryId == null) runCatching { focus.requestFocus() } }
}

// ---- a category made from inside a form ----

/** The "+ New" pill at the end of a form's categories. */
@Composable
fun NewCategoryPill(open: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val lang = LocalLang.current
    Pill(open, onClick) { text ->
        Icon(Icons.Outlined.Add, null, tint = text, modifier = Modifier.size(14.dp))
        Text(lang.t("category.newPill"), style = p.ui(13, FontWeight.Medium).copy(color = text))
    }
}

/** A name and Add, under a form's categories: the category is made at once, with the next
 *  colour, and picked. Its colour and icon can be changed later from its page. */
@Composable
fun NewCategoryField(modifier: Modifier = Modifier, made: (String) -> Unit) {
    val model = LocalModel.current
    val lang = LocalLang.current
    val name = rememberTextFieldState()
    val focus = remember { FocusRequester() }
    val commit = { model.addCategory(name.text.toString())?.let(made); Unit }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        InputBox(name, lang.t("manage.newGoalName"), Modifier.weight(1f).focusRequester(focus), onDone = commit)
        QuietButton(lang.t("category.add"), commit, accentText = true, enabled = name.text.isNotBlank(), icon = Icons.Outlined.Check)
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}
