@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package io.github.dh4618.hatchery.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.dh4618.hatchery.core.DateKey
import io.github.dh4618.hatchery.core.Dates
import io.github.dh4618.hatchery.core.DeadlineMark
import io.github.dh4618.hatchery.core.Goal
import io.github.dh4618.hatchery.core.Goals
import io.github.dh4618.hatchery.core.isMission
import io.github.dh4618.hatchery.core.Missions
import io.github.dh4618.hatchery.core.OneOffTask
import io.github.dh4618.hatchery.core.Pace
import io.github.dh4618.hatchery.core.Waiting
import io.github.dh4618.hatchery.core.soonestDue
import io.github.dh4618.hatchery.model.LocalWorld
import io.github.dh4618.hatchery.model.MissionDraft
import io.github.dh4618.hatchery.model.SOMEDAY

// The Missions tab, a mission's page, Someday, the plan sheet and the mission form, and the
// pieces they share with the Day page: how a deadline reads, a mission's tag, a waiting task's
// row. The iOS app's MissionParts.swift and MissionsPage.swift; the rules behind them are the
// core's (Missions.kt).

// ---- shared pieces ----

/** "due in 3 days" in colour within a week, "due today", "overdue since Wed"; further off,
 *  plainly "due 11 Dec". */
@Composable
fun DeadlineText(deadline: DateKey) {
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val (text, hot) = deadlineWords(deadline, world.today, lang)
    Text(text, style = p.ui(11, if (hot) FontWeight.SemiBold else FontWeight.Normal).copy(color = if (hot) p.accentColor else p.mutedColor))
}

fun deadlineWords(deadline: DateKey, today: DateKey, lang: Lang): Pair<String, Boolean> = when (val m = Missions.mark(deadline, today)) {
    is DeadlineMark.Later -> lang.t("mark.due", mapOf("date" to lang.shortDate(m.date))) to false
    is DeadlineMark.Soon -> (if (m.days == 1) lang.t("mark.dueTomorrow") else lang.t("mark.dueIn", mapOf("n" to "${m.days}"))) to true
    DeadlineMark.Today -> lang.t("mark.dueToday") to true
    is DeadlineMark.Overdue -> lang.t("mark.overdue", mapOf("date" to lang.shortDate(Dates.addDays(m.date, 1)))) to true
}

/** A mission's flag and name, in its category's colour. */
@Composable
fun MissionTag(mission: Goal) {
    val world = LocalWorld.current
    val p = LocalPalette.current
    val color = p.goal(world.colorSlot(world.categoryOf(mission.id)))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Icon(Icons.Outlined.Flag, null, tint = color, modifier = Modifier.size(11.dp))
        Text(mission.name, style = p.ui(11).copy(color = color), maxLines = 1)
    }
}

/** Someday's moon and name, where a mission's tag would be. */
@Composable
private fun SomedayTag() {
    val p = LocalPalette.current
    val lang = LocalLang.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Icon(Icons.Outlined.Bedtime, null, tint = p.mutedColor, modifier = Modifier.size(11.dp))
        Text(lang.t("someday.title"), style = p.ui(11).copy(color = p.mutedColor))
    }
}

/** A small rounded label: "15 days left", "2 planned". */
@Composable
fun Badge(text: String, hot: Boolean = false) {
    val p = LocalPalette.current
    Text(
        text,
        Modifier.background(if (hot) p.accentSoft else p.surfaceColor, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
        style = p.ui(11, if (hot) FontWeight.SemiBold else FontWeight.Medium).copy(color = if (hot) p.accentColor else p.mutedColor),
        maxLines = 1,
    )
}

/** A thin bar of how much is done. */
@Composable
fun ProgressBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Box(modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(p.lineColor)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(6.dp).clip(CircleShape).background(color))
    }
}

private fun fraction(progress: Pair<Int, Int>): Float = if (progress.second == 0) 0f else progress.first.toFloat() / progress.second

/** "3 weeks waiting", or "missed Tue" for one whose day passed. */
@Composable
private fun WaitedText(item: Waiting, hotMissed: Boolean) {
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val missed = item.missedOn
    if (missed != null) {
        Text(
            lang.t("waiting.missed", mapOf("date" to lang.shortDate(missed))),
            style = p.ui(11, if (hotMissed) FontWeight.SemiBold else FontWeight.Normal).copy(color = if (hotMissed) p.accentColor else p.mutedColor),
        )
    } else {
        Missions.waited(item.addedOn, world.today)?.let { waited ->
            Text(lang.t("waiting.weeks", mapOf("n" to "${maxOf(1, waited / 7)}")), style = p.ui(11).copy(color = p.mutedColor))
        }
    }
}

/** A round icon, filled: a mission's flag in its colour, Someday's moon. */
@Composable
private fun RoundIcon(icon: ImageVector, background: Color, tint: Color, size: Dp, iconSize: Dp) {
    Box(Modifier.size(size).background(background, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** A task waiting on a list with no day: tick it to do it now, or plan it for a day. */
@Composable
fun WaitingRow(item: Waiting, showMission: Boolean = true) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    var menu by remember { mutableStateOf(false) }
    var missionMenu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().hairline(p).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { model.tickFromList(item) }.padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CheckCircle(false)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.name, style = p.ui(15, FontWeight.Medium).copy(color = p.inkColor))
                val mission = if (showMission) world.goal(item.missionId) else null
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    mission?.let { MissionTag(it) }
                    item.deadline?.let { DeadlineText(it) }
                    WaitedText(item, hotMissed = true)
                }
            }
        }
        IconAction(Icons.Outlined.Event, lang.t("plan.title"), { model.planning = item }, size = 20.dp,
            tint = if (item.missedOn != null) p.accentColor else p.mutedColor)
        Box {
            IconAction(Icons.Outlined.MoreVert, lang.t("common.more"), { menu = true })
            DropdownMenu(menu, { menu = false }, containerColor = p.surfaceColor) {
                MenuItem(lang.t("plan.title")) { menu = false; model.planning = item }
                missionMenuLabel(item.missionId)?.let { MenuItem(it) { menu = false; missionMenu = true } }
                val undated = world.undated.firstOrNull { it.id == item.id }
                if (undated != null) {
                    MenuItem(lang.t("common.edit")) { menu = false; model.openEdit(undated) }
                    MenuItem(lang.t("common.delete"), danger = true) { menu = false; model.deleteUndated(undated.id) }
                } else {
                    MenuItem(lang.t("common.delete"), danger = true) { menu = false; model.deleteTask(item.id) }
                }
            }
            MissionMenu(missionMenu, item.missionId, { missionMenu = false }) { missionMenu = false; model.setMission(item.id, it) }
        }
    }
}

/** Which mission a one-off task is in, as a menu: none, or any mission still open (and the
 *  one it is in, even achieved). Picking moves it at once. */
@Composable
fun MissionMenu(expanded: Boolean, current: String?, onDismiss: () -> Unit, pick: (String?) -> Unit) {
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    DropdownMenu(expanded, onDismiss, containerColor = p.surfaceColor) {
        PickItem(lang.t("task.outOfMission"), current == null, { pick(null) }) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(p.mutedColor))
        }
        for (m in world.missions.filter { !it.isAchieved || it.id == current }) {
            val category = world.categoryOf(m.id)
            PickItem(m.name, m.id == current, { pick(m.id) }) {
                Icon(Icons.Filled.Flag, null, tint = category?.let { p.goal(world.colorSlot(it)) } ?: p.mutedColor, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/** The task menu's line for MissionMenu, or null when there is no mission to move it to. */
@Composable
fun missionMenuLabel(current: String?): String? {
    val world = LocalWorld.current
    val lang = LocalLang.current
    return when {
        current != null -> lang.t("task.changeMission")
        world.missions.any { !it.isAchieved } -> lang.t("task.addToMission")
        else -> null
    }
}

@Composable
private fun PickItem(text: String, on: Boolean, onClick: () -> Unit, mark: @Composable () -> Unit) {
    val p = LocalPalette.current
    DropdownMenuItem(
        text = { Text(text, style = p.ui(15, if (on) FontWeight.SemiBold else FontWeight.Normal).copy(color = if (on) p.accentColor else p.inkColor), maxLines = 1) },
        onClick = onClick,
        leadingIcon = { Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) { mark() } },
        trailingIcon = if (on) ({ Icon(Icons.Outlined.Check, null, tint = p.accentColor, modifier = Modifier.size(16.dp)) }) else null,
    )
}

/** A date that matters, as a small label: in the accent when it is close or gone, else quiet
 *  on the page's colour, so it still stands out on Up next's grey. */
@Composable
fun DateChip(text: String, hot: Boolean) {
    val p = LocalPalette.current
    Text(
        text,
        Modifier.background(if (hot) p.accentSoft else p.bgColor, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
        style = p.ui(11, FontWeight.SemiBold).copy(color = if (hot) p.accentColor else p.inkColor),
        maxLines = 1,
    )
}

/** A row of Up next, on today's page: tick it to do it now, or put it on today. */
@Composable
fun UpNextRow(item: Waiting) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    Row(Modifier.fillMaxWidth().hairline(p).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { model.tickFromList(item) }.padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CheckCircle(false)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.name, style = p.ui(15, FontWeight.Medium).copy(color = p.inkColor))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    val mission = world.goal(item.missionId)
                    if (mission != null) MissionTag(mission) else SomedayTag()
                    // When it is due, and a day it missed, stand out as labels: they are why it
                    // is up next.
                    item.deadline?.let { val (text, hot) = deadlineWords(it, world.today, lang); DateChip(text, hot) }
                    val missed = item.missedOn
                    if (missed != null) DateChip(lang.t("waiting.missed", mapOf("date" to lang.shortDate(missed))), hot = true)
                    else WaitedText(item, hotMissed = false)
                }
            }
        }
        Text(
            lang.t("upNext.today"),
            Modifier.padding(start = 8.dp).clip(CircleShape).background(p.bgColor).border(1.5.dp, p.accentColor, CircleShape)
                .clickable(role = Role.Button) { model.plan(item, world.today) }.padding(horizontal = 11.dp, vertical = 5.dp),
            style = p.ui(13, FontWeight.SemiBold).copy(color = p.accentColor),
        )
    }
}

/** Up next on today's page: the few waiting tasks with the closest deadlines. */
@Composable
fun UpNextShelf(modifier: Modifier = Modifier) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val items = world.upNext
    if (items.isEmpty()) return
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surfaceColor).padding(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(lang.t("upNext.title"), Modifier.weight(1f))
            Text(
                lang.t("upNext.all"),
                Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button) { model.tab = io.github.dh4618.hatchery.model.AppTab.MISSIONS }
                    .padding(4.dp),
                style = p.ui(13, FontWeight.Medium).copy(color = p.accentColor),
            )
        }
        for (item in items) UpNextRow(item)
    }
}

// ---- the plan sheet ----

/** When will you do it? Today, tomorrow, next week, a day you pick, or no day. */
@Composable
fun PlanSheet(item: Waiting) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val today = world.today
    val tomorrow = Dates.addDays(today, 1)
    // Next Monday, or a week on when today is Sunday's eve of it.
    val weekday = Dates.weekday(today)
    val nextWeek = Dates.addDays(today, if (weekday == 0) 1 else 8 - weekday)
    var picking by remember { mutableStateOf(false) }
    val close = { model.planning = null }
    val plan = { date: DateKey -> model.plan(item, date); close() }
    val listName = world.goal(item.missionId)?.name ?: lang.t("someday.title")
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = p.surfaceColor) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text(lang.t("plan.title"), style = p.ui(13).copy(color = p.mutedColor))
            Text(item.name, Modifier.padding(top = 2.dp), style = p.display(22))
            item.deadline?.let { deadline ->
                val left = Missions.days(today, deadline)
                Text(
                    lang.t("plan.due", mapOf(
                        "date" to lang.shortDate(deadline),
                        "left" to if (left >= 0) lang.t("mission.daysLeft", mapOf("n" to "$left")) else lang.t("mission.paceLate"),
                    )),
                    Modifier.padding(top = 4.dp),
                    style = p.ui(13, FontWeight.SemiBold).copy(color = p.accentColor),
                )
            }
            Column(Modifier.padding(top = 12.dp)) {
                PlanOption(lang.t("plan.today"), lang.shortDate(today), on = true, late = item.deadline?.let { today > it } ?: false) { plan(today) }
                PlanOption(lang.t("plan.tomorrow"), lang.shortDate(tomorrow), late = item.deadline?.let { tomorrow > it } ?: false) { plan(tomorrow) }
                PlanOption(lang.t("plan.nextWeek"), lang.shortDate(nextWeek), late = item.deadline?.let { nextWeek > it } ?: false) { plan(nextWeek) }
                PlanOption(lang.t("plan.pick"), if (item.deadline != null) lang.t("plan.lateHint") else "›") { picking = !picking }
                // The calendar opens right here, as in a form; the day tapped is the plan.
                if (picking) InlineCalendar(null, today, Modifier.padding(vertical = 8.dp)) { plan(it) }
                if (item.storedOn != null) {
                    PlanOption(lang.t("plan.noDay"), lang.t("plan.keepIn", mapOf("name" to listName))) { model.unplan(item.id); close() }
                }
            }
        }
    }
}

@Composable
private fun PlanOption(label: String, detail: String, on: Boolean = false, late: Boolean = false, onClick: () -> Unit) {
    val p = LocalPalette.current
    val lang = LocalLang.current
    Row(
        Modifier.fillMaxWidth().hairline(p).clickable(role = Role.Button, onClick = onClick).padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = p.ui(16, if (on) FontWeight.SemiBold else FontWeight.Normal).copy(color = if (on) p.accentColor else p.inkColor))
        Text(if (late) lang.t("plan.late") else detail, style = p.ui(14).copy(color = if (late || on) p.accentColor else p.mutedColor))
    }
}

// ---- the Missions tab ----

/** The Plans tab (PlansList, in Plans.kt). A mission, a category, Others or Someday opens in
 *  place of the list. */
@Composable
fun MissionsPage() {
    val model = LocalModel.current
    val world = LocalWorld.current
    val route = model.missionRoute
    // A mission deleted from another phone: back to the list.
    LaunchedEffect(route, world) {
        if (route != null && route != SOMEDAY && route != Goals.NO_GOAL_ID && world.goal(route) == null) model.missionRoute = null
    }
    if (route != null) BackHandler { model.missionRoute = null }
    TabScaffold {
        when {
            route == null -> PlansList()
            route == SOMEDAY -> SomedayPage()
            route == Goals.NO_GOAL_ID -> CategoryPage(null)
            else -> world.goal(route)?.let { if (it.isMission) MissionPage(it) else CategoryPage(it) }
        }
    }
}

@Composable
fun SomedayCard() {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val items = world.waitingIn(null)
    val oldest = items.mapNotNull { Missions.waited(it.addedOn, world.today) }.maxOrNull()
    Column(
        Modifier.padding(bottom = 6.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surfaceColor)
            .clickable { model.missionRoute = SOMEDAY }.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RoundIcon(Icons.Outlined.Bedtime, p.bgColor, p.mutedColor, 28.dp, 15.dp)
            Text(lang.t("someday.title"), Modifier.weight(1f), style = p.ui(16, FontWeight.SemiBold))
            Text("${items.size}", style = p.ui(13, FontWeight.Medium).copy(color = p.mutedColor))
        }
        Text(lang.t("someday.hint"), style = p.ui(13).copy(color = p.mutedColor))
        if (oldest != null) Badge(lang.t("someday.oldest", mapOf("n" to "${maxOf(1, oldest / 7)}")), hot = true)
    }
}

/** A mission on the Plans tab and a category's page: done of all, a bar, and what to notice. */
@Composable
fun MissionCard(mission: Goal) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val progress = world.progress(mission.id)
    val color = p.goal(world.colorSlot(world.categoryOf(mission.id)))
    val items = world.waitingIn(mission.id)
    val planned = world.plannedTasks(mission.id).size
    val missed = items.count { it.missedOn != null }
    val quiet = !mission.isAchieved && Missions.isQuiet(mission.id, world.log, world.undated)
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.padding(vertical = 4.dp).fillMaxWidth().clip(shape).background(p.bgColor).border(1.dp, p.lineColor, shape)
            .clickable { model.missionRoute = mission.id }.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RoundIcon(Icons.Filled.Flag, color, p.bgColor, 28.dp, 14.dp)
            Text(mission.name, Modifier.weight(1f), style = p.ui(16, FontWeight.SemiBold), maxLines = 2)
            if (progress.second > 0) Text("${progress.first}/${progress.second}", style = p.mono(13).copy(color = p.mutedColor))
        }
        // With nothing in it yet, a count and a bar would claim progress there is none of.
        if (progress.second > 0) ProgressBar(fraction(progress), color)
        else Text(lang.t("mission.noTasks"), style = p.ui(13).copy(color = p.mutedColor))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val achieved = mission.achievedDate
            val deadline = mission.deadline
            if (achieved != null) {
                Badge(lang.t("goal.achievedOn", mapOf("date" to lang.shortDate(achieved))))
            } else if (deadline != null) {
                val left = Missions.days(world.today, deadline)
                Badge(if (left < 0) lang.t("mission.paceLate") else lang.t("mission.daysLeft", mapOf("n" to "$left")), hot = left <= Missions.MARK_DAYS)
            }
            Missions.soonestDue(mission.id, world.log, world.undated, world.goals)?.let { (n, d) ->
                Badge(dueText(n, d, world.today, lang), hot = true)
            }
            if (planned > 0) Badge(lang.t("mission.planned", mapOf("n" to "$planned")))
            if (missed > 0) Badge(lang.t("mission.missed", mapOf("n" to "$missed")), hot = true)
            if (quiet) {
                val since = world.lastTicked[mission.id]?.let { Missions.days(it, world.today) } ?: Missions.QUIET_AFTER
                Badge(lang.t("mission.quiet", mapOf("n" to "$since")), hot = true)
            }
        }
        // Nothing in it yet: its first task, a tap from the list.
        if (!mission.isAchieved && progress.second == 0 && items.isEmpty() && planned == 0) {
            Row(
                Modifier.fillMaxWidth().hairlineAbove(p).clickable(role = Role.Button) { model.openAddTask(goalId = mission.id, noDay = true) }.padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Filled.Add, null, tint = p.accentColor, modifier = Modifier.size(16.dp))
                Text(lang.t("plans.addTask"), style = p.ui(14, FontWeight.Medium).copy(color = p.accentColor))
            }
        }
    }
}

private fun Modifier.hairlineAbove(p: Palette): Modifier = drawBehind {
    drawRect(p.lineColor, size = androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx()))
}

/** "2 due in 4 days", "1 due today", "1 overdue". */
private fun dueText(n: Int, deadline: DateKey, today: DateKey, lang: Lang): String {
    val d = Missions.days(today, deadline)
    return when {
        d < 0 -> lang.t("mission.dueSoonOverdue", mapOf("n" to "$n"))
        d == 0 -> lang.t("mission.dueSoonToday", mapOf("n" to "$n"))
        d == 1 -> lang.t("mission.dueSoonTomorrow", mapOf("n" to "$n"))
        else -> lang.t("mission.dueSoonIn", mapOf("n" to "$n", "d" to "$d"))
    }
}

/** The bar over a mission's page and Someday: back to the list, and the page's own action. */
@Composable
fun BackBar(action: (@Composable () -> Unit)? = null) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { model.missionRoute = null }.padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, tint = p.accentColor, modifier = Modifier.size(20.dp))
            Text(lang.t("missions.title"), style = p.ui(15).copy(color = p.accentColor))
        }
        Spacer(Modifier.weight(1f))
        action?.invoke()
    }
}

/** One mission: its deadline and pace, what is planned, what is waiting, what is done. */
@Composable
private fun MissionPage(mission: Goal) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    var menu by remember { mutableStateOf(false) }
    var showDone by remember { mutableStateOf(false) }
    val progress = world.progress(mission.id)
    val category = world.categoryOf(mission.id)
    val color = p.goal(world.colorSlot(category))
    val planned = world.plannedTasks(mission.id)
    val waiting = world.waitingIn(mission.id)
    val done = world.doneTasks(mission.id)
    BackBar {
        Box {
            Text(
                lang.t("mission.edit"),
                Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { menu = true }.padding(horizontal = 10.dp, vertical = 6.dp),
                style = p.ui(15).copy(color = p.accentColor),
            )
            DropdownMenu(menu, { menu = false }, containerColor = p.surfaceColor) {
                MenuItem(lang.t("mission.edit")) { menu = false; model.editingMission = MissionDraft.of(mission) }
                if (mission.isAchieved) MenuItem(lang.t("goal.reopen")) { menu = false; model.reopen(mission.id) }
                else MenuItem(lang.t("mission.achieve")) { menu = false; model.achieve(mission.id) }
                MenuItem(lang.t("mission.delete"), danger = true) { menu = false; model.deleteMission(mission.id) { model.missionRoute = null } }
            }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 40.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RoundIcon(Icons.Filled.Flag, color, p.bgColor, 40.dp, 19.dp)
            Text(mission.name, style = p.display(26, FontWeight.Black))
        }
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            if (category != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    GoalMark(category.icon, color, size = 12.dp, dot = 6.dp)
                    Text(category.name, style = p.ui(13).copy(color = color))
                }
            }
            mission.deadline?.let { deadline ->
                Text(lang.t("mission.deadline", mapOf("date" to lang.shortDate(deadline))), style = p.ui(13).copy(color = p.mutedColor))
                if (!mission.isAchieved) {
                    val left = Missions.days(world.today, deadline)
                    Badge(if (left < 0) lang.t("mission.paceLate") else lang.t("mission.daysLeft", mapOf("n" to "$left")), hot = left <= Missions.MARK_DAYS)
                }
            }
        }
        Row(Modifier.padding(top = 14.dp)) {
            Text(
                if (progress.second > 0) lang.t("mission.progress", mapOf("done" to "${progress.first}", "total" to "${progress.second}")) else lang.t("mission.noTasks"),
                Modifier.weight(1f), style = p.ui(13).copy(color = p.mutedColor),
            )
            val deadline = mission.deadline
            if (deadline != null && !mission.isAchieved) {
                Missions.pace(progress.second - progress.first, deadline, world.today)?.let { Text(paceText(it, lang), style = p.ui(13).copy(color = p.mutedColor)) }
            }
        }
        if (progress.second > 0) ProgressBar(fraction(progress), color, Modifier.padding(top = 6.dp))
        if (!mission.isAchieved && progress.second > 0 && progress.first == progress.second) {
            MissionDoneOffer(mission.id, Modifier.padding(top = 14.dp))
        }

        if (planned.isNotEmpty()) {
            SectionLabel(lang.t("mission.plannedSection"), Modifier.padding(top = 20.dp, bottom = 4.dp))
            for ((task, date) in planned) PlannedRow(task, date, mission.id)
        }

        val blank = !mission.isAchieved && planned.isEmpty() && waiting.isEmpty() && done.isEmpty()
        SectionLabel(lang.t("mission.todoSection"), Modifier.padding(top = 20.dp, bottom = 4.dp))
        if (blank) {
            // A new mission: its empty list is the way to its first task.
            val shape = RoundedCornerShape(14.dp)
            Box(
                Modifier.padding(top = 4.dp).fillMaxWidth().clip(shape).border(1.dp, p.lineColor, shape).padding(vertical = 22.dp),
                contentAlignment = Alignment.Center,
            ) {
                FilledButton(lang.t("mission.firstTask"), { model.openAddTask(goalId = mission.id, noDay = true) }, size = 15)
            }
        } else if (waiting.isEmpty()) Hint(lang.t("mission.todoEmpty"), Modifier.padding(vertical = 8.dp))
        for (item in waiting) WaitingRow(item, showMission = false)

        if (done.isNotEmpty()) {
            Row(Modifier.padding(top = 20.dp, bottom = 4.dp).fillMaxWidth().clickable { showDone = !showDone }, verticalAlignment = Alignment.CenterVertically) {
                SectionLabel(lang.t("mission.doneSection", mapOf("n" to "${done.size}")), Modifier.weight(1f))
                Text(lang.t(if (showDone) "mission.hide" else "mission.show"), style = p.ui(13).copy(color = p.mutedColor))
            }
            if (showDone) for ((task, date) in done) {
                Row(
                    Modifier.fillMaxWidth().hairline(p).padding(horizontal = 4.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CheckCircle(true, Modifier.clickable { model.toggle(task.id, date) })
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(task.name, style = p.ui(15, FontWeight.Medium).copy(color = p.mutedColor, textDecoration = TextDecoration.LineThrough))
                        Text(if (date == world.today) lang.t("common.today") else lang.shortDate(date), style = p.ui(11).copy(color = p.mutedColor))
                    }
                }
            }
        }

        if (!mission.isAchieved && !blank) {
            QuietButton(lang.t("mission.addTask"), { model.openAddTask(goalId = mission.id, noDay = true) }, Modifier.padding(top = 20.dp).fillMaxWidth(), icon = Icons.Filled.Add)
        }
    }
}

private fun paceText(pace: Pace, lang: Lang): String = when (pace) {
    is Pace.EveryDays -> if (pace.days == 1) lang.t("mission.paceEveryDay") else lang.t("mission.paceEvery", mapOf("n" to "${pace.days}"))
    is Pace.PerDay -> lang.t("mission.pacePerDay", mapOf("n" to "${pace.tasks}"))
    Pace.Late -> lang.t("mission.paceLate")
}

/** A mission's task planned for a day, today or later. */
@Composable
private fun PlannedRow(task: OneOffTask, date: DateKey, missionId: String) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val deadline = world.deadline(task.deadline, missionId)
    Row(Modifier.fillMaxWidth().hairline(p).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { model.toggle(task.id, date) }.padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CheckCircle(false)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(task.name, style = p.ui(15, FontWeight.Medium).copy(color = p.inkColor))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    Badge(if (date == world.today) lang.t("common.today") else lang.shortDate(date), hot = date == world.today)
                    deadline?.let { DeadlineText(it) }
                }
            }
        }
        IconAction(Icons.Outlined.Event, lang.t("plan.title"), {
            model.planning = Waiting(task.id, task.name, task.goalId, missionId, deadline, task.addedOn, null, date)
        }, size = 20.dp)
        // Where the rows below have their menu, so the calendars line up.
        Spacer(Modifier.size(36.dp))
    }
}

/** Someday: loose tasks with no mission and no day. */
@Composable
private fun SomedayPage() {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    BackBar()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 40.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RoundIcon(Icons.Outlined.Bedtime, p.surfaceColor, p.mutedColor, 40.dp, 19.dp)
            Text(lang.t("someday.title"), style = p.display(26, FontWeight.Black))
        }
        Hint(lang.t("someday.hint"), Modifier.padding(top = 8.dp, bottom = 10.dp))
        val items = world.waitingIn(null)
        if (items.isEmpty()) EmptyNote(lang.t("someday.empty"), Modifier.padding(top = 12.dp))
        for (item in items) WaitingRow(item)
        QuietButton(lang.t("mission.addTask"), { model.openAddTask(goalId = null, noDay = true) }, Modifier.padding(top = 20.dp).fillMaxWidth(), icon = Icons.Filled.Add)
    }
}

// ---- the mission form ----

/** New mission, or changing one: its name, category and deadline. */
@Composable
fun MissionFormScreen(draft: MissionDraft) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val name = rememberTextFieldState(draft.name)
    var parentId by remember { mutableStateOf(draft.parentId) }
    var deadline by remember { mutableStateOf(draft.deadline) }
    var adding by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val close = { model.editingMission = null }
    SheetScreen(
        title = lang.t(if (draft.missionId == null) "missions.new" else "mission.edit"),
        onClose = close,
        closeLabel = lang.t("common.cancel"),
        actionLabel = lang.t("common.save"),
        actionEnabled = name.text.isNotBlank(),
        onAction = { if (model.saveMission(draft.copy(name = name.text.toString(), parentId = parentId, deadline = deadline))) close() },
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Field(lang.t("missions.name")) {
                InputBox(name, lang.t("missions.namePlaceholder"), Modifier.focusRequester(focus))
            }
            Field(lang.t("mission.category")) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(parentId == null, { parentId = null }) { text ->
                        Text(lang.t("common.others"), style = p.ui(13, FontWeight.Medium).copy(color = text))
                    }
                    for (category in world.categories.filter { !it.isAchieved || parentId == it.id }) {
                        val picked = parentId == category.id
                        Pill(picked, { parentId = category.id }) { text ->
                            GoalMark(category.icon, if (picked) p.bgColor else p.goal(world.colorSlot(category)), size = 13.dp, dot = 6.dp)
                            Text(category.name, style = p.ui(13, FontWeight.Medium).copy(color = text), maxLines = 1)
                        }
                    }
                    NewCategoryPill(adding) { adding = !adding }
                }
                if (adding) NewCategoryField(Modifier.padding(top = 8.dp)) { id ->
                    adding = false
                    parentId = id
                }
            }
            Field(lang.t("mission.deadlineLabel")) {
                DateSegments(
                    deadline ?: "", { deadline = it.ifEmpty { null } }, lang.t("task.setDeadline"),
                    { Dates.addDays(world.today, 14) }, noneLabel = lang.t("mission.none"),
                )
            }
        }
    }
    LaunchedEffect(Unit) { if (draft.missionId == null) runCatching { focus.requestFocus() } }
}
