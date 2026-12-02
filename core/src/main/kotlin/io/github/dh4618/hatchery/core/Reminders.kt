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
}
