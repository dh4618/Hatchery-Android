package io.github.dh4618.hatchery.core

// Consecutive days you did something. A day is active if you ticked anything at all; a day
// with nothing ticked ends the streak, whatever the reason.

data class Streak(
    /** Consecutive active days ending today, or ending yesterday if today has nothing ticked
     *  yet — an unfinished today is not a broken streak. */
    val current: Int,
    /** The best run ever recorded. */
    val longest: Int,
    /** Whether today already counts. */
    val includesToday: Boolean,
) {
    companion object {
        fun of(days: Map<DateKey, Day>, today: DateKey): Streak {
            val active = days.filter { it.value.completed.values.contains(true) }.keys
            val includesToday = today in active
            var cursor = if (includesToday) today else Dates.addDays(today, -1)
            var run = 0
            while (cursor in active) {
                run += 1
                cursor = Dates.addDays(cursor, -1)
            }
            // Calendar-adjacent days only: the log holds just the days you touched.
            var best = 0
            var length = 0
            var previous: DateKey? = null
            for (ds in active.sorted()) {
                length = if (previous != null && Dates.addDays(ds, -1) == previous) length + 1 else 1
                previous = ds
                best = maxOf(best, length)
            }
            return Streak(run, best, includesToday)
        }
    }
}
