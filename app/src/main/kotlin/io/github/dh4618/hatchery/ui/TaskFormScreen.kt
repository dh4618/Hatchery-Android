@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.DatePickerColors
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.dh4618.hatchery.core.isMission
import io.github.dh4618.hatchery.core.DateKey
import io.github.dh4618.hatchery.core.Dates
import io.github.dh4618.hatchery.core.Schedule
import io.github.dh4618.hatchery.core.TaskForm
import io.github.dh4618.hatchery.model.LocalWorld
import io.github.dh4618.hatchery.model.TaskDraft

/** The add/edit task screen. It keeps its own copy of the form from the draft it was opened
 *  with, and asks the model to save it; the rules for what saving means are TaskForm's, in
 *  the core. */
@Composable
fun TaskFormScreen(draft: TaskDraft) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    var fields by remember { mutableStateOf(draft.form) }
    // The name is typed into a state of its own; the form is the rest with the name as it
    // stands.
    val name = rememberTextFieldState(draft.form.name)
    val form = fields.copy(name = name.text.toString())
    val focus = remember { FocusRequester() }
    val close = { model.taskDraft = null }
    SheetScreen(
        title = lang.t(if (form.mode == TaskForm.Mode.ADD) "task.new" else "task.edit"),
        onClose = close,
        closeLabel = lang.t("common.cancel"),
        actionLabel = lang.t("common.save"),
        actionEnabled = form.canSave,
        onAction = { if (model.save(form)) close() },
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Field(lang.t("task.label")) {
                InputBox(name, lang.t("task.placeholder"), Modifier.focusRequester(focus))
            }
            if (!(form.mode == TaskForm.Mode.ADD && form.lockRepeats)) RepeatsField(form) { fields = it }
            if (form.repeats) {
                ScheduleField(form) { fields = it }
                DatesField(form) { fields = it }
            }
            val oneOff = !form.repeats && !form.presetMode
            if (oneOff) WhenField(form) { fields = it }
            if (!form.noDay) TimeField(form) { fields = it }
            GoalField(form) { fields = it }
            if (oneOff) MissionField(form) { fields = it }
            val goalId = form.goalId
            if (!form.presetMode && form.mode == TaskForm.Mode.ADD && !form.repeats && goalId != null) QuickAdd(goalId) {
                fields = form.using(it)
                name.setTextAndPlaceCursorAtEnd(it.name)
            }
            if (oneOff) DeadlineField(form) { fields = it }
            if (!form.repeats) {
                Column {
                    // A task with no day already waits until it is done.
                    if (!form.noDay) ToggleRow(lang.t("task.keepUntilComplete"), form.carryOver, { fields = form.copy(carryOver = it) })
                    if (!form.presetMode) {
                        ToggleRow(
                            lang.t("task.saveAsPreset", mapOf("goal" to (world.goal(form.goalId)?.name ?: lang.t("common.others")))),
                            form.saveAsPreset, { fields = form.copy(saveAsPreset = it) },
                        )
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { if (draft.form.mode == TaskForm.Mode.ADD) runCatching { focus.requestFocus() } }
}

@Composable
private fun RepeatsField(form: TaskForm, change: (TaskForm) -> Unit) {
    val lang = LocalLang.current
    Field(lang.t("task.repeatsLabel")) {
        if (form.mode == TaskForm.Mode.ADD) {
            Segmented(
                listOf(
                    false to lang.t(if (form.presetMode) "task.oneOff" else "task.justToday"),
                    true to lang.t(if (form.presetMode) "task.repeated" else "task.repeats"),
                ),
                form.repeats, { change(form.copy(repeats = it)) },
            )
        } else {
            Hint(lang.t(if (form.repeats) "task.lockedRepeating" else "task.lockedOneOff"))
        }
    }
}

@Composable
private fun ScheduleField(form: TaskForm, change: (TaskForm) -> Unit) {
    val p = LocalPalette.current
    val lang = LocalLang.current
    Field(lang.t("task.repeatEvery")) {
        Segmented(listOf("weekly" to lang.t("task.freqWeekly"), "monthly" to lang.t("task.freqMonthly")), form.freq, { change(form.copy(freq = it)) })
        Spacer(Modifier.padding(top = 2.dp))
        if (form.freq == "monthly") {
            Text(lang.t("task.whichDates"), style = p.ui(11, FontWeight.SemiBold).copy(color = p.mutedColor))
            for (row in Schedule.monthDays.chunked(7)) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (n in row) Chip("$n", n in form.monthDays, Modifier.weight(1f)) { change(form.togglingMonthDay(n)) }
                    repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Hint(lang.t("task.monthEndHint"), Modifier.padding(top = 4.dp))
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                QuietButton(lang.t("days.everyDay"), { change(form.copy(days = Schedule.allDays)) })
                QuietButton(lang.t("days.weekdays"), { change(form.copy(days = listOf(1, 2, 3, 4, 5))) })
                QuietButton(lang.t("days.weekends"), { change(form.copy(days = listOf(0, 6))) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Schedule.weekdayOrder.forEachIndexed { i, weekday ->
                    Chip(lang.weekdayLetters.getOrElse(i) { "" }, weekday in form.days, Modifier.weight(1f)) { change(form.togglingWeekday(weekday)) }
                }
            }
        }
        if (form.mode == TaskForm.Mode.EDIT) Hint(lang.t("task.editAffectsAll"), Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun Chip(text: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier.aspectRatio(1f).clip(shape).background(if (on) p.accentColor else p.bgColor)
            .border(1.dp, if (on) p.accentColor else p.lineColor, shape).clickable(role = Role.Checkbox, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = p.ui(12, FontWeight.SemiBold).copy(color = if (on) p.surfaceColor else p.mutedColor))
    }
}

@Composable
private fun DatesField(form: TaskForm, change: (TaskForm) -> Unit) {
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    Field(lang.t("task.activeDates")) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(lang.t("task.starts"), style = p.ui(11, FontWeight.SemiBold).copy(color = p.mutedColor))
                DateSegments(form.startDate.ifEmpty { world.today }, { change(form.copy(startDate = it)) }, lang.t("task.setDeadline"), { world.today })
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(lang.t("task.ends"), style = p.ui(11, FontWeight.SemiBold).copy(color = p.mutedColor))
                DateSegments(
                    form.endDate, { change(form.copy(endDate = it)) }, lang.t("task.setDeadline"),
                    { form.startDate.ifEmpty { world.today } }, noneLabel = lang.t("task.noEnd"),
                )
            }
        }
        Hint(lang.t("task.datesHint"), Modifier.padding(top = 4.dp))
    }
}

/** The calendar's colours, from the palette. */
@Composable
private fun calendarColours(): DatePickerColors {
    val p = LocalPalette.current
    return DatePickerDefaults.colors(
        containerColor = p.bgColor, selectedDayContainerColor = p.accentColor, selectedDayContentColor = p.onAccentColor,
        todayDateBorderColor = p.accentColor, todayContentColor = p.accentColor, dayContentColor = p.inkColor,
        titleContentColor = p.mutedColor, headlineContentColor = p.inkColor, weekdayContentColor = p.mutedColor,
        navigationContentColor = p.inkColor, yearContentColor = p.inkColor, selectedYearContainerColor = p.accentColor,
        selectedYearContentColor = p.onAccentColor, currentYearContentColor = p.accentColor, subheadContentColor = p.mutedColor,
        disabledDayContentColor = p.mutedColor.copy(alpha = 0.4f),
    )
}

/** The calendar under a date field: open while choosing, folded away once a day is picked.
 *  Material's picker counts in UTC midnights. With no `date`, nothing is chosen yet and any day
 *  tapped is the pick. */
@Composable
fun InlineCalendar(date: DateKey?, from: DateKey? = null, modifier: Modifier = Modifier, onPick: (DateKey) -> Unit) {
    val p = LocalPalette.current
    val start = date?.let { Dates.dayNumber(it) * 86_400_000L }
    val first = from?.let { Dates.dayNumber(it) * 86_400_000L }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = start,
        initialDisplayedMonthMillis = start ?: first,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = first == null || utcTimeMillis >= first
        },
    )
    LaunchedEffect(state.selectedDateMillis) {
        val picked = state.selectedDateMillis ?: return@LaunchedEffect
        if (picked != start) onPick(Dates.key(Math.floorDiv(picked, 86_400_000L).toInt()))
    }
    val shape = RoundedCornerShape(16.dp)
    DatePicker(
        state, modifier.fillMaxWidth().clip(shape).background(p.bgColor).border(1.dp, p.lineColor, shape),
        title = null, headline = null, showModeToggle = false, colors = calendarColours(),
    )
}

/** Picking a date in a form: a choice of segments, the last of which is the date. Choosing it
 *  opens a calendar right under the segments and the segment then shows the date, written as
 *  the app writes dates (Preferences → Date format); picking a day folds the calendar away, and
 *  tapping the date again opens or closes it. With no `noneLabel` a date is always set, and the
 *  one segment simply opens and closes the calendar. `date` is "" for none. */
@Composable
fun DateSegments(
    date: DateKey,
    onChange: (DateKey) -> Unit,
    pickLabel: String,
    fallback: () -> DateKey,
    noneLabel: String? = null,
    from: DateKey? = null,
) {
    val lang = LocalLang.current
    var open by remember { mutableStateOf(false) }
    val dateLabel = if (date.isEmpty()) pickLabel else lang.fullDate(date)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (noneLabel != null) {
            Segmented(listOf(false to noneLabel, true to dateLabel), date.isNotEmpty(), { on ->
                when {
                    !on -> { onChange(""); open = false }
                    date.isEmpty() -> { onChange(fallback()); open = true }
                    else -> open = !open
                }
            })
        } else {
            Segmented(listOf(true to dateLabel), true, { open = !open })
        }
        if (open && date.isNotEmpty()) InlineCalendar(date, from) { onChange(it); open = false }
    }
}

@Composable
private fun TimeField(form: TaskForm, change: (TaskForm) -> Unit) {
    val p = LocalPalette.current
    val lang = LocalLang.current
    var picking by remember { mutableStateOf(false) }
    Field(lang.t("task.time")) {
        Segmented(listOf(false to lang.t("task.anyTime"), true to lang.t("task.setTime")), form.hasTime, { change(form.copy(hasTime = it)) })
        if (form.hasTime) PickerButton(form.time, { picking = true }, Modifier.padding(top = 4.dp))
    }
    if (picking) {
        val parts = form.time.split(":").mapNotNull { it.toIntOrNull() }
        val context = LocalContext.current
        val state = rememberTimePickerState(parts.getOrElse(0) { 9 }, parts.getOrElse(1) { 0 }, android.text.format.DateFormat.is24HourFormat(context))
        AlertDialog(
            onDismissRequest = { picking = false },
            containerColor = p.surfaceColor,
            text = {
                TimePicker(
                    state,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = p.bgColor, selectorColor = p.accentColor, containerColor = p.surfaceColor,
                        timeSelectorSelectedContainerColor = p.accentSoft, timeSelectorSelectedContentColor = p.accentColor,
                        timeSelectorContainerColor = p.bgColor, timeSelectorContentColor = p.inkColor,
                        clockDialSelectedContentColor = p.onAccentColor, clockDialContentColor = p.inkColor,
                        periodSelectorSelectedContainerColor = p.accentSoft, periodSelectorSelectedContentColor = p.accentColor,
                        periodSelectorContentColor = p.mutedColor, periodSelectorBorderColor = p.lineColor,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    change(form.copy(time = "%02d:%02d".format(state.hour, state.minute)))
                    picking = false
                }) { Text(lang.t("common.done"), style = p.ui(14, FontWeight.SemiBold).copy(color = p.accentColor)) }
            },
            dismissButton = {
                TextButton(onClick = { picking = false }) { Text(lang.t("common.cancel"), style = p.ui(14).copy(color = p.mutedColor)) }
            },
        )
    }
}

/** Today, another day, or no day at all — a one-off only. */
@Composable
private fun WhenField(form: TaskForm, change: (TaskForm) -> Unit) {
    val world = LocalWorld.current
    val lang = LocalLang.current
    // Another day opens a calendar under the choice, and the choice then shows the day (as
    // DateSegments does).
    var picking by remember { mutableStateOf(false) }
    val other = !form.noDay && form.date != world.today
    Field(lang.t("task.when")) {
        Segmented(
            listOf(0 to lang.t("task.whenToday"), 1 to (if (other) lang.fullDate(form.date) else lang.t("task.whenPick")), 2 to lang.t("task.whenNoDay")),
            if (form.noDay) 2 else if (form.date == world.today) 0 else 1,
            { choice ->
                val noDay = choice == 2
                var date = form.date
                if (choice == 0) date = world.today
                if (choice == 1 && date == world.today) date = Dates.addDays(world.today, 1)
                picking = choice == 1 && (if (other) !picking else true)
                change(form.copy(noDay = noDay, date = date, carryOver = if (noDay) false else form.carryOver))
            },
        )
        if (picking && other) InlineCalendar(form.date, world.today, Modifier.padding(top = 4.dp)) { change(form.copy(date = it)); picking = false }
    }
}

/** The mission a one-off is part of, if any. Picking one takes its category with it. */
@Composable
private fun MissionField(form: TaskForm, change: (TaskForm) -> Unit) {
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val missions = world.missions.filter { !it.isAchieved || form.goalId == it.id }
    if (missions.isEmpty()) return
    val current = world.goal(form.goalId)?.takeIf { it.isMission }
    Field(lang.t("task.mission")) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(current == null, { if (current != null) change(form.copy(goalId = world.categoryOf(form.goalId)?.id)) }) { text ->
                Text(lang.t("task.noMission"), style = p.ui(13, FontWeight.Medium).copy(color = text))
            }
            for (mission in missions) {
                Pill(form.goalId == mission.id, { change(form.copy(goalId = mission.id)) }) { text ->
                    Icon(Icons.Outlined.Flag, null, tint = text, modifier = Modifier.size(13.dp))
                    Text(mission.name, style = p.ui(13, FontWeight.Medium).copy(color = text), maxLines = 1)
                }
            }
        }
        if (form.noDay) Hint(lang.t("task.noDayHint", mapOf("name" to (current?.name ?: lang.t("someday.title")))), Modifier.padding(top = 4.dp))
    }
}

/** When it must be done by: none, or a date. */
@Composable
private fun DeadlineField(form: TaskForm, change: (TaskForm) -> Unit) {
    val world = LocalWorld.current
    val lang = LocalLang.current
    Field(lang.t("task.deadline")) {
        DateSegments(
            form.deadline, { change(form.copy(deadline = it)) }, lang.t("task.setDeadline"),
            { Dates.addDays(world.today, 7) }, noneLabel = lang.t("task.noDeadline"),
        )
        // Later than its mission's: allowed, and the earlier one counts.
        val mission = world.goal(form.goalId)?.takeIf { it.isMission }
        val theirs = mission?.deadline
        if (mission != null && theirs != null && form.deadline.isNotEmpty() && form.deadline > theirs) {
            Hint(lang.t("task.afterMission", mapOf("name" to mission.name, "date" to lang.shortDate(theirs))), Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun GoalField(form: TaskForm, change: (TaskForm) -> Unit) {
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    // A mission's task is in the mission's category; picking a category takes it out of the
    // mission.
    val category = world.categoryOf(form.goalId)?.id
    var adding by remember { mutableStateOf(false) }
    Field(lang.t("task.goal")) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(category == null, { change(form.copy(goalId = null)) }) { text ->
                Text(lang.t("common.others"), style = p.ui(13, FontWeight.Medium).copy(color = text))
            }
            // An achieved category takes no new work, but stays selectable for a task that
            // already belongs to it, so editing can't silently strip it.
            for (goal in world.categories.filter { !it.isAchieved || category == it.id }) {
                val picked = category == goal.id
                Pill(picked, { change(form.copy(goalId = goal.id)) }) { text ->
                    GoalMark(goal.icon, if (picked) p.bgColor else p.goal(world.colorSlot(goal)), size = 13.dp, dot = 6.dp)
                    Text(goal.name, style = p.ui(13, FontWeight.Medium).copy(color = text), maxLines = 1)
                }
            }
            NewCategoryPill(adding) { adding = !adding }
        }
        // Made and picked at once; a mission it was in is left, as picking a category does.
        if (adding) NewCategoryField(Modifier.padding(top = 8.dp)) { id ->
            adding = false
            change(form.copy(goalId = id))
        }
    }
}

@Composable
private fun QuickAdd(goalId: String, use: (io.github.dh4618.hatchery.core.Preset) -> Unit) {
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val presets = world.presets.filter { it.goalId == goalId }
    if (presets.isEmpty()) return
    Field(lang.t("task.quickAdd", mapOf("goal" to (world.goal(goalId)?.name ?: "")))) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (preset in presets) {
                Pill(false, { use(preset) }) { text ->
                    Text(preset.time?.let { "${preset.name} · $it" } ?: preset.name, style = p.ui(13, FontWeight.Medium).copy(color = text))
                }
            }
        }
    }
}
