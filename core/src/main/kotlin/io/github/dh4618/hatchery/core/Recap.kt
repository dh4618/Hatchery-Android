package io.github.dh4618.hatchery.core

// What a week or a month came to, as the pet on the Progress tab reports it: the good news
// first. The scores and the misses are under it, in the report (Report.kt), and the two are
// counted from the same tasks, so they cannot disagree.
//
// Everything here is something that happened. Falling behind an earlier week is not mentioned;
// being ahead of one is.
//
// The iOS app has the same rules (Recap.swift), with the same names and numbers.

enum class PeriodKind { WEEK, MONTH }

/** The week or month the Progress tab shows: `offset` 0 is the one containing today, -1 the one
 *  before it. */
class Period(val kind: PeriodKind, offset: Int, today: DateKey) {
    val start: DateKey = start(kind, offset, today)
    val end: DateKey = Dates.addDays(start(kind, offset + 1, today), -1)
    val isCurrent: Boolean = today in start..end
    /** The last day counted: `end`, or today while the period is under way. Days after today
     *  haven't happened, so they are not misses. */
    val last: DateKey = minOf(end, today)

    val dates: List<DateKey> get() = Dates.range(start, last)

    /** What this one is compared with: the one before it, whole — or, while this one is under
     *  way, only as far as this one has got, so a Tuesday is not held against a full week. */
    val before: List<DateKey>
        get() {
            val first = if (kind == PeriodKind.WEEK) Dates.addDays(start, -7) else start(PeriodKind.MONTH, -1, start)
            val whole = Dates.range(first, Dates.addDays(start, -1))
            return if (isCurrent) whole.take(dates.size) else whole
        }

    private companion object {
        fun start(kind: PeriodKind, offset: Int, today: DateKey): DateKey {
            if (kind == PeriodKind.WEEK) return Dates.startOfWeek(Dates.addDays(today, offset * 7))
            val p = Dates.parse(today)
            val index = p.year * 12 + (p.month - 1) + offset
            return Dates.key(index / 12, index % 12 + 1, 1)
        }
    }
}

class Recap(
    val period: Period, log: TaskLog, goals: List<Goal>, presets: List<Preset>, undated: List<UndatedTask>, game: Game,
) {
    /** A mission, as far as it had got by the end of the period. */
    data class Mission(
        val goal: Goal,
        val done: Int,
        val total: Int,
        /** The day it was achieved, if that was in the period or before its end. */
        val finished: DateKey?,
    )

    /** The longest run of days with something ticked, reached in the period, and the best run
     *  before it. */
    data class Record(val days: Int, val was: Int)

    /** A day of the period: what was done on it, out of that and the repeats missed. A one-off
     *  has no schedule to miss, so it only ever adds. */
    data class DayFill(val date: DateKey, val done: Int, val total: Int) {
        val isFull: Boolean get() = total > 0 && done == total
    }

    data class Busiest(val date: DateKey, val count: Int)

    val report = Report(period.dates, log, goals, presets)
    /** Everything ticked in the period. */
    val ticked: Int = report.ticked
    /** How many more than the period before; null when not more, or when there was nothing then. */
    val more: Int? = Report(period.before, log, goals, emptyList()).ticked.let { earlier ->
        if (earlier > 0 && ticked > earlier) ticked - earlier else null
    }
    /** The period's days so far, in order. */
    val days: List<DayFill>
    /** The one day with the most done; null when days tie for it. */
    val busiest: Busiest?
    /** Missions achieved in the period, in the order they were. */
    val finished: List<Mission>
    /** The missions worked on in the period; while it is under way, every open one. */
    val missions: List<Mission>
    val record: Record? = record(log.days, period)
    /** Stars collected from the daily quest, its all-done bonus and mission chests. Days from
     *  before the quest began have none. */
    val stars: Int
    /** How much of the period's repeats were done; null with none due. */
    val percent: Int? = if (report.due > 0) Report.percent(report.done, report.due) else null
    /** Whether to offer today's list: a slow week, still under way, with something left today.
     *  Not a month: one day hardly moves it, and it would be offered for weeks. */
    val offersToday: Boolean =
        period.kind == PeriodKind.WEEK && period.isCurrent && (ticked == 0 || (percent != null && percent < SAYS_PERCENT_FROM)) &&
            log.tasksOn(log.today).any { !log.isDone(log.today, it.id) }

    init {
        val perDay = HashMap<DateKey, Int>()
        val missed = HashMap<DateKey, Int>()
        for (s in report.all) {
            for (r in s.repeats) r.dates.forEachIndexed { i, date -> (if (r.dots[i]) perDay else missed).merge(date, 1, Int::plus) }
            for (o in s.oneOffs) for (date in o.dates) perDay.merge(date, 1, Int::plus)
        }
        days = period.dates.map { date -> (perDay[date] ?: 0).let { DayFill(date, it, it + (missed[date] ?: 0)) } }
        val most = perDay.values.maxOrNull() ?: 0
        busiest = perDay.filter { it.value == most }.keys.singleOrNull()?.takeIf { most >= BUSIEST_FROM }?.let { Busiest(it, most) }

        val within = { d: DateKey -> d >= period.start && d <= period.last }
        val all = goals.filter { it.isMission }.map { g ->
            var done = 0
            var total = undated.count { it.goalId == g.id }
            var touched = false
            for (date in log.dates) for (t in log.day(date).oneOff) if (t.goalId == g.id) {
                total += 1
                val on = log.doneOn[t.id]
                if (on != null && on <= period.last) {
                    done += 1
                    if (within(on)) touched = true
                }
            }
            val finished = g.achievedDate?.takeIf { it <= period.last }
            val open = period.isCurrent && finished == null
            Mission(g, done, total, finished) to (touched || open || finished?.let(within) == true)
        }
        missions = all.filter { (m, shown) -> shown && m.total > 0 }.map { it.first }
        finished = all.map { it.first }.filter { it.finished?.let(within) == true }.sortedBy { it.finished }

        stars = game.claims.filterKeys(within).values.flatten().sumOf { at -> Quest.milestones.firstOrNull { it.at == at }?.stars ?: 0 } +
            game.bonus.count(within) * Quest.BONUS_STARS +
            goals.sumOf { g -> if (g.achievedDate?.let(within) == true) game.missionChests[g.id] ?: 0 else 0 }
    }

    companion object {
        /** A best run is news from this many days. */
        const val RECORD_FROM = 3
        /** A busiest day is worth naming from this many tasks. */
        const val BUSIEST_FROM = 3
        /** Repeats done at least this much are worth saying in words. */
        const val SAYS_PERCENT_FROM = 50

        /** The best run ever, if the period is when it passed the best before it. A first run
         *  beats nothing, so it is no record; nor is one later weeks merely carry on. */
        private fun record(days: Map<DateKey, Day>, period: Period): Record? {
            val active = days.filter { (date, day) -> date <= period.last && day.completed.values.contains(true) }.keys.sorted()
            var best = 0
            var found: Record? = null
            var i = 0
            while (i < active.size) {
                var n = 1
                while (i + n < active.size && active[i + n] == Dates.addDays(active[i], n)) n += 1
                if (best > 0 && n > best && n >= RECORD_FROM && Dates.addDays(active[i], best) >= period.start) found = Record(n, best)
                best = maxOf(best, n)
                i += n
            }
            return found
        }
    }
}
