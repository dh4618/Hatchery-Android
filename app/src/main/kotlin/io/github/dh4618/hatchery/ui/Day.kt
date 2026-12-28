@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package io.github.dh4618.hatchery.ui

import io.github.dh4618.hatchery.core.starterEgg
import androidx.compose.ui.semantics.Role
import io.github.dh4618.hatchery.model.AppTab
import io.github.dh4618.hatchery.core.Stage
import io.github.dh4618.hatchery.core.Game
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.SubdirectoryArrowRight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.dh4618.hatchery.core.isMission
import io.github.dh4618.hatchery.core.BonusState
import io.github.dh4618.hatchery.core.DateKey
import io.github.dh4618.hatchery.core.Dates
import io.github.dh4618.hatchery.core.DayView
import io.github.dh4618.hatchery.core.GoalFilter
import io.github.dh4618.hatchery.core.Goals
import io.github.dh4618.hatchery.core.Missions
import io.github.dh4618.hatchery.core.Waiting
import io.github.dh4618.hatchery.core.Sprites
import io.github.dh4618.hatchery.core.Streak
import io.github.dh4618.hatchery.core.TaskInstance
import io.github.dh4618.hatchery.model.LocalWorld

/** The Day tab: the goal filters, the date and the week strip, then the day's progress, the
 *  streak and the tasks.
 *
 *  Which day is open and which goal it is filtered to live in the app model, so they are as
 *  you left them when you come back from another tab. */
@Composable
fun DayPage() {
    val model = LocalModel.current
    val world = LocalWorld.current
    val lang = LocalLang.current
    val date = model.selectedDate
    val view = world.dayView(date, model.goalFilter, model.holding)
    val filterName = when (val f = model.goalFilter) {
        null -> null
        GoalFilter.NoGoal -> lang.t("common.others")
        is GoalFilter.OfGoal -> world.goal(f.id)?.name
    }
    TabScaffold(cheer = view.isFinished) {
        Box(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 96.dp)) {
                // Filtering starts to mean something with two categories to choose between.
                if (world.categories.count { !it.isAchieved } >= 2 || model.goalFilter != null) GoalPills(view)
                Column(Modifier.padding(horizontal = 20.dp)) {
                    DateRow(date)
                    WeekStrip(date)
                    // The chest is today's only: the bonus is for finishing today, gone at midnight.
                    ProgressSummary(view.done, view.tasks.size, filterName, Modifier.padding(top = 14.dp),
                        bonus = if (date == world.today) world.bonus else null)
                    if (date == world.today && world.streak.current > 0) StreakLine(world.streak, Modifier.padding(top = 10.dp))
                    DayBody(view, date)
                }
            }
            AddButton(Modifier.align(Alignment.BottomEnd))
        }
    }
}

/** Only goals with something on this day, so a pile of long-term projects doesn't crowd the
 *  row. The one filtered to stays even at zero, or there'd be no way to switch it off. */
@Composable
private fun GoalPills(view: DayView) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp).padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (goal in world.categories) {
            if (view.perGoal[goal.id] == null && model.goalFilter != GoalFilter.OfGoal(goal.id)) continue
            FilterPill(GoalFilter.OfGoal(goal.id), goal.name, goal.icon, p.goal(world.colorSlot(goal)), view.perGoal[goal.id])
        }
        FilterPill(GoalFilter.NoGoal, lang.t("common.others"), null, p.mutedColor, view.perGoal[Goals.NO_GOAL_ID])
    }
}

@Composable
private fun FilterPill(filter: GoalFilter, name: String, icon: String?, color: Color, count: DayView.Count?) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val on = model.goalFilter == filter
    Pill(on, { model.goalFilter = if (on) null else filter }) { text ->
        GoalMark(icon, if (on) p.bgColor else color, size = 14.dp)
        Text(name, style = p.ui(13, FontWeight.Medium).copy(color = text), maxLines = 1)
        if (count != null) Text("${count.done}/${count.total}", Modifier.alpha(0.75f), style = p.mono(10).copy(color = text))
    }
}

@Composable
private fun DateRow(date: DateKey) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    Row(Modifier.padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(lang.headline(date), Modifier.weight(1f, fill = false).clickable { model.showCalendar = true }, style = p.display(26))
        if (date != world.today) {
            Row(
                Modifier.clip(CircleShape).border(1.dp, p.accentColor, CircleShape).clickable { model.selectedDate = world.today }
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Outlined.CalendarToday, null, tint = p.accentColor, modifier = Modifier.size(12.dp))
                Text(lang.t("common.today"), style = p.ui(12, FontWeight.SemiBold).copy(color = p.accentColor))
            }
        }
    }
}

@Composable
private fun WeekStrip(date: DateKey) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val monday = Dates.startOfWeek(date)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        WeekArrow(Icons.Outlined.ChevronLeft, lang.t("common.previous")) { model.selectedDate = Dates.weekJump(date, -1, world.today) }
        for (i in 0 until 7) {
            val key = Dates.addDays(monday, i)
            val tasks = world.log.tasksOn(key)
            val done = tasks.count { world.log.isDone(key, it.id) }
            val selected = key == date
            val isToday = key == world.today
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (selected) p.inkColor else Color.Transparent)
                    .clickable { model.selectedDate = key }.semantics { this.selected = selected }
                    .padding(top = 8.dp, bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(lang.weekdayLetters.getOrElse(i) { "" }, style = p.ui(10, FontWeight.SemiBold).copy(color = if (selected) p.bgColor else p.mutedColor))
                Text(
                    "${Dates.dayOfMonth(key)}",
                    style = p.mono(14, if (isToday && !selected) FontWeight.Bold else FontWeight.Medium)
                        .copy(color = if (selected) p.bgColor else if (isToday) p.accentColor else p.inkColor),
                )
                ProgressDot(done, tasks.size, dimmed = selected)
            }
        }
        WeekArrow(Icons.Outlined.ChevronRight, lang.t("common.next")) { model.selectedDate = Dates.weekJump(date, 1, world.today) }
    }
}

@Composable
private fun WeekArrow(icon: ImageVector, label: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier.width(24.dp).height(44.dp).clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = p.mutedColor, modifier = Modifier.size(20.dp))
    }
}

/** The week's dot doubles as a tiny progress ring: muted when untouched, filled once the day
 *  is done. */
@Composable
private fun ProgressDot(done: Int, total: Int, dimmed: Boolean) {
    val p = LocalPalette.current
    Canvas(Modifier.size(7.dp).alpha(if (total > 0 && done < total && dimmed) 0.75f else 1f)) {
        if (total == 0) return@Canvas
        drawCircle(p.mutedColor)
        drawArc(p.accentColor, -90f, 360f * done / total, useCenter = true)
    }
}

/** How the day is going: a word for it, the count, and a bar. Follows the goal filter, so
 *  filtering to one goal narrows the count to that goal. */
@Composable
fun ProgressSummary(done: Int, total: Int, scope: String?, modifier: Modifier = Modifier, bonus: BonusState? = null) {
    if (total <= 0) return
    val p = LocalPalette.current
    val lang = LocalLang.current
    val complete = done == total
    val label = lang.t(progressLabelKey(done, total))
    val share by animateFloatAsState(done.toFloat() / total, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow), label = "progress")
    // Today's all-done bonus, as a chest at the bar's end.
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Column(
        Modifier.weight(1f).semantics(mergeDescendants = true) {
            contentDescription = lang.t("progress.aria", mapOf("done" to "$done", "total" to "$total"))
        },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                scope?.let { "$it · $label" } ?: label, Modifier.weight(1f),
                style = p.ui(12, FontWeight.SemiBold).copy(color = if (complete) p.accentColor else p.mutedColor), maxLines = 1,
            )
            Text("$done/$total", style = p.mono(12).copy(color = p.mutedColor))
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(p.lineColor)) {
            Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).height(8.dp).clip(CircleShape).background(p.accentColor))
        }
    }
    if (bonus != null) BonusChest(bonus)
    }
}

fun progressLabelKey(done: Int, total: Int): String {
    if (done == 0) return "progress.notStarted"
    if (done == total) return "progress.allDone"
    val ratio = done.toDouble() / total
    if (ratio < 0.5) return "progress.gettingGoing"
    if (ratio == 0.5) return "progress.halfway"
    return "progress.nearlyThere"
}

/** Only on today: the streak is about today whichever day you're looking at. */
@Composable
private fun StreakLine(streak: Streak, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val lang = LocalLang.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Filled.LocalFireDepartment, null, tint = p.accentColor, modifier = Modifier.size(14.dp).alpha(if (streak.includesToday) 1f else 0.6f))
        Text(lang.t("streak.days", streak.current), style = p.ui(12, FontWeight.Medium).copy(color = p.accentColor))
        if (!streak.includesToday) Text("· " + lang.t("streak.keepGoing"), style = p.ui(12).copy(color = p.mutedColor))
    }
}

@Composable
private fun DayBody(view: DayView, date: DateKey) {
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    if (date == world.today && world.game.starterEgg != null) StarterCard(Modifier.padding(top = 14.dp))
    if (view.tasks.isEmpty() && world.awaitingFirstTask) {
        // A new hatchery: the blind box it is about to get, faded, and what brings it.
        Column(
            Modifier.fillMaxWidth().padding(top = 56.dp, bottom = 60.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(Modifier.padding(bottom = 14.dp).alpha(0.4f)) { EggBox(96.dp) }
            Text(lang.t("starter.empty"), style = p.ui(16, FontWeight.SemiBold).copy(textAlign = TextAlign.Center))
        }
    } else if (view.tasks.isEmpty()) {
        Column(
            Modifier.fillMaxWidth().padding(top = 40.dp, bottom = 60.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PixelImage(world.faceSprite, 76.dp, Modifier.padding(bottom = 10.dp))
            Text(lang.t("task.emptyHeadline"), style = p.display(17))
            Text(lang.t("task.emptyBody", mapOf("date" to lang.headline(date))), style = p.ui(14).copy(color = p.mutedColor, textAlign = TextAlign.Center))
        }
    }
    view.sections.forEachIndexed { i, section ->
        Box(Modifier.padding(top = if (i == 0) 14.dp else 18.dp, bottom = 8.dp)) { SectionHeader(section.kind) }
        for (task in section.tasks) TaskRow(task, date, hideGoal = section.kind is DayView.SectionKind.OfGoal)
    }
    // Up next: on today only, the few waiting tasks with the closest deadlines.
    if (date == world.today) UpNextShelf(Modifier.padding(top = 18.dp))
}

@Composable
private fun SectionHeader(kind: DayView.SectionKind) {
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    when (kind) {
        DayView.SectionKind.Earlier -> SectionLabel(lang.t("day.fromEarlier"), color = p.accentColor)
        DayView.SectionKind.Timed -> SectionLabel(lang.t("task.timedSection"))
        is DayView.SectionKind.OfGoal -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GoalMark(kind.goal.icon, p.goal(world.colorSlot(kind.goal)), size = 12.dp, dot = 6.dp)
            SectionLabel(kind.goal.name)
        }
        DayView.SectionKind.Others -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(6.dp).background(p.mutedColor, CircleShape))
            SectionLabel(lang.t("common.others"))
        }
    }
}

@Composable
private fun AddButton(modifier: Modifier = Modifier) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    Box(
        modifier.padding(end = 20.dp, bottom = 14.dp).size(54.dp)
            .shadow(9.dp, CircleShape, ambientColor = p.accentColor, spotColor = p.accentColor)
            .background(p.accentColor, CircleShape).clip(CircleShape)
            .clickable { model.openAddTask() }.semantics { contentDescription = lang.t("task.new") },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Add, null, tint = p.onAccentColor, modifier = Modifier.size(28.dp))
    }
}

/** One task on the day page: the box, the name, what it belongs to and when, and a menu. */
@Composable
fun TaskRow(task: TaskInstance, date: DateKey, hideGoal: Boolean = false) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val done = world.log.isDone(date, task.id)
    var box by remember { mutableStateOf<Offset?>(null) }
    var menu by remember { mutableStateOf(false) }
    var missionMenu by remember { mutableStateOf(false) }
    val inMission = world.goal(task.goalId)?.takeIf { it.isMission }?.id
    Column(Modifier.fillMaxWidth().hairline(p)) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            // The star flies from the box whichever part of the row you tapped.
            Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { model.toggle(task.id, date, box) }
                .semantics { selected = done }.padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CheckCircle(done, Modifier.onGloballyPositioned { box = it.boundsInRoot().center })
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    task.name,
                    style = p.ui(15, FontWeight.Medium).copy(
                        color = if (done) p.mutedColor else p.inkColor,
                        textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
                    ),
                )
                TaskMeta(task, hideGoal, done)
            }
        }
        Box {
            IconAction(Icons.Outlined.MoreVert, lang.t("common.more"), { menu = true })
            DropdownMenu(menu, { menu = false }, containerColor = p.surfaceColor) {
                MenuItem(lang.t("common.edit")) {
                    menu = false
                    // A carried task is edited where it is stored, not on the day it is shown.
                    model.openEdit(task, date = task.carriedFrom ?: date)
                }
                if (task.isRecurring) {
                    MenuItem(lang.t("task.skipToday")) { menu = false; model.skip(task.id, date) }
                    MenuItem(lang.t("task.stopRepeating"), danger = true) { menu = false; model.stopRepeating(task.id, date) }
                } else {
                    // The plan sheet: another day, or no day at all. A carried task is stored on
                    // the day it was first put.
                    if (!done) MenuItem(lang.t("plan.move")) {
                        menu = false
                        model.planning = Waiting(
                            task.id, task.name, task.goalId, world.goal(task.goalId)?.takeIf { it.isMission }?.id,
                            world.deadline(task.deadline, task.goalId), task.addedOn, null, task.carriedFrom ?: date,
                        )
                    }
                    if (!done) missionMenuLabel(inMission)?.let { MenuItem(it) { menu = false; missionMenu = true } }
                    MenuItem(lang.t("common.delete"), danger = true) { menu = false; model.deleteTask(task.id) }
                }
            }
            MissionMenu(missionMenu, inMission, { missionMenu = false }) { missionMenu = false; model.setMission(task.id, it) }
        }
    }
    val from = task.carriedFrom
    if (from != null && !done && Missions.needsNudge(from, date)) Nudge(task)
    }
}

/** A keep-until-complete task carried for a week: move it somewhere it can wait. */
@Composable
private fun Nudge(task: TaskInstance) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.padding(start = 38.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(lang.t("nudge.text"), style = p.ui(12).copy(color = p.mutedColor))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuietButton(lang.t("someday.title"), { model.moveToList(task.id, null) }, accentText = true)
            val missions = world.missions.filter { !it.isAchieved }
            if (missions.isNotEmpty()) {
                Box {
                    QuietButton(lang.t("nudge.mission"), { menu = true }, accentText = true)
                    DropdownMenu(menu, { menu = false }, containerColor = p.surfaceColor) {
                        for (mission in missions) MenuItem(mission.name) { menu = false; model.moveToList(task.id, mission.id) }
                    }
                }
            }
        }
    }
}

@Composable
fun MenuItem(text: String, danger: Boolean = false, onClick: () -> Unit) {
    val p = LocalPalette.current
    DropdownMenuItem(text = { Text(text, style = p.ui(15).copy(color = if (danger) p.dangerColor else p.inkColor)) }, onClick = onClick)
}

@Composable
private fun TaskMeta(task: TaskInstance, hideGoal: Boolean, done: Boolean) {
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    // The row names its category when the section doesn't, and always its mission.
    val goal = world.categoryOf(task.goalId)
    val mission = world.goal(task.goalId)?.takeIf { it.isMission }
    val showGoal = goal != null && !hideGoal
    val deadline = world.deadline(task.deadline, task.goalId)
    if (task.time == null && !showGoal && mission == null && deadline == null && !task.isRecurring && !task.carryOver && task.carriedFrom == null) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        task.time?.let { TimeBadge(it) }
        mission?.let { MissionTag(it) }
        if (deadline != null && !done) DeadlineText(deadline)
        if (goal != null && showGoal) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                GoalMark(goal.icon, p.goal(world.colorSlot(goal)), size = 12.dp, dot = 6.dp)
                Text(goal.name, style = p.ui(11).copy(color = p.mutedColor))
            }
        }
        if (task.isRecurring) Icon(Icons.Outlined.Repeat, lang.t("task.repeats"), tint = p.mutedColor, modifier = Modifier.size(12.dp))
        if (task.carryOver) Icon(Icons.Outlined.SubdirectoryArrowRight, lang.t("task.keepUntilComplete"), tint = p.mutedColor, modifier = Modifier.size(12.dp))
        task.carriedFrom?.let { Text(lang.t("task.carriedFrom", mapOf("date" to lang.shortDate(it))), style = p.ui(11).copy(color = p.mutedColor)) }
    }
}

/** The round tick box. */
@Composable
fun CheckCircle(done: Boolean, modifier: Modifier = Modifier, size: Int = 22) {
    val p = LocalPalette.current
    val scale by animateFloatAsState(if (done) 1f else 0.98f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium), label = "tick")
    Box(
        modifier.size(size.dp).scale(scale).clip(CircleShape).background(if (done) p.accentColor else p.surfaceColor)
            .border(1.5.dp, if (done) p.accentColor else p.mutedColor, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (done) Icon(Icons.Filled.Check, null, tint = p.surfaceColor, modifier = Modifier.size((size * 0.7).dp))
    }
}

// ---- the calendar ----

/** The month grid behind the day's headline: tap a date to go to it. Six rows of seven
 *  always, so the sheet does not change height as you page through the months. */
@Composable
fun CalendarSheet() {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    var month by remember { mutableStateOf(firstOfMonth(model.selectedDate)) }
    val gridStart = Dates.startOfWeek(month)
    val firstMonth = Dates.parse(month).month
    val pick = { key: DateKey ->
        model.selectedDate = key
        model.showCalendar = false
    }
    ModalBottomSheet(
        onDismissRequest = { model.showCalendar = false },
        // Hidden or open, never half open: the grid is the whole point.
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = p.surfaceColor,
    ) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Row(Modifier.padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(lang.monthYear(month), Modifier.weight(1f), style = p.display(17))
                IconAction(Icons.Outlined.ChevronLeft, lang.t("common.previous"), { month = shiftMonth(month, -1) })
                IconAction(Icons.Outlined.ChevronRight, lang.t("common.next"), { month = shiftMonth(month, 1) })
                Text(
                    lang.t("common.today"),
                    Modifier.padding(start = 6.dp).clip(RoundedCornerShape(6.dp)).clickable { pick(world.today) }.padding(6.dp),
                    style = p.ui(13, FontWeight.SemiBold).copy(color = p.accentColor),
                )
            }
            Row {
                for (i in 0 until 7) {
                    Text(
                        lang.weekdayLetters.getOrElse(i) { "" }, Modifier.weight(1f).padding(vertical = 4.dp),
                        style = p.ui(11, FontWeight.SemiBold).copy(color = p.mutedColor, textAlign = TextAlign.Center),
                    )
                }
            }
            for (week in 0 until 6) {
                Row(Modifier.padding(vertical = 1.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (d in 0 until 7) {
                        val key = Dates.addDays(gridStart, week * 7 + d)
                        val selected = key == model.selectedDate
                        val isToday = key == world.today
                        val outside = Dates.parse(key).month != firstMonth
                        val shape = RoundedCornerShape(12.dp)
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).clip(shape).background(if (selected) p.inkColor else Color.Transparent)
                                .then(if (isToday && !selected) Modifier.border(1.5.dp, p.accentColor, shape) else Modifier)
                                .clickable { pick(key) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "${Dates.dayOfMonth(key)}",
                                style = p.mono(14, if (selected || isToday) FontWeight.Bold else FontWeight.Medium).copy(
                                    color = if (selected) p.bgColor else if (outside) p.mutedColor.copy(alpha = 0.45f) else p.inkColor,
                                ),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

fun firstOfMonth(key: DateKey): DateKey = Dates.parse(key).let { Dates.key(it.year, it.month, 1) }

fun shiftMonth(first: DateKey, n: Int): DateKey {
    val p = Dates.parse(first)
    val index = p.year * 12 + (p.month - 1) + n
    return Dates.key(Math.floorDiv(index, 12), Math.floorMod(index, 12) + 1, 1)
}

/** The starter egg's signpost, on today while it waits: the way to its blind box on the Pet tab;
 *  once that is open, what earns the star to hatch it; and once there is one, the way back, to
 *  the hatch button. Gone once it hatches. */
@Composable
private fun StarterCard(modifier: Modifier = Modifier) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val egg = world.game.starterEgg ?: return
    val species = egg.species
    val ready = species == null || world.balance >= Game.FEED_COST
    val step = if (species == null) "open" else if (ready) "ready" else "earn"
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(p.bgColor).border(1.dp, if (ready) p.accentColor else p.lineColor, shape)
            .then(if (ready) Modifier.clickable(role = Role.Button) { model.select(egg.id); model.tab = AppTab.PET } else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (species == null) EggBox(36.dp) else PixelImage(Sprites.sprite(species, Stage.EGG), 36.dp)
        Column(Modifier.weight(1f)) {
            Text(lang.t("starter.$step"), style = p.ui(14, FontWeight.SemiBold))
            Text(lang.t("starter.${step}Sub"), style = p.ui(12).copy(color = p.mutedColor))
        }
        if (ready) Icon(Icons.Outlined.ChevronRight, null, tint = p.accentColor, modifier = Modifier.size(20.dp))
    }
}
