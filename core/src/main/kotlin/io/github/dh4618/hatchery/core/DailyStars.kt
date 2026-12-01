package io.github.dh4618.hatchery.core

// Stars before the daily quest, as the web app's game.js and the iOS app's DailyStars.swift
// have them.
//
// Before the quest (Quest.kt), every tick earned a star of its own, at most `Game.DAILY_STARS`
// a day, counted on the day it was ticked (`Day.tickedOn`); a tick saved before that was
// recorded has no day and no limit. Unticks after spending were owed back from coming days'
// limits (`debts`). Those stars are kept: ticks from before `questFrom` still count under these
// rules, and nothing from that day on does, because the quest pays for those.

internal val DATE_KEY = Regex("^\\d{4}-\\d{2}-\\d{2}$")

object DailyStars {
    /** How many completed ticks were ticked on each day, and how many have no day. */
    data class Counts(val untimed: Int, val byDay: Map<DateKey, Int>)

    fun counts(days: Map<DateKey, Day>): Counts {
        val byDay = HashMap<DateKey, Int>()
        var untimed = 0
        for (day in days.values) {
            for ((id, done) in day.completed) {
                if (!done) continue
                val on = day.tickedOn[id]
                if (!on.isNullOrEmpty()) byDay[on] = (byDay[on] ?: 0) + 1 else untimed += 1
            }
        }
        return Counts(untimed, byDay)
    }

    /** What ticks earned under the old rules, before the baseline: the ticks with no day, all
     *  of them, and each day's up to its limit, for days before the quest began. A day still to
     *  come earns nothing yet. */
    fun counted(days: Map<DateKey, Day>, game: Game, today: DateKey): Int {
        val c = counts(days)
        val from = game.questFrom
        return c.untimed + c.byDay.entries.sumOf { (d, n) ->
            if (d <= today && !(from != null && d >= from)) minOf(n, game.dailyLimit(d)) else 0
        }
    }
}

/** How many of `date`'s stars are taken back to pay a debt. A debt is dated the day it starts
 *  being paid; whatever one day can't take — more than a day's limit owed — carries on to the
 *  days after, one limit at a time. */
fun Game.takenBack(date: DateKey): Int {
    var pending = 0
    var at: DateKey? = null
    for (d in debts.keys.sorted()) {
        if (d > date) continue
        at?.let { pending = maxOf(0, pending - Game.DAILY_STARS * (Dates.dayNumber(d) - Dates.dayNumber(it))) }
        pending += debts.getValue(d)
        at = d
    }
    val from = at ?: return 0
    pending = maxOf(0, pending - Game.DAILY_STARS * (Dates.dayNumber(date) - Dates.dayNumber(from)))
    return minOf(Game.DAILY_STARS, pending)
}

fun Game.dailyLimit(date: DateKey): Int = Game.DAILY_STARS - takenBack(date)

/** Unticking a task from before the quest, after its star was spent, leaves the ticks having
 *  earned less than was spent. The balance stays at zero and the shortfall is let off. (It used
 *  to come off coming days' limits as a debt; the quest has no limit to take it from, and its
 *  own rewards are never taken back.) Null when nothing is owed, and before the hatchery has
 *  started. */
fun Game.settlingDebt(total: Int): Game? {
    if (baseline == null) return null
    val owed = spent - forgiven - stars(total).earned
    if (owed <= 0) return null
    return copy(forgiven = forgiven + owed)
}
