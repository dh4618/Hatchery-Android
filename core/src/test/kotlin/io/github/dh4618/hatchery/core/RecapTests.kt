package io.github.dh4618.hatchery.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// What the pet on the Progress tab reports (Recap.kt): the iOS app's RecapTests.swift, case for
// case.

private const val TODAY: DateKey = "2026-12-24" // a Thursday
private fun day(n: Int): DateKey = Dates.addDays(TODAY, n)

private fun recap(
    days: Map<DateKey, Day>, kind: PeriodKind = PeriodKind.WEEK, offset: Int = 0, recurring: List<RepeatingTask> = emptyList(),
    goals: List<Goal> = emptyList(), undated: List<UndatedTask> = emptyList(), game: Game = Game(),
) = Recap(Period(kind, offset, TODAY), TaskLog(days, recurring, TODAY), goals, emptyList(), undated, game)

/** A day with `n` one-off tasks ticked on it. */
private fun ticked(date: DateKey, n: Int, goal: String? = null): Pair<DateKey, Day> {
    val tasks = (0 until n).map { OneOffTask("$date-$it", "Task $it", goalId = goal) }
    return date to Day(oneOff = tasks, completed = tasks.associate { it.id to true })
}

private fun did(vararg ids: String) = Day(completed = ids.associateWith { true })

class PeriodTests {
    @Test fun aWeekRunsFromMondayAndStopsAtToday() {
        val p = Period(PeriodKind.WEEK, 0, TODAY)
        assertEquals(listOf("2026-12-21", TODAY, "2026-12-27"), listOf(p.start, p.last, p.end))
        assertTrue(p.isCurrent)
        assertEquals(listOf("2026-12-14", "2026-12-15", "2026-12-16", "2026-12-17"), p.before, "as far as this one has got")
        val past = Period(PeriodKind.WEEK, -1, TODAY)
        assertEquals(listOf("2026-12-14", "2026-12-20", "2026-12-20"), listOf(past.start, past.last, past.end))
        assertFalse(past.isCurrent)
        assertEquals(7, past.before.size)
    }

    @Test fun aMonthCrossesTheYear() {
        val p = Period(PeriodKind.MONTH, -12, "2026-01-31")
        assertEquals(listOf("2025-01-01", "2025-01-31"), listOf(p.start, p.end))
        assertEquals("2024-12-01", p.before.first())
        assertEquals(28, Period(PeriodKind.MONTH, 0, "2026-03-31").before.size, "February has no 31st")
    }
}

class RecapTests {
    @Test fun moreIsOnlySaidWhenItIs() {
        assertEquals(3, recap(mapOf(ticked(day(-1), 5), ticked(day(-8), 2))).more)
        assertNull(recap(mapOf(ticked(day(-1), 2), ticked(day(-8), 5))).more, "fewer is not mentioned")
        assertNull(recap(mapOf(ticked(day(-1), 2))).more, "nothing to compare with")
        assertNull(recap(mapOf(ticked(day(-1), 2), ticked(day(-5), 9))).more, "last Saturday is later than this week has got")
    }

    @Test fun theBusiestDayIsOneDay() {
        assertEquals(Recap.Busiest(day(-2), 4), recap(mapOf(ticked(day(-2), 4), ticked(day(-1), 3))).busiest)
        assertNull(recap(mapOf(ticked(day(-2), 4), ticked(day(-1), 4))).busiest)
        assertNull(recap(mapOf(ticked(day(-2), 2), ticked(day(-1), 1))).busiest)
    }

    @Test fun missionsFinishedInThePeriodAreCelebrated() {
        val goals = listOf(
            Goal("b", "Renew passport", kind = "project", achievedDate = day(0)),
            Goal("a", "Plant the bulbs", kind = "project", achievedDate = day(-1)),
            Goal("c", "Old", kind = "project", achievedDate = day(-10)),
            Goal("d", "Repaint the hall", kind = "project"),
            Goal("e", "Empty", kind = "project"),
        )
        val days = mapOf(ticked(day(-10), 2, "c"), ticked(day(-1), 4, "a"), ticked(day(0), 1, "b"), ticked(day(-9), 1, "d"))
        val undated = listOf(UndatedTask("u", "Buy paint", goalId = "d"))
        val week = recap(days, goals = goals, undated = undated)
        assertEquals(listOf("a", "b"), week.finished.map { it.goal.id })
        assertEquals(4, week.finished.first().done)
        assertEquals(listOf("b", "a", "d"), week.missions.map { it.goal.id }, "worked on, or still open; nothing in it, nothing to show")
        assertEquals(1 to 2, week.missions.last().let { it.done to it.total })

        val earlier = recap(days, offset = -1, goals = goals, undated = undated)
        assertEquals(listOf("c"), earlier.finished.map { it.goal.id })
        assertEquals(listOf("c", "d"), earlier.missions.map { it.goal.id }, "as things stood then")
    }

    @Test fun aLongestStreakIsNewsTheWeekItIsReached() {
        // Three days in early December, then every day from the 19th.
        val days = mutableMapOf(ticked("2026-12-01", 1), ticked("2026-12-02", 1), ticked("2026-12-03", 1))
        for (n in -5..0) days += ticked(day(n), 1)
        assertEquals(Recap.Record(6, 3), recap(days).record)
        assertNull(recap(days, offset = -1).record, "two days in, last week")

        // Passed the week before: this week only carries it on.
        for (n in -9..-6) days += ticked(day(n), 1)
        assertNull(recap(days).record)
        assertEquals(Recap.Record(6, 3), recap(days, offset = -1).record)
        assertEquals(Recap.Record(10, 3), recap(days, PeriodKind.MONTH).record)
    }

    @Test fun aFirstStreakIsNoRecord() {
        assertNull(recap(mapOf(ticked(day(-2), 1), ticked(day(-1), 1), ticked(day(0), 1))).record)
    }

    @Test fun aDayFillsWithWhatWasDoneOnIt() {
        val run = RepeatingTask("run", "Run", freq = "weekly", days = listOf(1, 3), createdDate = day(-20))
        val water = RepeatingTask("water", "Water", freq = "weekly", days = Schedule.allDays, createdDate = day(-20))
        val read = RepeatingTask("read", "Read", freq = "weekly", days = listOf(4), createdDate = day(-20))
        val days = mapOf(day(-3) to did("run", "water"), day(-2) to did("water"), day(-1) to did("run", "water"), day(0) to did("read"))
        val r = recap(days, recurring = listOf(run, water, read))
        assertEquals(
            listOf(Recap.DayFill(day(-3), 2, 2), Recap.DayFill(day(-2), 1, 1), Recap.DayFill(day(-1), 2, 2), Recap.DayFill(day(0), 1, 2)), r.days,
            "today has water to go; days to come have not come",
        )
        assertEquals(listOf(true, true, true, false), r.days.map { it.isFull })
        val oneOffs = recap(mapOf(ticked(day(-2), 3)), recurring = listOf(water)).days
        assertEquals(Recap.DayFill(day(-2), 3, 4), oneOffs[1], "a one-off adds, and a missed repeat is still missed")
        assertFalse(recap(emptyMap()).days.any { it.isFull }, "nothing to do is not everything done")
        assertEquals(86, r.percent, "6 of 7")
        assertEquals(6, r.ticked)
        assertEquals(listOf(day(-3), day(-1)), r.report.others?.repeats?.first { it.id == "run" }?.dates)
        assertFalse(r.offersToday)
    }

    @Test fun aSlowWeekOffersToday() {
        val water = listOf(RepeatingTask("water", "Water", freq = "weekly", days = Schedule.allDays, createdDate = day(-20)))
        assertTrue(recap(emptyMap(), recurring = water).offersToday)
        assertFalse(recap(emptyMap(), PeriodKind.MONTH, recurring = water).offersToday, "a month is not turned round today")
        assertFalse(recap(emptyMap(), offset = -1, recurring = water).offersToday, "last week is over")
        assertFalse(recap(emptyMap()).offersToday, "nothing left today to offer")
        assertFalse(recap(mapOf(day(0) to did("water")), recurring = water).offersToday, "today is done")
    }

    @Test fun starsAreCountedOnTheirDays() {
        val game = Game(
            claims = mapOf(day(-1) to listOf(1, 3), day(0) to listOf(1), day(-9) to listOf(1, 3, 5)), bonus = listOf(day(-1), day(-8)),
            missionChests = mapOf("m" to 2, "old" to 5),
        )
        val goals = listOf(
            Goal("m", "M", kind = "project", achievedDate = day(-1)), Goal("old", "Old", kind = "project", achievedDate = day(-40)),
        )
        assertEquals(1 + 2 + 1 + 1 + 2, recap(emptyMap(), goals = goals, game = game).stars)
        assertEquals(7 + 5 + 1, recap(emptyMap(), PeriodKind.MONTH, goals = goals, game = game).stars)
    }
}
