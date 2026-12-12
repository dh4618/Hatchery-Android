package io.github.dh4618.hatchery.core

// What is kept for tasks and goals. The field names and meanings are the prototype's,
// which is what lets the parity fixtures read straight into these. Each type reads field by
// field (see Json.kt): a field of the wrong type is treated as absent, and empty strings in
// `time`, `goalId` and the dates are read as absent too. A record with no id is not a record
// and reads as null.
//
// Written back out, an absent optional is left out rather than written as null.

/** A task on one day. `carryOver` is "keep until complete": it moves forward until done.
 *  `goalId` is its category, or the mission it is part of (Missions.kt). */
data class OneOffTask(
    val id: String,
    val name: String,
    val time: String? = null,
    val goalId: String? = null,
    val carryOver: Boolean = false,
    /** When it must be done by, if anything. Not the day it is on, which is when it is planned for. */
    val deadline: DateKey? = null,
    /** The day it first went on a list with no day (a mission or Someday), for a task that came
     *  from one; it goes back there if its day passes undone (Missions.kt). */
    val addedOn: DateKey? = null,
    /** Ticked straight from a list rather than planned: done today, but not one of today's
     *  tasks, so it counts neither way towards the all-done chest. */
    val fromList: Boolean = false,
) {
    /** As it was written before missions, with the new fields only when they say something. */
    fun toJson(): JsonObject = buildMap {
        put("id", id); put("name", name)
        time?.let { put("time", it) }
        goalId?.let { put("goalId", it) }
        put("carryOver", carryOver)
        deadline?.let { put("deadline", it) }
        addedOn?.let { put("addedOn", it) }
        if (fromList) put("fromList", true)
    }

    companion object {
        fun read(v: Any?): OneOffTask? {
            val o = asObject(v) ?: return null
            val id = o.string("id") ?: return null
            return OneOffTask(
                id, o.string("name") ?: "", o.nonEmptyString("time"), o.nonEmptyString("goalId"), o.truthy("carryOver"),
                o.nonEmptyString("deadline"), o.nonEmptyString("addedOn"), o.truthy("fromList"),
            )
        }
    }
}

/** A repeating task. An absent `freq` means weekly, so templates stored before monthly
 *  existed need no migration. */
data class RepeatingTask(
    val id: String,
    val name: String,
    val time: String? = null,
    val goalId: String? = null,
    val freq: String? = null,
    /** Weekdays, 0 = Sunday. Absent or empty means every day. */
    val days: List<Int>? = null,
    /** Dates of the month. Absent or empty means the 1st. */
    val monthDays: List<Int>? = null,
    val createdDate: DateKey? = null,
    val endDate: DateKey? = null,
) {
    val isMonthly: Boolean get() = freq == "monthly"

    /** The dates of the month it falls on; the 1st if none are stored. */
    val monthDaysOrFirst: List<Int> get() = monthDays?.takeIf { it.isNotEmpty() } ?: listOf(1)

    /** Whether it falls on a date, by its own schedule alone: inside its start and end dates,
     *  and on one of its weekdays or dates of the month. Whether it was skipped that one day
     *  is recorded on the day, and is the caller's to check.
     *
     *  A monthly date the month does not have falls back to the month's last day, so "the
     *  31st" still happens in February instead of being silently skipped that month. */
    fun repeatsOn(date: DateKey): Boolean {
        if (createdDate != null && createdDate > date) return false
        if (endDate != null && date > endDate) return false
        if (isMonthly) {
            val dom = Dates.dayOfMonth(date)
            val last = Dates.daysInMonth(date)
            return monthDaysOrFirst.any { it == dom || (it > last && dom == last) }
        }
        val active = days?.takeIf { it.isNotEmpty() } ?: Schedule.allDays
        return Dates.weekday(date) in active
    }

    fun toJson(): JsonObject = buildMap {
        put("id", id); put("name", name)
        time?.let { put("time", it) }
        goalId?.let { put("goalId", it) }
        freq?.let { put("freq", it) }
        days?.let { put("days", it) }
        monthDays?.let { put("monthDays", it) }
        createdDate?.let { put("createdDate", it) }
        endDate?.let { put("endDate", it) }
    }

    companion object {
        fun read(v: Any?): RepeatingTask? {
            val o = asObject(v) ?: return null
            val id = o.string("id") ?: return null
            return RepeatingTask(
                id = id,
                name = o.string("name") ?: "",
                time = o.nonEmptyString("time"),
                goalId = o.nonEmptyString("goalId"),
                freq = o.string("freq"),
                days = o.lossy("days", ::wholeNumber),
                monthDays = o.lossy("monthDays", ::wholeNumber),
                createdDate = o.nonEmptyString("createdDate"),
                endDate = o.nonEmptyString("endDate"),
            )
        }
    }
}

/** A template for a task with no schedule, put on a day with one tap. */
data class Preset(
    val id: String,
    val name: String,
    val time: String? = null,
    val goalId: String? = null,
    val carryOver: Boolean = false,
) {
    fun toJson(): JsonObject = buildMap {
        put("id", id); put("name", name)
        time?.let { put("time", it) }
        goalId?.let { put("goalId", it) }
        put("carryOver", carryOver)
    }

    companion object {
        fun read(v: Any?): Preset? {
            val o = asObject(v) ?: return null
            val id = o.string("id") ?: return null
            return Preset(id, o.string("name") ?: "", o.nonEmptyString("time"), o.nonEmptyString("goalId"), o.truthy("carryOver"))
        }
    }
}

/** One day of the log: the tasks put on it, what was ticked (by value — unticking writes
 *  `false` rather than deleting the entry), and the repeats skipped that day. `tickedOn` is
 *  the day each tick was made: the day its star counts toward under the daily limit
 *  (DailyStars.kt). A tick saved before the limit has none. */
data class Day(
    val oneOff: List<OneOffTask> = emptyList(),
    val completed: Map<String, Boolean> = emptyMap(),
    val removedRecurring: List<String> = emptyList(),
    val tickedOn: Map<String, DateKey> = emptyMap(),
) {
    fun isDone(taskId: String): Boolean = completed[taskId] == true

    /** As it was written before the limit, with `tickedOn` only when there is something in it. */
    fun toJson(): JsonObject = buildMap {
        put("oneOff", oneOff.map { it.toJson() })
        put("completed", completed)
        put("removedRecurring", removedRecurring)
        if (tickedOn.isNotEmpty()) put("tickedOn", tickedOn)
    }

    companion object {
        fun read(v: Any?): Day? {
            val o = asObject(v) ?: return null
            val ticks = asObject(o["completed"])?.mapValues { truthy(it.value) } ?: emptyMap()
            val on = asObject(o["tickedOn"])?.mapNotNull { (k, d) -> (d as? String)?.takeIf { it.isNotEmpty() }?.let { k to it } }?.toMap()
            return Day(
                oneOff = o.lossy("oneOff", OneOffTask::read) ?: emptyList(),
                completed = ticks,
                removedRecurring = o.lossy("removedRecurring") { it as? String } ?: emptyList(),
                tickedOn = on ?: emptyMap(),
            )
        }

        /** A whole log, `{date: day}`; the days that do not read are dropped. */
        fun readLog(v: Any?): Map<DateKey, Day> {
            val o = asObject(v) ?: return emptyMap()
            val out = LinkedHashMap<DateKey, Day>()
            for ((k, d) in o) read(d)?.let { out[k] = it }
            return out
        }
    }
}

data class Goal(
    val id: String,
    val name: String,
    /** "project" can be achieved; anything else, including absent, is "ongoing". */
    val kind: String? = null,
    val achievedDate: DateKey? = null,
    /** A colour chosen by hand. Absent means the goal's place in the list. */
    val colorSlot: Int? = null,
    val icon: String? = null,
    /** For a mission (`kind` "project"): the category it sits under, if any. */
    val parentId: String? = null,
    /** For a mission: when it must be finished by, if anything. */
    val deadline: DateKey? = null,
    /** The colour it wears, of Goals.COLOR_SLOTS: given when a category is made, and written
     *  once on one from before, so it never moves. Takes the place of `colorSlot`, which
     *  counted in fives. */
    val color: Int? = null,
) {
    /** Durable: the date is what drives the achieved badge, so an achievement survives tasks
     *  added under the goal later. */
    val isAchieved: Boolean get() = achievedDate != null

    /** Only a project can be achieved. Absent means ongoing, so goals stored before kinds
     *  existed keep behaving as categories. */
    val isProject: Boolean get() = kind == "project"

    fun toJson(): JsonObject = buildMap {
        put("id", id); put("name", name)
        kind?.let { put("kind", it) }
        achievedDate?.let { put("achievedDate", it) }
        colorSlot?.let { put("colorSlot", it) }
        icon?.let { put("icon", it) }
        parentId?.let { put("parentId", it) }
        deadline?.let { put("deadline", it) }
        color?.let { put("color", it) }
    }

    companion object {
        fun read(v: Any?): Goal? {
            val o = asObject(v) ?: return null
            val id = o.string("id") ?: return null
            return Goal(
                id, o.string("name") ?: "", o.string("kind"), o.nonEmptyString("achievedDate"), o.int("colorSlot"),
                o.nonEmptyString("icon"), o.nonEmptyString("parentId"), o.nonEmptyString("deadline"), o.int("color"),
            )
        }
    }
}
