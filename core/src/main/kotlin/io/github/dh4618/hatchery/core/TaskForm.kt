package io.github.dh4618.hatchery.core

// The add/edit task form, as data: what it starts with, and what saving it produces.
//
// The screen keeps a TaskForm and edits its fields; saving asks `outcome` what that means —
// a repeat, a preset, or a task on a day with perhaps a preset alongside — and the app saves
// whatever comes back.

data class TaskForm(
    val mode: Mode,
    /** Editing a template — a repeat or a preset, opened from a goal's page — rather than a
     *  day's task. Only a one-off can be a preset, so here it means "this is a preset". */
    val presetMode: Boolean,
    /** The repeats switch is hidden. */
    val lockRepeats: Boolean,
    /** The day a one-off task is for. */
    val date: DateKey,
    val id: String?,
    val name: String,
    val repeats: Boolean,
    val hasTime: Boolean,
    /** "HH:mm". */
    val time: String,
    val goalId: String?,
    /** "weekly" or "monthly". */
    val freq: String,
    val days: List<Int>,
    val monthDays: List<Int>,
    /** Blank means today. */
    val startDate: DateKey,
    /** Blank means no end. */
    val endDate: DateKey,
    val saveAsPreset: Boolean,
    val carryOver: Boolean,
    /** A one-off with no day: it waits in its mission, or in Someday (Missions.kt).
     *  Keep-until-complete means nothing then — it already waits until done. */
    val noDay: Boolean = false,
    /** When it must be done by; blank for none. One-offs only. */
    val deadline: DateKey = "",
    /** Kept as they were when editing: the day it first went on a list, and whether it was
     *  ticked straight from one. */
    val addedOn: DateKey? = null,
    val fromList: Boolean = false,
) {
    enum class Mode { ADD, EDIT }

    /** What saving produces. */
    sealed interface Outcome {
        data class Repeating(val task: RepeatingTask) : Outcome
        data class OfPreset(val preset: Preset) : Outcome
        /** A task on a day, and the preset saved alongside it if that was asked for. */
        data class Task(val task: OneOffTask, val on: DateKey, val alsoPreset: Preset?) : Outcome
        /** A task with no day, waiting in its mission or Someday. */
        data class Undated(val task: UndatedTask) : Outcome
    }

    /** Whether the save button does anything: a name, and a repeat that does not end before
     *  it starts. */
    val canSave: Boolean get() = outcome("0000-00-00") { "" } != null

    /** What saving means, or null when it is not fit to save. `newId` mints ids for anything
     *  new. */
    fun outcome(today: DateKey, newId: () -> String): Outcome? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val whenTime = if (hasTime) time else null
        val ownId = { if (mode == Mode.ADD) newId() else (id ?: newId()) }

        if (repeats) {
            val weekdays = days.ifEmpty { Schedule.allDays }
            val start = startDate.ifEmpty { today }
            val end = endDate.ifEmpty { null }
            if (end != null && end < start) return null
            val monthly = freq == "monthly"
            // An empty grid falls back to the start date's own day, rather than refusing to
            // save and leaving a button that does nothing.
            val dates = if (monthly) monthDays.ifEmpty { listOf(Dates.dayOfMonth(start)) }.sorted() else emptyList()
            return Outcome.Repeating(
                RepeatingTask(ownId(), trimmed, whenTime, goalId, if (monthly) "monthly" else "weekly", weekdays, dates, start, end),
            )
        }
        if (presetMode) return Outcome.OfPreset(Preset(ownId(), trimmed, whenTime, goalId, carryOver))
        val taskId = ownId()
        val due = deadline.ifEmpty { null }
        if (noDay) return Outcome.Undated(UndatedTask(taskId, trimmed, goalId, due, addedOn ?: today))
        val task = OneOffTask(taskId, trimmed, whenTime, goalId, carryOver, due, addedOn, fromList)
        val preset = if (saveAsPreset) Preset(newId(), trimmed, whenTime, goalId, carryOver) else null
        return Outcome.Task(task, date, preset)
    }

    /** The weekday chips and the date grid both keep at least one selection: a repeat that
     *  matches nothing would just be an invisible task. */
    fun togglingWeekday(weekday: Int): TaskForm = copy(days = toggle(days, weekday))
    fun togglingMonthDay(monthDay: Int): TaskForm = copy(monthDays = toggle(monthDays, monthDay))

    /** Fills the form from a preset — the quick-add row. */
    fun using(preset: Preset): TaskForm =
        copy(name = preset.name, hasTime = preset.time != null, time = preset.time ?: time, carryOver = preset.carryOver)

    companion object {
        /** A new task. Switching to monthly while looking at the 1st already means the 1st. */
        fun adding(
            goalId: String? = null,
            repeats: Boolean = false,
            presetMode: Boolean = false,
            lockRepeats: Boolean = false,
            date: DateKey,
            today: DateKey,
            noDay: Boolean = false,
        ) = TaskForm(
            Mode.ADD, presetMode, lockRepeats, date, null, "", repeats, false, "09:00", goalId,
            "weekly", Schedule.allDays, listOf(Dates.dayOfMonth(date)), today, "", false, false, noDay,
        )

        /** An existing task, repeat or preset, as the form shows it. */
        fun editing(task: TaskInstance, presetMode: Boolean = false, date: DateKey): TaskForm {
            val r = task.repeating
            return TaskForm(
                Mode.EDIT, presetMode, false, date, task.id, task.name, r != null, task.time != null,
                task.time ?: "09:00", task.goalId, if (r?.isMonthly == true) "monthly" else "weekly",
                r?.days ?: Schedule.allDays, r?.monthDaysOrFirst ?: listOf(1),
                r?.createdDate ?: "", r?.endDate ?: "", false, task.carryOver,
                deadline = task.deadline ?: "", addedOn = task.addedOn, fromList = task.fromList,
            )
        }

        /** A task with no day, as the form shows it. */
        fun editing(u: UndatedTask, today: DateKey): TaskForm =
            adding(goalId = u.goalId, date = today, today = today, noDay = true)
                .copy(mode = Mode.EDIT, id = u.id, name = u.name, deadline = u.deadline ?: "", addedOn = u.addedOn)

        fun editing(r: RepeatingTask, date: DateKey): TaskForm = editing(TaskInstance.of(r), presetMode = true, date = date)

        fun editing(p: Preset, date: DateKey): TaskForm =
            editing(TaskInstance.of(OneOffTask(p.id, p.name, p.time, p.goalId, p.carryOver)), presetMode = true, date = date)
                .copy(carryOver = p.carryOver)

        internal fun toggle(list: List<Int>, value: Int): List<Int> {
            val i = list.indexOf(value)
            if (i < 0) return list + value
            return if (list.size > 1) list.filterIndexed { j, _ -> j != i } else list
        }
    }
}
