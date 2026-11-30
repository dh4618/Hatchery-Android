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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.dh4618.hatchery.core.Goals
import io.github.dh4618.hatchery.core.HistoryRow
import io.github.dh4618.hatchery.core.Summaries
import io.github.dh4618.hatchery.core.TaskInstance
import io.github.dh4618.hatchery.model.LocalWorld

/** One goal, opened from Settings: its kind, whether it can be achieved, what repeats under
 *  it, its templates, and the history of everything done for it. The id may be
 *  Goals.NO_GOAL_ID, for "Others" — the tasks with no goal we can find. */
@Composable
fun GoalDetail(goalId: String) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val isNoGoal = goalId == Goals.NO_GOAL_ID
    val goal = if (isNoGoal) null else world.goal(goalId)
    // "Others" means no goal we can find — the rule the day page groups by — so a task whose
    // goal was deleted is reachable here instead of belonging nowhere.
    val belongs = { id: String? -> if (isNoGoal) world.goal(id) == null else id == goalId }
    Column(Modifier.padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 40.dp)) {
        Head(goalId, Modifier.padding(bottom = 18.dp))
        if (goal != null) {
            Segmented(
                listOf("ongoing" to lang.t("goal.kindOngoing"), "project" to lang.t("goal.kindProject")),
                if (goal.isProject) "project" else "ongoing", { model.setKind(goal.id, it) },
            )
            Text(lang.t("goal.kindHint"), Modifier.padding(top = 7.dp), style = p.ui(12).copy(color = p.mutedColor))
            // An offer that appears, not a button you can press at any time: achieving is
            // gated on there being nothing outstanding.
            if (world.log.canAchieve(goal)) {
                Row(
                    Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.accentSoft)
                        .drawBehind {
                            drawRoundRect(
                                p.accentColor, cornerRadius = CornerRadius(12.dp.toPx()),
                                style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                            )
                        }
                        .clickable(role = Role.Button) { model.achieve(goal.id) }.padding(vertical = 12.dp, horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Icon(Icons.Filled.AutoAwesome, null, tint = p.accentColor, modifier = Modifier.size(16.dp))
                    Text(lang.t("goal.stepsDone"), style = p.ui(13, FontWeight.Medium))
                }
            }
            goal.achievedDate?.let { achieved ->
                Row(
                    Modifier.padding(top = 16.dp).fillMaxWidth().background(p.accentSoft, RoundedCornerShape(12.dp))
                        .padding(vertical = 10.dp, horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Icon(Icons.Outlined.EmojiEvents, null, tint = p.accentColor, modifier = Modifier.size(18.dp))
                    Text(lang.t("goal.achievedOn", mapOf("date" to lang.shortDate(achieved))), Modifier.weight(1f), style = p.ui(12).copy(color = p.mutedColor))
                    QuietButton(lang.t("goal.reopen"), { model.reopen(goal.id) }, icon = Icons.AutoMirrored.Outlined.Undo)
                }
            }
        }
        Repeats(belongs)
        Presets(belongs)
        History(belongs)
        if (goal?.isAchieved == true) {
            Hint(lang.t("goal.lockedHint"), Modifier.padding(top = 14.dp))
        } else {
            // Under "Others" this adds a preset with no goal; under a goal, a task on today.
            QuietButton(
                lang.t("manage.addTask"), { model.openAddTask(goalId = goal?.id, presetMode = isNoGoal, date = world.today) },
                Modifier.padding(top = 14.dp).fillMaxWidth(), icon = Icons.Outlined.Add,
            )
        }
    }
}

@Composable
private fun Head(goalId: String, modifier: Modifier) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val goal = world.goal(goalId)
    var renaming by remember { mutableStateOf(false) }
    if (renaming && goal != null) {
        val text = rememberTextFieldState(goal.name)
        Box(modifier) {
            RenameField(text, lang.t("manage.rename"), {
                model.rename(goal.id, text.text.toString())
                renaming = false
            }) { GoalBadge(goal) }
        }
        return
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (goal != null) GoalBadge(goal) { model.cycleColor(goal.id) } else Box(Modifier.size(26.dp).background(p.mutedColor, CircleShape))
        Text(
            goal?.name ?: lang.t("common.others"),
            Modifier.weight(1f, fill = false).clickable(enabled = goal != null) { renaming = true },
            style = p.display(19),
        )
        if (goal?.isAchieved == true) {
            Row(
                Modifier.background(p.accentSoft, CircleShape).padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(Icons.Filled.Check, null, tint = p.accentColor, modifier = Modifier.size(10.dp))
                Text(lang.t("goal.achieved").uppercase(), style = p.ui(10, FontWeight.Bold).copy(color = p.accentColor))
            }
        }
    }
}

@Composable
private fun Repeats(belongs: (String?) -> Boolean) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val list = world.recurring.filter { belongs(it.goalId) && (it.endDate == null || it.endDate!! >= world.today) }
    SectionLabel(lang.t("manage.repeatedSection"), Modifier.padding(top = 18.dp, bottom = 8.dp))
    if (list.isEmpty()) EmptyNote(lang.t("common.noneYet"), padding = 8.dp)
    for (r in list) {
        Column(Modifier.fillMaxWidth().hairline(p).padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(r.name, Modifier.weight(1f), style = p.ui(14, FontWeight.Medium))
                IconAction(Icons.Outlined.Edit, lang.t("common.edit"), { model.openEdit(r) }, size = 17.dp)
                IconAction(Icons.Outlined.Delete, lang.t("common.delete"), { model.deleteRepeat(r.id) }, size = 17.dp)
            }
            val muted = p.ui(12).copy(color = p.mutedColor)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                Text(Summaries.repeating(r, lang.translate, lang.weekdayAbbr, lang.isEnglish), style = muted)
                r.time?.let { TimeBadge(it) }
                r.createdDate?.let { if (it > world.today) Text(lang.t("manage.fromDate", mapOf("date" to lang.shortDate(it))), style = muted) }
                r.endDate?.let { Text(lang.t("manage.untilDate", mapOf("date" to lang.shortDate(it))), style = muted) }
            }
        }
    }
}

/** Templates stay listed however often they are used: the thing you reach for most should
 *  not be the one thing you cannot see. */
@Composable
private fun Presets(belongs: (String?) -> Boolean) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val list = world.presets.filter { belongs(it.goalId) }
    SectionLabel(lang.t("manage.readyToAdd"), Modifier.padding(top = 18.dp, bottom = 8.dp))
    if (list.isEmpty()) EmptyNote(lang.t("common.noneYet"), padding = 8.dp)
    for (preset in list) {
        val onToday = world.presetIsOnToday(preset)
        Row(Modifier.fillMaxWidth().hairline(p).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(preset.name, Modifier.weight(1f, fill = false), style = p.ui(14, FontWeight.Medium))
                preset.time?.let { TimeBadge(it) }
            }
            QuietButton(
                lang.t(if (onToday) "manage.onToday" else "manage.addToToday"), { model.addToToday(preset) },
                accentText = !onToday, enabled = !onToday, icon = if (onToday) Icons.Outlined.Check else Icons.Outlined.Add,
            )
            IconAction(Icons.Outlined.Edit, lang.t("common.edit"), { model.openEdit(preset) }, size = 17.dp)
            IconAction(Icons.Outlined.Delete, lang.t("common.delete"), { model.deletePreset(preset.id) }, size = 17.dp)
        }
    }
}

private class HistoryGroup(val id: String, val name: String, val rows: MutableList<HistoryRow>)

/** A log of days a thing happened, not a to-do list: no strike-through, because "Laundry",
 *  crossed out, reads as finished for good when it is due again next week. Every time a task
 *  ran, folded into one row per activity, newest first. */
@Composable
private fun History(belongs: (String?) -> Boolean) {
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    var open by remember { mutableStateOf(setOf<String>()) }
    val groups = ArrayList<HistoryGroup>()
    val index = HashMap<String, HistoryGroup>()
    for (row in world.log.history { belongs(it.goalId) }) {
        val key = row.task.name.trim().lowercase()
        val known = index[key]
        if (known != null) known.rows.add(row) else HistoryGroup(key, row.task.name, mutableListOf(row)).also { groups.add(it); index[key] = it }
    }
    SectionLabel(lang.t("manage.history"), Modifier.padding(top = 18.dp, bottom = 4.dp))
    if (groups.isEmpty()) EmptyNote(lang.t("common.noneYet"), padding = 8.dp)
    for (group in groups) {
        Column(Modifier.fillMaxWidth().hairline(p)) {
            if (group.rows.size == 1) {
                Instance(group.rows[0], single = true)
            } else {
                val isOpen = group.id in open
                val notDone = group.rows.count { !it.completed }
                Row(
                    Modifier.fillMaxWidth().clickable { open = if (isOpen) open - group.id else open + group.id }.padding(vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.ExpandMore, null, tint = p.mutedColor, modifier = Modifier.size(16.dp).rotate(if (isOpen) 0f else -90f))
                    Text(group.name, Modifier.weight(1f), style = p.ui(14, FontWeight.Medium))
                    Text(
                        lang.t("manage.historySummary", mapOf("n" to "${group.rows.size}", "date" to lang.shortDate(group.rows[0].date))) +
                            if (notDone > 0) " · " + lang.t("manage.notDoneCount", notDone) else "",
                        style = p.ui(11).copy(color = p.mutedColor, textAlign = TextAlign.End),
                    )
                }
                if (isOpen) for (row in group.rows) Instance(row, single = false)
            }
        }
    }
}

@Composable
private fun Instance(row: HistoryRow, single: Boolean) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val isPreset = world.matchingPreset(row.task) != null
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).padding(start = if (single) 0.dp else 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CheckCircle(row.completed, Modifier.clip(CircleShape).clickable { model.toggle(row.task.id, row.date) }, size = 18)
        if (single) Text(row.task.name, Modifier.weight(1f, fill = false), style = p.ui(14, FontWeight.Medium))
        Text(lang.shortDate(row.date), style = p.ui(12).copy(color = p.mutedColor))
        row.task.time?.let { TimeBadge(it) }
        if (!row.completed) {
            Text(
                lang.t("manage.notDone"), Modifier.background(p.mutedSoft, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                style = p.ui(11).copy(color = p.accentColor),
            )
        }
        Spacer(Modifier.weight(1f))
        Box {
            IconAction(Icons.Outlined.MoreVert, lang.t("common.more"), { menu = true })
            DropdownMenu(menu, { menu = false }, containerColor = p.surfaceColor) {
                // Edit and delete act on where the task is stored, which for a carried task is
                // not the day it was shown on.
                MenuItem(lang.t("common.edit")) { menu = false; model.openEdit(TaskInstance.of(row.task), date = row.sourceDate) }
                MenuItem(lang.t(if (isPreset) "manage.unmakePreset" else "manage.makePreset")) { menu = false; model.togglePreset(row.task) }
                MenuItem(lang.t("common.delete"), danger = true) { menu = false; model.deleteTask(row.task.id) }
            }
        }
    }
}
