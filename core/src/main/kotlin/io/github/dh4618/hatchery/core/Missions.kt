package io.github.dh4618.hatchery.core

// Missions, Someday and deadlines: the rules of the iOS repository's docs/missions/MISSIONS-PLAN.md.
//
// A mission is something you finish: Move flat, Japan trip. It is a goal of kind "project", the
// same record an achievable goal always was, so nothing is renamed or moved to make one; it
// gains an optional category (`parentId`) and an optional deadline. Goals of any other kind are
// categories: Fitness, Home.
//
// A task can have no day. It waits in its mission, or in Someday when it has none, until it is
// planned for a day or ticked. Waiting, it is never on a day's list, so it never stands between
// you and the all-done chest. Ticked straight from the list, it is done today and counts for the
// daily quest and the streak, but not for the chest either way.
//
// A task that came from a list, or that is part of a mission, goes back to the list when its day
// passes undone, marked "missed" — unless it is keep-until-complete, which carries on to the
// next day as it always has, at the top of Today ("From earlier"), counting for the chest only
// on its own day.
//
// A deadline is when something must be done by; a day is when it is planned for. A task's
// deadline, for its marks and its place in Up next, is the earlier of its own and its mission's.
//
// The iOS app has the same rules (HatcheryCore/.../Missions.swift), with the same names and numbers.

/** A task with no day: waiting in a mission (`goalId` is the mission's id) or in Someday
 *  (`goalId` is a category, or none). */
data class UndatedTask(
    val id: String,
    val name: String,
    val goalId: String? = null,
    val deadline: DateKey? = null,
    /** The day it first went on the list, which "waiting 3 wk" counts from. */
    val addedOn: DateKey? = null,
    /** The day it was planned for and not done, when it came back from one. */
    val missedOn: DateKey? = null,
) {
    fun toJson(): JsonObject = buildMap {
        put("id", id); put("name", name)
        goalId?.let { put("goalId", it) }
        deadline?.let { put("deadline", it) }
        addedOn?.let { put("addedOn", it) }
        missedOn?.let { put("missedOn", it) }
    }

    /** The task as it goes onto `date`'s list when planned for it. */
    fun plannedOn(date: DateKey): OneOffTask =
        OneOffTask(id, name, goalId = goalId, deadline = deadline, addedOn = addedOn ?: date)

    /** The task as it goes onto today when ticked straight from the list. */
    fun doneFromList(today: DateKey): OneOffTask = plannedOn(today).copy(fromList = true)

    companion object {
        fun read(v: Any?): UndatedTask? {
            val o = asObject(v) ?: return null
            val id = o.string("id") ?: return null
            return UndatedTask(
                id, o.string("name") ?: "", o.nonEmptyString("goalId"), o.nonEmptyString("deadline"),
                o.nonEmptyString("addedOn"), o.nonEmptyString("missedOn"),
            )
        }
    }
}

/** The task as it goes back to the list when planned for no day. */
fun OneOffTask.unplanned(today: DateKey): UndatedTask =
    UndatedTask(id, name, goalId, deadline, addedOn ?: today)

/** A mission: something you finish. Stored as kind "project", the kind an achievable goal always had. */
val Goal.isMission: Boolean get() = isProject

/** Something waiting on a list with no day: an undated task, or a task whose day passed undone
 *  and which went back to its list. */
data class Waiting(
    val id: String,
    val name: String,
    /** Its category, or its mission. */
    val goalId: String? = null,
    /** Its mission, when it is part of one. */
    val missionId: String? = null,
    /** The earlier of its own deadline and its mission's. */
    val deadline: DateKey? = null,
    val addedOn: DateKey? = null,
    val missedOn: DateKey? = null,
    /** The day it is still stored on, for a task that went back to the list from one; null for
     *  an undated task. */
    val storedOn: DateKey? = null,
)

/** How a deadline reads. */
sealed class DeadlineMark {
    /** More than `Missions.MARK_DAYS` away: "due Fri 11 Dec", plainly. */
    data class Later(val date: DateKey) : DeadlineMark()
    /** Within `Missions.MARK_DAYS`: "due in 3 days", in colour. */
    data class Soon(val days: Int) : DeadlineMark()
    data object Today : DeadlineMark()
    /** Passed: "overdue since Wed". */
    data class Overdue(val date: DateKey) : DeadlineMark()
}

/** What a mission's deadline asks of the tasks left. */
sealed class Pace {
    /** "about 1 every 2 days" */
    data class EveryDays(val days: Int) : Pace()
    /** "about 3 a day" */
    data class PerDay(val tasks: Int) : Pace()
    /** The deadline has passed. */
    data object Late : Pace()
}

object Missions {
    /** Deadline marks turn colour this many days before. */
    const val MARK_DAYS = 7
    /** "waiting 3 wk" shows once a task has waited longer than this. */
    const val WAITING_AFTER = 7
    /** A mission with nothing ticked or planned for this long is "quiet". */
    const val QUIET_AFTER = 7
    /** A keep-until-complete task carried this many days gets a gentle nudge. */
    const val NUDGE_AFTER = 7
    /** Plan today pre-ticks tasks due within this many days, and anything overdue. */
    const val SOON_DAYS = 4
    /** How many tasks Up next shows. */
    const val UP_NEXT_COUNT = 3
    /** The mission chest: a star per this many tasks, at least one, at most `CHEST_MAX`. */
    const val TASKS_PER_CHEST_STAR = 3
    const val CHEST_MAX = 5

    fun ids(goals: List<Goal>): Set<String> = goals.filter { it.isMission }.map { it.id }.toSet()

    /** The earlier of a task's own deadline and its mission's. */
    fun deadline(own: DateKey?, goalId: String?, goals: List<Goal>): DateKey? {
        val mission = goals.firstOrNull { it.id == goalId && it.isMission }?.deadline
        return if (own != null && mission != null) minOf(own, mission) else own ?: mission
    }

    /** Whether a task on a day goes back to its list when the day passes undone: one that came
     *  from a list, or is part of a mission — and is not keep-until-complete, which carries on
     *  instead. */
    fun returnsWhenMissed(t: OneOffTask, missions: Set<String>): Boolean =
        !t.carryOver && (t.addedOn != null || t.goalId?.let { it in missions } == true)

    /** Everything waiting, in Someday and in every mission not yet achieved: the undated tasks,
     *  and the tasks whose day passed undone. In no particular order; `ordered` orders them. */
    fun waiting(undated: List<UndatedTask>, log: TaskLog, goals: List<Goal>): List<Waiting> {
        val missions = ids(goals)
        val achieved = goals.filter { it.isMission && it.isAchieved }.map { it.id }.toSet()
        fun mission(goalId: String?) = goalId?.takeIf { it in missions }
        val out = ArrayList<Waiting>()
        for (t in undated) {
            if (t.goalId != null && t.goalId in achieved) continue
            out.add(Waiting(t.id, t.name, t.goalId, mission(t.goalId), deadline(t.deadline, t.goalId, goals), t.addedOn, t.missedOn, null))
        }
        for (date in log.dates) {
            if (date >= log.today) continue
            for (t in log.days.getValue(date).oneOff) {
                if (!returnsWhenMissed(t, missions) || log.doneOn[t.id] != null) continue
                if (t.goalId != null && t.goalId in achieved) continue
                out.add(Waiting(t.id, t.name, t.goalId, mission(t.goalId), deadline(t.deadline, t.goalId, goals), t.addedOn ?: date, date, date))
            }
        }
        return out
    }

    /** The last day anything in each mission was ticked, by mission id. */
    fun lastTicked(log: TaskLog, goals: List<Goal>): Map<String, DateKey> {
        val missions = ids(goals)
        val last = HashMap<String, DateKey>()
        for (date in log.dates) {
            for (t in log.days.getValue(date).oneOff) {
                val goal = t.goalId ?: continue
                if (goal !in missions) continue
                val done = log.doneOn[t.id] ?: continue
                last[goal] = maxOf(last[goal] ?: done, done)
            }
        }
        return last
    }

    /** Waiting tasks in Up next's order, closest deadline first:
     *
     *  1. tasks with a deadline (their own, or their mission's), soonest first — overdue ones
     *     are the soonest, so they lead;
     *  2. then tasks with no deadline: missed ones first, earliest missed first, then the
     *     longest waiting;
     *  3. ties go to the mission ticked least recently, so no mission is forgotten. */
    fun ordered(items: List<Waiting>, lastTicked: Map<String, DateKey>): List<Waiting> {
        fun tick(w: Waiting) = w.missionId?.let { lastTicked[it] } ?: ""
        return items.sortedWith(
            compareBy<Waiting> { if (it.deadline != null) 0 else 1 }
                .thenBy { it.deadline ?: "" }
                .thenBy { if (it.missedOn != null) 0 else 1 }
                .thenBy { it.missedOn ?: "" }
                .thenBy { it.addedOn ?: "~" }
                .thenBy { tick(it) }
                .thenBy { it.id },
        )
    }

    /** The first few of `ordered`, for the Day tab. */
    fun upNext(items: List<Waiting>, lastTicked: Map<String, DateKey>, count: Int = UP_NEXT_COUNT): List<Waiting> =
        ordered(items, lastTicked).take(count)

    fun days(from: DateKey, to: DateKey): Int = Dates.dayNumber(to) - Dates.dayNumber(from)

    fun mark(deadline: DateKey, today: DateKey): DeadlineMark {
        val left = days(today, deadline)
        return when {
            left < 0 -> DeadlineMark.Overdue(deadline)
            left == 0 -> DeadlineMark.Today
            left <= MARK_DAYS -> DeadlineMark.Soon(left)
            else -> DeadlineMark.Later(deadline)
        }
    }

    /** How long a task has waited, once that is longer than `WAITING_AFTER`; null before. */
    fun waited(since: DateKey?, today: DateKey): Int? {
        since ?: return null
        val n = days(since, today)
        return if (n > WAITING_AFTER) n else null
    }

    /** What finishing `left` tasks by `deadline` takes, counting today and the deadline's own
     *  day. Null with nothing left. */
    fun pace(left: Int, deadline: DateKey, today: DateKey): Pace? {
        if (left <= 0) return null
        val span = days(today, deadline) + 1
        return when {
            span <= 0 -> Pace.Late
            left > span -> Pace.PerDay((left + span - 1) / span)
            else -> Pace.EveryDays(span / left)
        }
    }

    /** A mission is quiet when nothing in it has been ticked, planned or added for `QUIET_AFTER`
     *  days, and nothing is planned from today on. A mission with nothing in it yet is not quiet. */
    fun isQuiet(missionId: String, log: TaskLog, undated: List<UndatedTask>): Boolean {
        var latest: DateKey? = null
        fun note(d: DateKey?) { if (d != null) latest = latest?.let { maxOf(it, d) } ?: d }
        for (date in log.dates) {
            for (t in log.days.getValue(date).oneOff) {
                if (t.goalId != missionId) continue
                if (date >= log.today && log.doneOn[t.id] == null) return false
                note(log.doneOn[t.id]); note(t.addedOn); note(minOf(date, log.today))
            }
        }
        for (t in undated) if (t.goalId == missionId) note(t.addedOn)
        val last = latest ?: return false
        return days(last, log.today) >= QUIET_AFTER
    }

    /** A mission's tasks done, out of all of them: those on days, and those waiting. */
    fun progress(missionId: String, log: TaskLog, undated: List<UndatedTask>): Pair<Int, Int> {
        var done = 0
        var total = 0
        for (date in log.dates) {
            for (t in log.days.getValue(date).oneOff) {
                if (t.goalId != missionId) continue
                total++
                if (log.doneOn[t.id] != null) done++
            }
        }
        total += undated.count { it.goalId == missionId }
        return done to total
    }

    /** Whether a keep-until-complete task carried from `from` gets its nudge on `date`: "Still
     *  here after a week. Move it to a mission or Someday?" */
    fun needsNudge(carriedFrom: DateKey, on: DateKey): Boolean = days(carriedFrom, on) >= NUDGE_AFTER

    /** Plan today: whether it shows, everything in its order, and which are ticked to start with. */
    data class PlanToday(val show: Boolean, val items: List<Waiting>, val preticked: Set<String>)

    /** Plan today shows when something is missed, due soon or overdue, or waiting long; overdue
     *  tasks and those due within `SOON_DAYS` start ticked. */
    fun planToday(items: List<Waiting>, lastTicked: Map<String, DateKey>, today: DateKey): PlanToday {
        val preticked = items.filter { w -> w.deadline?.let { days(today, it) <= SOON_DAYS } ?: false }.map { it.id }.toSet()
        val show = preticked.isNotEmpty() || items.any { it.missedOn != null || waited(it.addedOn, today) != null }
        return PlanToday(show, ordered(items, lastTicked), preticked)
    }

    /** What a mission's chest pays for `tasks` tasks done: a star per `TASKS_PER_CHEST_STAR`, at
     *  least one, at most `CHEST_MAX`. */
    fun chestStars(tasks: Int): Int = if (tasks <= 0) 0 else minOf(CHEST_MAX, maxOf(1, tasks / TASKS_PER_CHEST_STAR))

    // ---- moving people's data over, once ----

    /** A task to take off a day. */
    data class Removed(val date: DateKey, val taskId: String)

    /** What the conversion changes. Applying it and converting again changes nothing. */
    data class Conversion(
        /** Keep-until-complete tasks of missions, not done, off their days... */
        val removedTasks: List<Removed> = emptyList(),
        /** ...and onto their missions' lists, with presets of missions too. */
        val undated: List<UndatedTask> = emptyList(),
        /** Presets of missions, which became tasks on their lists. */
        val removedPresets: List<String> = emptyList(),
        /** Repeats of missions, moved to Others: a mission has no repeats. */
        val repeats: List<RepeatingTask> = emptyList(),
    ) {
        val isEmpty: Boolean get() = removedTasks.isEmpty() && undated.isEmpty() && removedPresets.isEmpty() && repeats.isEmpty()
    }

    /** Achievable goals are missions already. What changes for them:
     *
     *  - their keep-until-complete tasks not yet done become tasks with no day on their lists —
     *    the "some time" kind that blocked the chest — waiting from the day they were first added;
     *  - their "Ready to add" presets become tasks on their lists too;
     *  - their repeats move to Others.
     *
     *  Keep-until-complete tasks of categories are left as they are. Ids are kept, so two phones
     *  converting the same account write the same records. */
    fun converting(days: Map<DateKey, Day>, recurring: List<RepeatingTask>, presets: List<Preset>, goals: List<Goal>, today: DateKey): Conversion {
        val missions = ids(goals)
        val log = TaskLog(days, recurring, today)
        val removed = ArrayList<Removed>()
        val undated = ArrayList<UndatedTask>()
        for (date in log.dates) {
            for (t in days.getValue(date).oneOff) {
                if (!t.carryOver || t.goalId?.let { it in missions } != true || log.doneOn[t.id] != null) continue
                removed.add(Removed(date, t.id))
                undated.add(UndatedTask(t.id, t.name, t.goalId, t.deadline, t.addedOn ?: date))
            }
        }
        val removedPresets = ArrayList<String>()
        for (p in presets) {
            if (p.goalId?.let { it in missions } != true) continue
            removedPresets.add(p.id)
            undated.add(UndatedTask(p.id, p.name, p.goalId, addedOn = today))
        }
        val repeats = recurring.filter { r -> r.goalId?.let { it in missions } == true }.map { it.copy(goalId = null) }
        return Conversion(removed, undated, removedPresets, repeats)
    }
}

/** The tasks that count for the all-done chest: the day's own, not those carried from earlier
 *  days or ticked straight from a list (`TaskInstance.countsForChest`). */
fun Quest.chestTasks(tasks: List<TaskInstance>): List<TaskInstance> = tasks.filter { it.countsForChest }
