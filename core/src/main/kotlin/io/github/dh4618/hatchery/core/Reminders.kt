package io.github.dh4618.hatchery.core

// When the streak reminder goes off: at 3pm, if a streak would end at midnight because nothing
// has been ticked today. No streak, no reminder: there is nothing to keep. The phone can't run
// this at 3pm itself, so the app asks it whenever the log changes and leaves one notification
// waiting for the answer. The iOS app's Reminders.swift, rule for rule.

object Reminders {
    /** The hour, by the phone's clock, the streak reminder goes off. */
    const val STREAK_HOUR = 15

    /** A reminder to leave waiting: the day it goes off, at STREAK_HOUR, and the streak it is
     *  about, as it will stand then. */
    data class StreakReminder(val day: DateKey, val streak: Int)

    /** The next streak reminder, or null for none.
     *  - Today already ticked: tomorrow, when today's streak would be the one at stake.
     *  - Nothing ticked today, before 3pm, with a streak running to yesterday: today.
     *  - Otherwise none: past 3pm today's has gone, and with no streak there is nothing to
     *    remind about. Ticking something later asks again, and gets tomorrow's. */
    fun nextStreak(days: Map<DateKey, Day>, today: DateKey, hour: Int): StreakReminder? {
        val streak = Streak.of(days, today)
        if (streak.includesToday) return StreakReminder(Dates.addDays(today, 1), streak.current)
        if (hour < STREAK_HOUR && streak.current > 0) return StreakReminder(today, streak.current)
        return null
    }

    // ---- missions (MissionExtras.kt has the rest) ----

    /** The hour, by the phone's clock, the deadline reminder goes off. */
    const val DEADLINE_HOUR = 9
    /** How many days before a mission's deadline it is mentioned. */
    const val MISSION_WARN_DAYS = 3
    /** The hour on Sunday the planning nudge goes off. */
    const val SUNDAY_HOUR = 18
    /** How far ahead to look for a deadline worth a reminder. */
    const val DEADLINE_HORIZON = 60

    /** A mission whose deadline is MISSION_WARN_DAYS away, with tasks left. */
    data class DueMission(val name: String, val deadline: DateKey, val left: Int)

    /** One morning's reminder: the tasks due that day, and the missions due in three. */
    data class Deadline(val day: DateKey, val tasks: List<String>, val missions: List<DueMission>)

    /** The next morning with something to say, at DEADLINE_HOUR: today's if that hour is still
     *  to come. A task counts on its deadline (the earlier of its own and its mission's) if it
     *  isn't done; a mission three days before its deadline, if it isn't achieved and has tasks
     *  left. One reminder a day at most, listing everything. Asked again on every change, so
     *  ticking a task takes it out. */
    fun nextDeadline(log: TaskLog, undated: List<UndatedTask>, goals: List<Goal>, hour: Int): Deadline? {
        val today = log.today
        val due = HashMap<DateKey, MutableList<String>>()
        for (date in log.dates) for (t in log.days.getValue(date).oneOff) {
            if (log.doneOn[t.id] != null) continue
            Missions.deadline(t.deadline, t.goalId, goals)?.let { due.getOrPut(it) { ArrayList() } += t.name }
        }
        for (u in undated) Missions.deadline(u.deadline, u.goalId, goals)?.let { due.getOrPut(it) { ArrayList() } += u.name }
        val warned = HashMap<DateKey, MutableList<DueMission>>()
        for (g in goals) {
            if (!g.isMission || g.isAchieved) continue
            val deadline = g.deadline ?: continue
            val (done, total) = Missions.progress(g.id, log, undated)
            if (total <= done) continue
            warned.getOrPut(Dates.addDays(deadline, -MISSION_WARN_DAYS)) { ArrayList() } += DueMission(g.name, deadline, total - done)
        }
        val first = if (hour < DEADLINE_HOUR) 0 else 1
        for (n in first..DEADLINE_HORIZON) {
            val day = Dates.addDays(today, n)
            val tasks = due[day].orEmpty()
            val missions = warned[day].orEmpty()
            if (tasks.isNotEmpty() || missions.isNotEmpty()) return Deadline(day, tasks, missions)
        }
        return null
    }

    /** The next Sunday evening, at SUNDAY_HOUR: today's if it is Sunday and the hour is still
     *  to come. */
    fun nextSunday(today: DateKey, hour: Int): DateKey {
        val w = Dates.weekday(today)
        if (w == 0) return if (hour < SUNDAY_HOUR) today else Dates.addDays(today, 7)
        return Dates.addDays(today, 7 - w)
    }
}
