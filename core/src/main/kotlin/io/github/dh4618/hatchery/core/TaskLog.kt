package io.github.dh4618.hatchery.core

// What the task log says: which tasks fall on a date, where a keep-until-complete task
// lives, and what is still outstanding under a goal. The iOS app's TaskLog, which ports the
// prototype's tasks.js. Stored days are walked in date order.

/** A task as a day shows it: a repeat that falls on the day, a task stored on it, or a
 *  keep-until-complete task carried onto it from the day it was stored on. */
data class TaskInstance(
    val id: String,
    val name: String,
    val time: String?,
    val goalId: String?,
    /** The repeat this is an occurrence of, if it is one. */
    val repeating: RepeatingTask?,
    val carryOver: Boolean,
    /** The day a carried task is stored on, when that is not the day showing it. */
    val carriedFrom: DateKey?,
    /** When it must be done by, if anything (its own; a mission's is added by `Missions`). */
    val deadline: DateKey? = null,
    /** Ticked straight from a list rather than planned for the day. */
    val fromList: Boolean = false,
    /** The day it first went on a list with no day, for a task that came from one. */
    val addedOn: DateKey? = null,
) {
    val isRecurring: Boolean get() = repeating != null

    /** Whether it is one of the day's own tasks for the all-done chest. A keep-until-complete
     *  task carried from an earlier day is not: it counted on its own day, and missing it once
     *  shouldn't cost every chest after. Nor is a task ticked straight from a list, which was
     *  never planned for the day. Neither blocks the chest nor helps reach its minimum. */
    val countsForChest: Boolean get() = carriedFrom == null && !fromList

    companion object {
        fun of(r: RepeatingTask) = TaskInstance(r.id, r.name, r.time, r.goalId, r, false, null)
        fun of(t: OneOffTask, carriedFrom: DateKey? = null) =
            TaskInstance(t.id, t.name, t.time, t.goalId, null, t.carryOver, carriedFrom, t.deadline, t.fromList, t.addedOn)
    }
}

/** A row of a goal's history: a one-off task, read on the day it was shown and ticked. */
data class HistoryRow(
    val task: OneOffTask,
    /** The day it was shown and ticked on — for a carried task, its home day. */
    val date: DateKey,
    /** The day it is stored on, which is what editing and deleting act on. */
    val sourceDate: DateKey,
    val completed: Boolean,
)

class TaskLog(val days: Map<DateKey, Day>, val recurring: List<RepeatingTask>, val today: DateKey) {
    /** The stored days, in date order. */
    val dates: List<DateKey> = days.keys.sorted()

    /** Which day each task was first ticked on. */
    val doneOn: Map<String, DateKey> = buildMap {
        for (ds in dates) for ((id, done) in days.getValue(ds).completed) if (done && id !in this) put(id, ds)
    }

    fun day(date: DateKey): Day = days[date] ?: Day()

    fun isDone(date: DateKey, taskId: String): Boolean = day(date).isDone(taskId)

    /** A keep-until-complete task lives on exactly one day: the day it was completed, or —
     *  while it is still unfinished — the later of today and the day it was planned for.
     *  Taking the later of the two is what lets you plan ahead. */
    fun homeDay(taskId: String, planned: DateKey? = null): DateKey {
        doneOn[taskId]?.let { return it }
        if (planned != null && planned > today) return planned
        return today
    }

    fun tasksOn(date: DateKey): List<TaskInstance> {
        val stored = day(date)
        val repeating = recurring
            .filter { it.id !in stored.removedRecurring && it.repeatsOn(date) }
            .map { TaskInstance.of(it) }
        val oneOff = stored.oneOff
            .filter { !it.carryOver || homeDay(it.id, planned = date) == date }
            .map { TaskInstance.of(it) }
        val carried = ArrayList<TaskInstance>()
        for (ds in dates) {
            if (ds == date) continue
            for (task in days.getValue(ds).oneOff) {
                if (task.carryOver && homeDay(task.id, planned = ds) == date) carried.add(TaskInstance.of(task, carriedFrom = ds))
            }
        }
        return repeating + oneOff + carried
    }

    /** Nothing outstanding under this goal: no repeating task still running, and every
     *  one-off ticked. A goal with no tasks at all counts as complete. */
    fun stepsComplete(goalId: String): Boolean {
        val running = recurring.any { it.goalId == goalId && (it.endDate == null || it.endDate >= today) }
        if (running) return false
        for (ds in dates) {
            for (task in days.getValue(ds).oneOff) {
                if (task.goalId != goalId) continue
                val home = if (task.carryOver) homeDay(task.id) else ds
                if (!day(home).isDone(task.id)) return false
            }
        }
        return true
    }

    /** Every one-off task that `belongs`, wherever it is stored, newest first. */
    fun history(belongs: (OneOffTask) -> Boolean): List<HistoryRow> {
        val rows = ArrayList<HistoryRow>()
        for (ds in dates) {
            for (task in days.getValue(ds).oneOff) {
                if (!belongs(task)) continue
                val home = if (task.carryOver) homeDay(task.id) else ds
                rows.add(HistoryRow(task, home, ds, day(home).isDone(task.id)))
            }
        }
        return rows.stableSorted { a, b -> a.date > b.date }
    }

    /** Ticks counted by value, not by key: unticking writes false rather than deleting the
     *  entry, so counting keys would pay you for work you undid. */
    val completedTotal: Int get() = days.values.sumOf { d -> d.completed.values.count { it } }

    /** Only a project can be achieved, and only once nothing under it is outstanding. */
    fun canAchieve(goal: Goal?): Boolean {
        if (goal == null || !goal.isProject || goal.isAchieved) return false
        return stepsComplete(goal.id)
    }
}
