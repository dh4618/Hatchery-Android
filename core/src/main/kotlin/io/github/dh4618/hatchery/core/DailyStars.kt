package io.github.dh4618.hatchery.core

// The daily limit, as the web app's game.js and the iOS app's DailyStars.swift have it.
//
// A day can earn at most `Game.DAILY_STARS`. A tick earns its star on the day it was ticked —
// not the day its task is on — so catching up on last week, or ticking tomorrow's tasks today,
// still earns no more than the limit today. `Day.tickedOn` says which day that was. A tick
// saved before that was recorded has no day, and counts as it always did, with no limit:
// nobody's stars drop because the limit arrived.
//
// Unticking takes the star back. When there is no star to take — they have been spent — the
// debt comes off a coming day's limit instead (`Game.settlingDebt`), so a tick, a spend and an
// untick can't make a star out of nothing, and the balance never goes below zero.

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

    /** What the ticks have earned before the baseline: the ticks with no day, all of them, and
     *  each day's up to its limit. A day still to come earns nothing yet. */
    fun counted(days: Map<DateKey, Day>, game: Game, today: DateKey): Int {
        val c = counts(days)
        return c.untimed + c.byDay.entries.sumOf { (d, n) -> if (d <= today) minOf(n, game.dailyLimit(d)) else 0 }
    }

    /** Where today stands: stars earned against today's limit, how many were ticked (more than
     *  the limit earns nothing more), and what is taken back today and tomorrow. */
    data class Today(
        val earned: Int,
        val ticked: Int,
        val limit: Int,
        val max: Int,
        val takenBack: Int,
        val tomorrowLimit: Int,
    ) {
        /** Whether the next tick today earns a star. */
        val earnsMore: Boolean get() = ticked < limit
        val isFull: Boolean get() = limit > 0 && earned >= limit
    }

    fun today(days: Map<DateKey, Day>, game: Game, today: DateKey): Today {
        val ticked = counts(days).byDay[today] ?: 0
        val limit = game.dailyLimit(today)
        return Today(minOf(ticked, limit), ticked, limit, Game.DAILY_STARS, game.takenBack(today), game.dailyLimit(Dates.addDays(today, 1)))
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

/** When the ticks have earned less than was spent — a task unticked after its star was spent —
 *  the balance stays at zero and the shortfall comes off tomorrow's limit instead, carrying on
 *  past tomorrow if it is more than a day's worth. Null when nothing is owed, and before the
 *  hatchery has started. */
fun Game.settlingDebt(total: Int, today: DateKey): Game? {
    val base = baseline ?: return null
    val owed = spent - forgiven - maxOf(0, total - base)
    if (owed <= 0) return null
    val tomorrow = Dates.addDays(today, 1)
    val next = (debts + (tomorrow to (debts[tomorrow] ?: 0) + owed)).toSortedMap().toMap()
    return copy(forgiven = forgiven + owed, debts = next)
}
