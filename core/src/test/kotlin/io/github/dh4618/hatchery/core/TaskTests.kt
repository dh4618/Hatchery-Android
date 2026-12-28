package io.github.dh4618.hatchery.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// When repeating tasks happen, where carried tasks live, and how the day page orders what it
// shows — the iOS app's TaskTests.

private fun key(y: Int, m: Int, d: Int): DateKey = Dates.key(y, m, d)

/** The first date on or after `from` that falls on weekday `want`. */
private fun next(from: DateKey, want: Int): DateKey {
    var d = from
    while (Dates.weekday(d) != want) d = Dates.addDays(d, 1)
    return d
}

class ScheduleTests {
    @Test
    fun weekly() {
        val mwf = RepeatingTask("r", "x", freq = "weekly", days = listOf(1, 3, 5), createdDate = "2020-01-01")
        assertTrue((0..6).all { mwf.repeatsOn(next("2026-11-01", it)) == (it in listOf(1, 3, 5)) })
        val legacy = RepeatingTask("r", "x", days = listOf(2), createdDate = "2020-01-01")
        assertTrue(legacy.repeatsOn(next("2026-11-01", 2)) && !legacy.repeatsOn(next("2026-11-01", 1)), "an absent freq means weekly")
        val any = RepeatingTask("r", "x", freq = "weekly", days = emptyList(), createdDate = "2020-01-01")
        assertTrue((0..6).all { any.repeatsOn(next("2026-11-01", it)) }, "no days at all means every day")
    }

    @Test
    fun itsDates() {
        val daily = RepeatingTask("r", "x", days = Schedule.allDays, createdDate = "2026-11-10", endDate = "2026-11-20")
        assertTrue(!daily.repeatsOn("2026-11-09") && daily.repeatsOn("2026-11-10"))
        assertTrue(daily.repeatsOn("2026-11-20") && !daily.repeatsOn("2026-11-21"), "up to and including its end")
        assertTrue(daily.copy(endDate = null).repeatsOn("2031-06-01"), "no end date means it keeps going")
    }

    // A date the month does not have falls back to its last day.
    @Test
    fun monthlyAndTheShortMonths() {
        val on = { n: Int -> RepeatingTask("r", "x", freq = "monthly", monthDays = listOf(n), createdDate = "2020-01-01") }
        assertTrue(on(15).repeatsOn("2026-11-15") && !on(15).repeatsOn("2026-11-14"))
        assertTrue(on(31).repeatsOn("2026-11-30") && !on(31).repeatsOn("2026-11-29"), "the 31st on the 30th of a thirty-day month")
        assertTrue(on(31).repeatsOn("2026-02-28") && on(30).repeatsOn("2026-02-28") && on(29).repeatsOn("2026-02-28"))
        assertTrue(on(29).repeatsOn("2028-02-29") && !on(29).repeatsOn("2028-02-28"), "a leap year has its 29th")
        assertTrue(!on(31).repeatsOn("2026-12-30") && on(31).repeatsOn("2026-12-31"), "a month that has the date does not clamp")

        val misses = ArrayList<String>()
        for (n in Schedule.monthDays) {
            for (m in 1..12) {
                val last = Dates.daysInMonth(key(2026, m, 1))
                val hits = (1..last).count { on(n).repeatsOn(key(2026, m, it)) }
                if (hits != 1) misses.add("$n in $m: $hits")
            }
        }
        assertTrue(misses.isEmpty(), "every date of the month happens exactly once in every month: $misses")
        val none = RepeatingTask("r", "x", freq = "monthly", monthDays = emptyList(), createdDate = "2020-01-01")
        assertTrue(none.repeatsOn("2026-11-01") && none.monthDaysOrFirst == listOf(1), "an empty date list means the 1st")
    }

    @Test
    fun theSmallThings() {
        assertTrue(Schedule.sameTaskName("  Laundry ", "laundry") && !Schedule.sameTaskName("Laundry", "Laundry day"))
        assertTrue(Schedule.sameTaskName(null, null) && Schedule.sameTaskName("", null))
        assertTrue(Schedule.weekdayOrder.first() == 1 && Schedule.weekdayOrder.last() == 0, "the week starts on Monday")
        assertEquals("2026-11-23", Dates.startOfWeek("2026-11-29"), "a Sunday belongs to the week before")
        // The week strip's arrows: on to a Monday, back to a Sunday, or today in today's week.
        assertEquals("2026-12-14", Dates.weekJump("2026-12-13", 1, "2026-12-13"), "Sunday on: the next Monday")
        assertEquals("2026-12-21", Dates.weekJump("2026-12-16", 1, "2026-12-13"))
        assertEquals("2026-12-13", Dates.weekJump("2026-12-16", -1, "2026-12-13"), "back into today's week: today")
        assertEquals("2026-11-29", Dates.weekJump("2026-12-02", -1, "2026-12-13"), "back: that week's Sunday")
        assertEquals("2026-12-27", Dates.weekJump("2026-12-28", -1, "2026-12-28"), "Monday back: the day before")
        assertEquals("2026-12-14", Dates.weekJump("2026-12-09", 1, "2026-12-28"))
    }

    // A pet's spot, gait and blink all come from its id. Ids a character apart, as two bought
    // in the same minute are, must not give seeds a few bits apart.
    @Test
    fun seedsAreStableAndSpread() {
        assertEquals(Seeds.fromId("m3k9x2abc"), Seeds.fromId("m3k9x2abc"))
        val neighbours = "abcdefghij".map { Seeds.fromId("mi4k2x1$it") }
        var closest = 32
        neighbours.forEachIndexed { i, a -> for (b in neighbours.drop(i + 1)) closest = minOf(closest, (a xor b).countOneBits()) }
        assertTrue(closest >= 6, "closest pair differs in $closest bits")
        val s = Seeds.fromId("pet")
        assertEquals(9, (0..8).map { Seeds.at(s, it) }.toSet().size, "each quantity re-mixes on its own")
    }
}

class TaskLogTests {
    private val today = "2026-11-18"

    // A keep-until-complete task moves forward until it is done, then stays where it was done.
    @Test
    fun aCarriedTaskLivesOnOneDay() {
        val yesterday = Dates.addDays(today, -1)
        val carried = OneOffTask("c1", "Return book", carryOver = true)
        var log = TaskLog(mapOf(yesterday to Day(listOf(carried))), emptyList(), today)
        assertEquals(listOf("c1"), log.tasksOn(today).map { it.id }, "unfinished, it is on today")
        assertEquals(yesterday, log.tasksOn(today).firstOrNull()?.carriedFrom, "saying where it came from")
        assertTrue(log.tasksOn(yesterday).isEmpty(), "and not on the day it was stored on")

        log = TaskLog(mapOf(yesterday to Day(listOf(carried)), today to Day(completed = mapOf("c1" to true))), emptyList(), today)
        val tomorrow = Dates.addDays(today, 1)
        val after = TaskLog(log.days, emptyList(), tomorrow)
        assertEquals(listOf("c1"), after.tasksOn(today).map { it.id }, "done, it stays on the day it was done")
        assertTrue(after.tasksOn(tomorrow).isEmpty(), "rather than following you")
    }

    @Test
    fun aTaskPlannedAheadWaitsForItsDay() {
        val tuesday = Dates.addDays(today, 6)
        val log = TaskLog(mapOf(tuesday to Day(listOf(OneOffTask("p", "Pack", carryOver = true)))), emptyList(), today)
        assertTrue(log.tasksOn(today).isEmpty(), "it is not dragged onto today")
        assertEquals(listOf("p"), log.tasksOn(tuesday).map { it.id })
    }

    @Test
    fun aSkippedRepeatIsGoneForThatDayOnly() {
        val r = RepeatingTask("r1", "Water", createdDate = "2026-01-01")
        val log = TaskLog(mapOf(today to Day(removedRecurring = listOf("r1"))), listOf(r), today)
        assertTrue(log.tasksOn(today).isEmpty())
        assertEquals(listOf("r1"), log.tasksOn(Dates.addDays(today, 1)).map { it.id })
    }

    // A goal is achievable once nothing under it is outstanding — and a carried task is
    // ticked on its home day, not where it is stored.
    @Test
    fun stepsCompleteReadsCarriedTasksAtHome() {
        val yesterday = Dates.addDays(today, -1)
        val goal = Goal("g1", "Move", kind = "project")
        val carried = OneOffTask("c1", "Book van", goalId = "g1", carryOver = true)
        val open = TaskLog(mapOf(yesterday to Day(listOf(carried))), emptyList(), today)
        assertFalse(open.canAchieve(goal))
        val done = TaskLog(mapOf(yesterday to Day(listOf(carried)), today to Day(completed = mapOf("c1" to true))), emptyList(), today)
        assertTrue(done.canAchieve(goal), "ticked on its home day, the goal is ready")
        val running = TaskLog(done.days, listOf(RepeatingTask("r", "x", goalId = "g1")), today)
        assertFalse(running.canAchieve(goal), "a repeat still running is outstanding")
        assertTrue(TaskLog(emptyMap(), emptyList(), today).canAchieve(goal), "a goal with no tasks is complete")
        assertTrue(!done.canAchieve(goal.copy(achievedDate = today)) && !done.canAchieve(Goal("g1", "Move")), "only an unachieved project")
    }
}

class DayViewTests {
    private val home = Goal("g1", "Home")
    private val work = Goal("g2", "Work")

    private fun task(id: String, time: String? = null, goal: String? = null): TaskInstance =
        TaskLog(mapOf("d" to Day(listOf(OneOffTask(id, id, time, goal)))), emptyList(), "d").tasksOn("d")[0]

    @Test
    fun timedFirstThenEachGoalThenOthers() {
        val tasks = listOf(
            task("late", "18:00", "g2"), task("w1", goal = "g2"), task("h1", goal = "g1"),
            task("early", "07:00"), task("h2", goal = "g1"), task("loose"), task("orphan", goal = "deleted"),
        )
        val v = DayView(tasks, emptyMap(), listOf(home, work), null)
        assertEquals(
            listOf(DayView.SectionKind.Timed, DayView.SectionKind.OfGoal(home), DayView.SectionKind.OfGoal(work), DayView.SectionKind.Others),
            v.sections.map { it.kind },
        )
        assertEquals(listOf("early", "late"), v.sections[0].tasks.map { it.id }, "in time order whatever the goal")
        assertEquals(listOf("h1", "h2"), v.sections[1].tasks.map { it.id }, "in the order they were added")
        assertEquals(listOf("loose", "orphan"), v.sections[3].tasks.map { it.id }, "others holds a task whose goal was deleted")
    }

    @Test
    fun doneSinksWithinItsSection() {
        val tasks = listOf(task("a", goal = "g1"), task("b", goal = "g1"), task("c", goal = "g1"))
        assertEquals(listOf("b", "c", "a"), DayView(tasks, mapOf("a" to true), listOf(home), null).sections[0].tasks.map { it.id })
        assertEquals(listOf("a", "b", "c"), DayView(tasks, mapOf("a" to false), listOf(home), null).sections[0].tasks.map { it.id }, "an untick written as false is not done")
        val timed = listOf(task("x", "08:00"), task("y", "09:00"))
        assertEquals(listOf("y", "x"), DayView(timed, mapOf("x" to true), emptyList(), null).sections[0].tasks.map { it.id })
    }

    @Test
    fun aTaskJustTickedOrUntickedHoldsItsPlaceForAMoment() {
        val tasks = listOf(task("a", goal = "g1"), task("b", goal = "g1"), task("c", goal = "g1"))
        val ticked = DayView(tasks, mapOf("a" to true), listOf(home), null, holding = mapOf("a" to false))
        assertEquals(listOf("a", "b", "c"), ticked.sections[0].tasks.map { it.id }, "still where it was")
        assertEquals(1, ticked.done, "but counted as done")
        val unticked = DayView(tasks, mapOf("c" to true), listOf(home), null, holding = mapOf("a" to true))
        assertEquals(listOf("b", "a", "c"), unticked.sections[0].tasks.map { it.id }, "an untick waits down with the done ones")
        val timed = listOf(task("x", "08:00"), task("y", "09:00"))
        assertEquals(listOf("x", "y"), DayView(timed, mapOf("x" to true), emptyList(), null, holding = mapOf("x" to false)).sections[0].tasks.map { it.id })
    }

    @Test
    fun theFilterAndTheCounts() {
        val tasks = listOf(task("h1", goal = "g1"), task("h2", goal = "g1"), task("w1", goal = "g2"), task("loose"), task("orphan", goal = "deleted"))
        val done = mapOf("h1" to true, "loose" to true)
        val all = DayView(tasks, done, listOf(home, work), null)
        assertTrue(all.tasks.size == 5 && all.done == 2)
        val homeOnly = DayView(tasks, done, listOf(home, work), GoalFilter.OfGoal("g1"))
        assertTrue(homeOnly.tasks.map { it.id } == listOf("h1", "h2") && homeOnly.done == 1, "the bar follows the filter")
        assertTrue(homeOnly.perGoal["g1"] == DayView.Count(1, 2) && homeOnly.perGoal["g2"]?.total == 1, "the pills count the whole day")
        // Narrower than the Others section: a task naming a deleted goal still has an id.
        assertEquals(listOf("loose"), DayView(tasks, done, listOf(home, work), GoalFilter.NoGoal).tasks.map { it.id })
        assertEquals(1, all.perGoal["deleted"]?.total, "a deleted goal's task counts under its own id")
        assertTrue(!all.isFinished && DayView(listOf(task("a")), mapOf("a" to true), emptyList(), null).isFinished)
    }

    @Test
    fun goalColours() {
        val goals = listOf(Goal("a", ""), Goal("b", ""), Goal("c", "", colorSlot = 0))
        assertEquals(1, Goals.colorIndex(goals[1], goals), "a goal's colour is its place in the list")
        assertEquals(0, Goals.colorIndex(goals[2], goals), "unless it was cycled by hand")
        assertNull(Goals.colorIndex(null, goals), "no goal is muted")
        assertEquals(0, Goals.colorIndex(Goal("x", "", colorSlot = 5), goals), "a sixth wraps round")
        assertEquals(4, Goals.colorIndex(Goal("x", "", colorSlot = -1), goals))
        assertEquals(2, Goals.nextColorSlot(goals[1], goals))
    }
}

class ForgivingReadTests {
    // A field of the wrong type costs that field, not the whole record.
    @Test
    fun oddFieldsAreReadForgivingly() {
        val json = """
        {"2026-11-01": {"oneOff": [{"id": "a", "name": "Read", "time": "", "goalId": null, "carryOver": 1},
                                    {"name": "no id"}, 7],
                        "completed": {"a": true, "b": "yes", "c": 0, "d": null},
                        "removedRecurring": ["r1", 5]},
         "2026-11-02": {"completed": {"x": true}}}
        """
        val days = Day.readLog(Json.parse(json))
        val d = days.getValue("2026-11-01")
        assertEquals(listOf("a"), d.oneOff.map { it.id }, "a task with no id, and a non-task, are dropped")
        assertTrue(d.oneOff[0].time == null && d.oneOff[0].carryOver, "an empty time is no time; a truthy flag is set")
        assertEquals(mapOf("a" to true, "b" to true, "c" to false, "d" to false), d.completed, "ticks read as the prototype read them")
        assertEquals(listOf("r1"), d.removedRecurring)
        assertEquals(true, days["2026-11-02"]?.oneOff?.isEmpty(), "a day with only ticks still reads")
    }

    @Test
    fun jsonReadsAndWritesWhatItShould() {
        val text = """{"a":[1,2.5,-3e2,true,false,null,"x\"yé\n"],"b":{}}"""
        val v = Json.parse(text)
        assertEquals(mapOf("a" to listOf(1L, 2.5, -300.0, true, false, null, "x\"yé\n"), "b" to emptyMap<String, Any?>()), v)
        // -3e2 comes back as -300, a whole number, which is the same value.
        assertEquals(norm(v), norm(Json.parse(Json.write(v))))
        assertEquals(norm(v), norm(Json.parse(Json.write(v, pretty = true, sortKeys = true))))
        assertEquals("""{"n":2}""", Json.write(mapOf("n" to 2.0)), "a whole number is written without a point")
        assertNull(Json.parseOrNull("{"))
        assertNull(Json.parseOrNull("[1] x"))
    }

    @Test
    fun aNewCategoryGetsTheLeastUsedOfEightColoursAndOldOnesAreWrittenDown() {
        // A colour written as `color` counts in eights; an old one keeps counting in fives.
        assertEquals(7, Goals.colorIndex(Goal("x", "", color = 7), emptyList()))
        assertEquals(2, Goals.colorIndex(Goal("x", "", colorSlot = 7), emptyList()), "an old slot still wraps in fives")
        assertEquals(5, Goals.colorIndex(Goal("x", "", colorSlot = 2, color = 5), emptyList()), "color wins")
        val goals = listOf(Goal("a", "", color = 0), Goal("b", "", color = 2), Goal("m", "", "project", color = 1))
        assertEquals(1, Goals.freshColor(goals), "missions don't count; the first free one")
        val eight = (0 until 8).map { Goal("c$it", "", color = it) }
        assertEquals(0, Goals.freshColor(eight), "all used once: the first again")
        assertEquals(1, Goals.freshColor(eight + Goal("c8", "", color = 0)), "then the next least used")
        assertEquals(0, Goals.freshColor(listOf(Goal("old", "", color = 0, achievedDate = "2026-01-01"))), "an achieved category frees its colour")
        // Written down: each category without a colour gets the one it wears; missions don't.
        val old = listOf(Goal("a", ""), Goal("m", "", "project"), Goal("b", "", colorSlot = 6), Goal("c", "", color = 4))
        val written = Goals.unwritten(old)
        assertEquals(listOf(Goal("a", "", color = 0), Goal("b", "", colorSlot = 6, color = 1)), written)
        val after = listOf(written[0], old[1], written[1], old[3])
        assertEquals(old.map { Goals.colorIndex(it, old) }, after.map { Goals.colorIndex(it, after) }, "nobody's colour changes")
        assertTrue(Goals.unwritten(after).isEmpty(), "once")
        assertEquals(Goal("a", "", color = 3), Goal.read(Json.parse(Json.write(Goal("a", "", color = 3).toJson()))))
    }
}
