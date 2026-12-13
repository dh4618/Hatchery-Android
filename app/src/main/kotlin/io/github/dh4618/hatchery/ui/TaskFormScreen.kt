@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package io.github.dh4618.hatchery.ui

import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TimeInputDefaults
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.material3.TimeInput
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.IntOffset
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material.icons.filled.Lock
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Add
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DatePicker
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.DatePickerColors
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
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
        // What every task needs is open: its name, when, and its category. The rest waits behind
        // Advanced settings, whose row says what is set in it, so nothing set is out of sight.
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Field(lang.t("task.label")) {
                InputBox(name, lang.t("task.placeholder"), Modifier.focusRequester(focus))
            }
            // A Quick add template is one-off or repeating, with no day of its own.
            if (form.presetMode && form.mode == TaskForm.Mode.ADD) RepeatsField(form) { fields = it }
            else if (!form.presetMode) WhenField(form) { fields = it }
            if (form.repeats) ScheduleField(form) { fields = it }
            CategoryField(form) { fields = it }
            val goalId = form.goalId
            if (!form.presetMode && form.mode == TaskForm.Mode.ADD && !form.repeats && goalId != null) QuickAdd(goalId) {
                fields = form.using(it)
                name.setTextAndPlaceCursorAtEnd(it.name)
            }
            Advanced(form) { fields = it }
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
    // Once set, the second choice shows the time itself, as Pick a day shows the day; choosing
    // it opens the time under it, and choosing it again closes it.
    var picking by remember { mutableStateOf(false) }
    Field(lang.t("task.time")) {
        Segmented(
            listOf(false to lang.t("task.anyTime"), true to (if (form.hasTime) form.time else lang.t("task.setTime"))),
            form.hasTime,
            { on ->
                if (on && form.hasTime) picking = !picking
                else {
                    change(form.copy(hasTime = on))
                    picking = on
                }
            },
        )
        if (form.hasTime && picking) {
            val parts = form.time.split(":").mapNotNull { it.toIntOrNull() }
            val context = LocalContext.current
            val state = rememberTimePickerState(parts.getOrElse(0) { 9 }, parts.getOrElse(1) { 0 }, android.text.format.DateFormat.is24HourFormat(context))
            val latest by rememberUpdatedState(form)
            LaunchedEffect(state.hour, state.minute) {
                val time = "%02d:%02d".format(state.hour, state.minute)
                if (time != latest.time) change(latest.copy(time = time))
            }
            Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                TimeInput(
                    state,
                    colors = TimeInputDefaults.colors(
                        containerColor = p.surfaceColor,
                        periodSelectorBorderColor = p.lineColor,
                        periodSelectorSelectedContainerColor = p.accentSoft,
                        periodSelectorContainerColor = p.bgColor,
                        periodSelectorSelectedContentColor = p.accentColor,
                        periodSelectorContentColor = p.mutedColor,
                        timeTextFieldColors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = p.accentColor, unfocusedTextColor = p.inkColor,
                            focusedContainerColor = p.accentSoft, unfocusedContainerColor = p.bgColor,
                            focusedBorderColor = p.accentColor, unfocusedBorderColor = p.lineColor,
                            cursorColor = p.accentColor,
                        ),
                    ),
                )
            }
        }
    }
}

/** Today, another day, every so often, or Someday. A task once made stays one-off or
 *  repeating, so editing offers only its own kind. */
@Composable
private fun WhenField(form: TaskForm, change: (TaskForm) -> Unit) {
    val world = LocalWorld.current
    val lang = LocalLang.current
    // Another day opens a calendar under the choice, and the choice then shows the day (as
    // DateSegments does).
    var picking by remember { mutableStateOf(false) }
    val adding = form.mode == TaskForm.Mode.ADD
    if (!adding && form.repeats) return
    val other = !form.repeats && !form.noDay && form.date != world.today
    // A mission has no repeats, so its task is never offered one.
    val forMission = world.goal(form.goalId)?.isMission == true
    val canRepeat = adding && !forMission && !(form.lockRepeats && !form.repeats)
    val canOnce = !(adding && form.lockRepeats && form.repeats)
    val choices = buildList {
        if (canOnce) {
            add(0 to lang.t("task.whenToday"))
            add(1 to (if (other) lang.fullDate(form.date) else lang.t("task.whenPick")))
        }
        if (canRepeat) add(3 to lang.t("task.whenRepeat"))
        if (canOnce) add(2 to lang.t("task.whenNoDay"))
    }
    Field(lang.t("task.when")) {
        Segmented(
            choices,
            if (form.repeats) 3 else if (form.noDay) 2 else if (form.date == world.today) 0 else 1,
            { choice ->
                if (choice == 3) {
                    picking = false
                    change(form.copy(repeats = true, noDay = false))
                    return@Segmented
                }
                val noDay = choice == 2
                var date = form.date
                if (choice == 0) date = world.today
                if (choice == 1 && date == world.today) date = Dates.addDays(world.today, 1)
                picking = choice == 1 && (if (other) !picking else true)
                change(form.copy(repeats = false, noDay = noDay, date = date, carryOver = if (noDay) false else form.carryOver))
            },
        )
        if (picking && other) InlineCalendar(form.date, world.today, Modifier.padding(top = 4.dp)) { change(form.copy(date = it)); picking = false }
        if (form.noDay && !form.repeats) {
            val mission = world.goal(form.goalId)?.takeIf { it.isMission }
            Hint(mission?.let { lang.t("task.waitsInMission", mapOf("name" to it.name)) } ?: lang.t("task.waitsInSomeday"), Modifier.padding(top = 4.dp))
        }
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

/** Where the task belongs. A task for a mission takes its mission's category, shown as a
 *  fixed line: it was added from the mission, and stays in it. Any other task picks a
 *  category, or none, from a list of categories only. Closed, it is a row naming the choice;
 *  open, the list. */
@Composable
private fun CategoryField(form: TaskForm, change: (TaskForm) -> Unit) {
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    var open by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    val chosen = world.goal(form.goalId)
    val category = world.categoryOf(form.goalId)
    val mission = chosen?.takeIf { it.isMission }
    val shape = RoundedCornerShape(10.dp)
    val mark: @Composable () -> Unit = {
        if (category != null) GoalMark(category.icon, p.goal(world.colorSlot(category)), size = 15.dp, dot = 9.dp)
        else Box(Modifier.size(9.dp).clip(CircleShape).background(p.mutedColor))
    }
    Field(lang.t("task.goal")) {
        if (mission != null) {
            // Fixed: a tap shakes it and says why for a few seconds. A new tap starts over.
            var taps by remember { mutableIntStateOf(0) }
            var showingNote by remember { mutableStateOf(false) }
            val shake = remember { Animatable(0f) }
            LaunchedEffect(taps) {
                if (taps == 0) return@LaunchedEffect
                showingNote = true
                launch {
                    for (x in listOf(-6f, 6f, -4f, 0f)) shake.animateTo(x, tween(50))
                }
                delay(4000)
                showingNote = false
            }
            Row(
                Modifier.fillMaxWidth().testTag("category-field").offset { IntOffset(shake.value.dp.roundToPx(), 0) }
                    .clip(shape).background(p.lineColor.copy(alpha = 0.35f))
                    .clickable(role = Role.Button) { taps += 1 }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                mark()
                Text(category?.name ?: lang.t("common.others"), Modifier.weight(1f), style = p.ui(15).copy(color = p.inkColor), maxLines = 1)
                Icon(Icons.Filled.Lock, null, tint = p.mutedColor, modifier = Modifier.size(14.dp))
            }
            AnimatedVisibility(showingNote, enter = fadeIn(), exit = fadeOut()) {
                Hint(lang.t("task.goalFromMission", mapOf("name" to mission.name)), Modifier.padding(top = 4.dp))
            }
            return@Field
        }
        Column(Modifier.fillMaxWidth().clip(shape).background(p.bgColor).border(1.dp, p.lineColor, shape)) {
            Row(
                Modifier.fillMaxWidth().testTag("category-field").clickable(role = Role.Button) { open = !open }.padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                mark()
                Text(category?.name ?: lang.t("common.others"), Modifier.weight(1f), style = p.ui(15).copy(color = p.inkColor), maxLines = 1)
                Icon(Icons.Outlined.ExpandMore, null, tint = p.mutedColor, modifier = Modifier.size(18.dp).rotate(if (open) 0f else -90f))
            }
            if (open) {
                val pick = { id: String? -> change(form.copy(goalId = id)); open = false }
                TreeRow(lang.t("common.others"), chosen == null, indent = false, onClick = { pick(null) }) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(p.mutedColor))
                }
                // An achieved category takes no new work, but stays for a task that already
                // belongs to it, so editing can't silently strip it.
                for (c in world.categories.filter { !it.isAchieved || category?.id == it.id }) {
                    TreeRow(c.name, chosen?.id == c.id, indent = false, onClick = { pick(c.id) }) {
                        GoalMark(c.icon, p.goal(world.colorSlot(c)), size = 15.dp, dot = 9.dp)
                    }
                }
                Row(
                    Modifier.fillMaxWidth().hairlineTop(p).clickable(role = Role.Button) { adding = !adding }.padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.Add, null, tint = p.accentColor, modifier = Modifier.size(15.dp))
                    Text(lang.t("plans.newCategory"), style = p.ui(14, FontWeight.Medium).copy(color = p.accentColor))
                }
                if (adding) NewCategoryField(Modifier.padding(horizontal = 10.dp).padding(bottom = 10.dp)) { id ->
                    adding = false
                    pick(id)
                }
            }
        }
    }
}

@Composable
private fun TreeRow(text: String, on: Boolean, indent: Boolean, onClick: () -> Unit, mark: @Composable () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().hairlineTop(p).background(if (on) p.accentSoft else p.bgColor)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(start = if (indent) 34.dp else 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) { mark() }
        Text(text, Modifier.weight(1f), style = p.ui(14, if (on) FontWeight.SemiBold else FontWeight.Normal).copy(color = if (on) p.accentColor else p.inkColor), maxLines = 1)
        if (on) Icon(Icons.Outlined.Check, null, tint = p.accentColor, modifier = Modifier.size(16.dp))
    }
}

private fun Modifier.hairlineTop(p: Palette): Modifier = drawBehind {
    drawRect(p.lineColor, size = androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx()))
}

/** Time, dates, deadline, carrying over and Quick add: folded behind one row that names what
 *  is set in it, so a set value is never out of sight. */
@Composable
private fun Advanced(form: TaskForm, change: (TaskForm) -> Unit) {
    val p = LocalPalette.current
    val lang = LocalLang.current
    val world = LocalWorld.current
    var open by remember { mutableStateOf(false) }
    val oneOff = !form.repeats && !form.presetMode
    val set = buildList {
        if (!form.noDay && form.hasTime) add(form.time)
        if (form.repeats && form.startDate.isNotEmpty() && form.startDate > world.today) add(lang.t("manage.fromDate", mapOf("date" to lang.shortDate(form.startDate))))
        if (form.repeats && form.endDate.isNotEmpty()) add(lang.t("manage.untilDate", mapOf("date" to lang.shortDate(form.endDate))))
        if (oneOff && form.deadline.isNotEmpty()) add(lang.t("mark.due", mapOf("date" to lang.shortDate(form.deadline))))
        if (!form.repeats && !form.noDay && form.carryOver) add(lang.t("task.sumCarry"))
        if (!form.repeats && !form.presetMode && form.saveAsPreset) add(lang.t("task.sumQuick"))
    }
    Column {
        Row(
            Modifier.fillMaxWidth().hairlineTop(p).clickable(role = Role.Button) { open = !open }.padding(vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(lang.t("task.advanced"), style = p.ui(15, FontWeight.Medium).copy(color = p.inkColor))
            if (set.isNotEmpty() && !open) Text("· " + set.joinToString(" · "), Modifier.weight(1f), style = p.ui(13).copy(color = p.mutedColor), maxLines = 1)
            else Spacer(Modifier.weight(1f))
            Icon(Icons.Outlined.ExpandMore, null, tint = p.mutedColor, modifier = Modifier.size(18.dp).rotate(if (open) 0f else -90f))
        }
        if (open) Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            if (!form.noDay) TimeField(form, change)
            if (form.repeats) DatesField(form, change)
            if (oneOff) DeadlineField(form, change)
            if (!form.repeats) {
                Column {
                    // A task with no day already waits until it is done.
                    if (!form.noDay) ToggleRow(lang.t("task.keepUntilComplete"), form.carryOver, { change(form.copy(carryOver = it)) })
                    if (!form.presetMode && world.goal(form.goalId)?.isMission != true) ToggleRow(lang.t("task.saveAsPreset"), form.saveAsPreset, { change(form.copy(saveAsPreset = it)) })
                }
            }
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
