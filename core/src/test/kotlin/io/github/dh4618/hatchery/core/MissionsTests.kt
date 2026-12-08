package io.github.dh4618.hatchery.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Missions, Someday and deadlines (Missions.kt). The iOS app has the same cases
// (HatcheryCoreTests/MissionsTests.swift).

private const val TODAY: DateKey = "2026-12-05"
private fun day(n: Int): DateKey = Dates.addDays(TODAY, n)

private val home = Goal("home", "Home")
private val move = Goal("move", "Move flat", kind = "project", parentId = "home", deadline = day(15))
private val trip = Goal("trip", "Japan trip", kind = "project")
private val finished = Goal("done", "Old mission", kind = "project", achievedDate = day(-30))
private val goals = listOf(home, move, trip, finished)

private fun log(days: Map<DateKey, Day>, today: DateKey = TODAY) = TaskLog(days, emptyList(), today)

class MissionRecordTests {
    @Test
    fun aTaskFromBeforeMissionsIsWrittenAsItWas() {
        assertEquals(setOf("carryOver", "goalId", "id", "name"), OneOffTask("t", "Milk", goalId = "home").toJson().keys)
    }

    @Test
    fun theNewFieldsReadBackAndOnlyWhenTheySaySomething() {
        val t = OneOffTask("t", "Van", goalId = "move", deadline = day(3), addedOn = day(-9), fromList = true)
        assertEquals(t, OneOffTask.read(Json.parse(Json.write(t.toJson()))))
        val lenient = OneOffTask.read(Json.parse("""{"id":"t","name":"x","deadline":"","addedOn":5,"fromList":0}"""))!!
        assertTrue(lenient.deadline == null && lenient.addedOn == null && !lenient.fromList)
    }

    @Test
    fun aMissionKeepsItsCategoryAndDeadline() {
        val back = Goal.read(Json.parse(Json.write(move.toJson())))!!
        assertEquals(move, back)
        assertTrue(back.isMission && !home.isMission)
        val old = Goal.read(Json.parse("""{"id":"g","name":"Home"}"""))!!
        assertTrue(old.parentId == null && old.deadline == null)
    }

    @Test
    fun anUndatedTaskReadsForgivingly() {
        val t = UndatedTask.read(Json.parse("""{"id":"u","name":"Boxes","goalId":"","addedOn":"2026-12-01","missedOn":7}"""))
        assertEquals(UndatedTask("u", "Boxes", addedOn = "2026-12-01"), t)
        assertNull(UndatedTask.read(Json.parse("""{"name":"no id"}""")))
    }

    @Test
    fun undatedTasksGoThroughTheCloudBackupsAndJoining() {
        val u = UndatedTask("u", "Boxes", "move", day(2), day(-4))
        assertEquals(Positioned(u, 3.0), Documents.undated("u", Documents.undated(Positioned(u, 3.0))))

        // A copy left on the list when the task was planned: the day's wins.
        val planned = StoredTask(u.plannedOn(TODAY), TODAY, 0.0)
        val snap = Snapshot.of(Records(tasks = listOf(planned), undated = listOf(Positioned(u, 0.0), Positioned(UndatedTask("v", "Oven"), 1.0))))
        assertEquals(listOf("v"), snap.undated.map { it.id })

        val backup = Backup.of(Snapshot.of(Records(undated = listOf(Positioned(u, 0.0)))), 0.0)
        assertEquals(listOf(u), Backup.read(backup.text())!!.undated)
        assertNull(Backup.of(Snapshot.empty, 0.0).undated, "an old-shaped backup when there are none")

        val add = Records.joining(
            Records(undated = listOf(Positioned(u, 0.0))), Records(undated = listOf(Positioned(UndatedTask("w", "Bank"), 4.0))), "d", 0.0,
        )
        assertEquals(listOf(Positioned(u, 5.0)), add.undated)
    }

    @Test
    fun planningTickingAndUnplanningKeepTheTask() {
        val u = UndatedTask("u", "Boxes", "move", day(2), day(-4))
        val p = u.plannedOn(day(1))
        assertEquals(OneOffTask("u", "Boxes", goalId = "move", deadline = day(2), addedOn = day(-4)), p)
        assertTrue(u.doneFromList(TODAY).fromList)
        assertEquals(u, p.unplanned(TODAY))
        assertEquals(TODAY, UndatedTask("f", "New").plannedOn(TODAY).addedOn, "a task never on a list before waits from the day it was planned")
    }
}

class MissionChestTests {
    @Test
    fun aCarriedTaskCountsForTheChestOnlyOnItsOwnDay() {
        val parcel = OneOffTask("p", "Post the parcel", carryOver = true)
        val days = mapOf(day(-2) to Day(oneOff = listOf(parcel)), TODAY to Day(oneOff = listOf(OneOffTask("a", "A"))))
        assertEquals(listOf("p"), Quest.chestTasks(log(days, day(-2)).tasksOn(day(-2))).map { it.id })
        val now = log(days).tasksOn(TODAY)
        assertEquals(listOf("a", "p"), now.map { it.id }.sorted(), "still shown, carried")
        assertEquals(listOf("a"), Quest.chestTasks(now).map { it.id }, "but not one of today's for the chest")
    }

    @Test
    fun aTaskTickedFromAListCountsNeitherWay() {
        val tasks = log(mapOf(TODAY to Day(oneOff = listOf(OneOffTask("x", "Boxes", fromList = true)), completed = mapOf("x" to true)))).tasksOn(TODAY)
        assertTrue(tasks.size == 1 && Quest.chestTasks(tasks).isEmpty())
    }

    @Test
    fun theNudgeComesAfterAWeek() {
        assertFalse(Missions.needsNudge(day(-6), TODAY))
        assertTrue(Missions.needsNudge(day(-7), TODAY))
    }

    @Test
    fun theMissionChestPaysAStarPerThreeTasks() {
        assertEquals(listOf(0, 1, 1, 1, 1, 2, 3, 5, 5), listOf(0, 1, 2, 3, 5, 6, 9, 15, 40).map { Missions.chestStars(it) })
    }
}

class MissionWaitingTests {
    @Test
    fun aTasksDeadlineIsTheEarlierOfItsOwnAndItsMissions() {
        assertEquals(day(3), Missions.deadline(day(3), "move", goals))
        assertEquals(day(15), Missions.deadline(day(20), "move", goals))
        assertEquals(day(15), Missions.deadline(null, "move", goals))
        assertNull(Missions.deadline(null, "home", goals), "a category's has none")
        assertEquals(day(1), Missions.deadline(day(1), null, goals))
    }

    @Test
    fun whatGoesBackToTheListWhenItsDayPasses() {
        val missions = Missions.ids(goals)
        assertTrue(Missions.returnsWhenMissed(OneOffTask("a", "", goalId = "move"), missions))
        assertTrue(Missions.returnsWhenMissed(OneOffTask("b", "", addedOn = day(-3)), missions), "planned from Someday")
        assertFalse(Missions.returnsWhenMissed(OneOffTask("c", "", goalId = "home"), missions), "a plain task stays on its day")
        assertFalse(Missions.returnsWhenMissed(OneOffTask("d", "", goalId = "move", carryOver = true), missions), "keep-until-complete carries on instead")
    }

    @Test
    fun theListHoldsUndatedTasksAndMissedOnes() {
        val days = mapOf(
            day(-4) to Day(
                oneOff = listOf(
                    OneOffTask("missed", "Pack", goalId = "move"),
                    OneOffTask("plain", "Milk", goalId = "home"),
                    OneOffTask("kept", "Parcel", goalId = "move", carryOver = true),
                    OneOffTask("did", "Agent", goalId = "move"),
                ),
                completed = mapOf("did" to true),
            ),
            TODAY to Day(oneOff = listOf(OneOffTask("now", "Van", goalId = "move"))),
        )
        val undated = listOf(
            UndatedTask("u", "Boxes", "move", addedOn = day(-1)),
            UndatedTask("s", "Bike light", addedOn = day(-21)),
            UndatedTask("old", "Left over", "done"),
        )
        val items = Missions.waiting(undated, log(days), goals)
        assertEquals(setOf("u", "s", "missed"), items.map { it.id }.toSet(), "not done, plain, kept, today's, or an achieved mission's")
        val missed = items.first { it.id == "missed" }
        assertTrue(missed.missedOn == day(-4) && missed.storedOn == day(-4) && missed.missionId == "move" && missed.deadline == day(15))
        val someday = items.first { it.id == "s" }
        assertTrue(someday.missionId == null && someday.deadline == null)
    }

    @Test
    fun upNextPutsTheClosestDeadlineFirst() {
        fun w(id: String, deadline: DateKey? = null, added: DateKey? = null, missed: DateKey? = null, mission: String? = null) =
            Waiting(id, id, mission, mission, deadline, added, missed)
        val items = listOf(
            w("waitedLong", added = day(-30)),
            w("due15", deadline = day(15), missed = day(-3)),
            w("overdue", deadline = day(-2)),
            w("missedNoDeadline", added = day(-2), missed = day(-1)),
            w("due3", deadline = day(3)),
            w("waitedShort", added = day(-2)),
        )
        assertEquals(
            listOf("overdue", "due3", "due15", "missedNoDeadline", "waitedLong", "waitedShort"),
            Missions.ordered(items, emptyMap()).map { it.id },
        )
        assertEquals(listOf("overdue", "due3", "due15"), Missions.upNext(items, emptyMap()).map { it.id })
        // A tie goes to the mission ticked least recently.
        val tied = listOf(w("a", deadline = day(2), mission = "move"), w("b", deadline = day(2), mission = "trip"))
        assertEquals(listOf("b", "a"), Missions.ordered(tied, mapOf("move" to day(-1), "trip" to day(-9))).map { it.id })
    }

    @Test
    fun theLastTickOfEachMission() {
        val days = mapOf(
            day(-9) to Day(oneOff = listOf(OneOffTask("a", "", goalId = "move")), completed = mapOf("a" to true)),
            day(-2) to Day(
                oneOff = listOf(OneOffTask("b", "", goalId = "move"), OneOffTask("c", "", goalId = "home")),
                completed = mapOf("b" to true, "c" to true),
            ),
        )
        assertEquals(mapOf("move" to day(-2)), Missions.lastTicked(log(days), goals))
    }

    @Test
    fun planTodayTicksWhatIsDueSoon() {
        val items = listOf(
            Waiting("due4", "", deadline = day(4)), Waiting("due5", "", deadline = day(5)),
            Waiting("overdue", "", deadline = day(-1)), Waiting("fresh", "", addedOn = day(-1)),
        )
        val plan = Missions.planToday(items, emptyMap(), TODAY)
        assertTrue(plan.show)
        assertEquals(setOf("due4", "overdue"), plan.preticked)
        assertEquals(listOf("overdue", "due4", "due5", "fresh"), plan.items.map { it.id })
        assertFalse(Missions.planToday(listOf(Waiting("fresh", "", addedOn = day(-1))), emptyMap(), TODAY).show, "nothing missed, due soon or waiting long")
        assertTrue(Missions.planToday(listOf(Waiting("old", "", addedOn = day(-8))), emptyMap(), TODAY).show)
    }
}

class MissionMarkTests {
    @Test
    fun howADeadlineReads() {
        assertEquals(DeadlineMark.Overdue(day(-1)), Missions.mark(day(-1), TODAY))
        assertEquals(DeadlineMark.Today, Missions.mark(TODAY, TODAY))
        assertEquals(DeadlineMark.Soon(3), Missions.mark(day(3), TODAY))
        assertEquals(DeadlineMark.Soon(7), Missions.mark(day(7), TODAY))
        assertEquals(DeadlineMark.Later(day(8)), Missions.mark(day(8), TODAY))
    }

    @Test
    fun waitingShowsAfterAWeek() {
        assertNull(Missions.waited(day(-7), TODAY))
        assertEquals(21, Missions.waited(day(-21), TODAY))
        assertNull(Missions.waited(null, TODAY))
    }

    @Test
    fun thePaceToMakeIt() {
        assertEquals(Pace.EveryDays(2), Missions.pace(7, day(15), TODAY), "16 days for 7 tasks")
        assertEquals(Pace.PerDay(3), Missions.pace(5, day(1), TODAY))
        assertEquals(Pace.EveryDays(1), Missions.pace(1, TODAY, TODAY))
        assertEquals(Pace.Late, Missions.pace(2, day(-1), TODAY))
        assertNull(Missions.pace(0, day(3), TODAY))
    }

    @Test
    fun aMissionGoesQuietAfterAWeekOfNothing() {
        val ticked = mapOf(day(-8) to Day(oneOff = listOf(OneOffTask("a", "", goalId = "move")), completed = mapOf("a" to true)))
        assertTrue(Missions.isQuiet("move", log(ticked), emptyList()))
        assertFalse(Missions.isQuiet("move", log(ticked), listOf(UndatedTask("u", "", "move", addedOn = day(-2)))), "something added lately")
        val planned = ticked + (day(2) to Day(oneOff = listOf(OneOffTask("b", "", goalId = "move"))))
        assertFalse(Missions.isQuiet("move", log(planned), emptyList()), "something planned")
        assertFalse(Missions.isQuiet("trip", log(ticked), emptyList()), "nothing in it yet")
    }

    @Test
    fun aMissionsProgressCountsItsWaitingTasks() {
        val days = mapOf(day(-3) to Day(oneOff = listOf(OneOffTask("a", "", goalId = "move"), OneOffTask("b", "", goalId = "move")), completed = mapOf("a" to true)))
        assertEquals(1 to 3, Missions.progress("move", log(days), listOf(UndatedTask("u", "", "move"))))
    }
}

class MissionConversionTests {
    private val days = mapOf(
        "2026-11-20" to Day(
            oneOff = listOf(
                OneOffTask("carried", "Cancel broadband", goalId = "move", carryOver = true),
                OneOffTask("carriedDone", "Measure sofa", goalId = "move", carryOver = true),
                OneOffTask("categoryCarried", "Parcel", goalId = "home", carryOver = true),
                OneOffTask("dated", "Van", goalId = "move"),
            ),
        ),
        "2026-11-25" to Day(completed = mapOf("carriedDone" to true)),
    )
    private val presets = listOf(Preset("p1", "Order boxes", goalId = "move"), Preset("p2", "Laundry", goalId = "home"))
    private val repeats = listOf(RepeatingTask("r1", "Pack a box", goalId = "move"), RepeatingTask("r2", "Run", goalId = "home"))

    @Test
    fun achievableGoalsBecomeMissionsWithTheirTasksOnTheirLists() {
        val c = Missions.converting(days, repeats, presets, goals, TODAY)
        assertEquals(listOf(Missions.Removed("2026-11-20", "carried")), c.removedTasks)
        assertEquals(
            listOf(UndatedTask("carried", "Cancel broadband", "move", addedOn = "2026-11-20"), UndatedTask("p1", "Order boxes", "move", addedOn = TODAY)),
            c.undated,
        )
        assertEquals(listOf("p1"), c.removedPresets)
        assertEquals(listOf("r1"), c.repeats.map { it.id })
        assertNull(c.repeats[0].goalId)
    }

    @Test
    fun convertingTwiceChangesNothingMore() {
        val c = Missions.converting(days, repeats, presets, goals, TODAY)
        val after = days.mapValues { (date, d) -> d.copy(oneOff = d.oneOff.filter { t -> c.removedTasks.none { it.date == date && it.taskId == t.id } }) }
        val presetsAfter = presets.filter { it.id !in c.removedPresets }
        val repeatsAfter = repeats.map { r -> c.repeats.firstOrNull { it.id == r.id } ?: r }
        assertTrue(Missions.converting(after, repeatsAfter, presetsAfter, goals, TODAY).isEmpty)
    }

    @Test
    fun withNoMissionsNothingChanges() {
        assertNotNull(Missions.converting(days, repeats, presets, listOf(home), TODAY).takeIf { it.isEmpty })
    }
}

class MissionScreenRuleTests {
    @Test
    fun theDayPageGroupsByCategoryWithEarlierFirst() {
        val days = mapOf(
            day(-2) to Day(oneOff = listOf(OneOffTask("parcel", "Parcel", goalId = "home", carryOver = true))),
            TODAY to Day(
                oneOff = listOf(
                    OneOffTask("van", "Van", goalId = "move"), OneOffTask("plants", "Plants", goalId = "home"),
                    OneOffTask("passport", "Passport", goalId = "trip"),
                ),
            ),
        )
        val l = log(days)
        val view = DayView(l.tasksOn(TODAY), emptyMap(), goals, null, missions = true)
        val shape = view.sections.map { s ->
            when (val k = s.kind) {
                DayView.SectionKind.Earlier -> "earlier:" + s.tasks.joinToString(",") { it.id }
                DayView.SectionKind.Timed -> "timed"
                is DayView.SectionKind.OfGoal -> k.goal.id + ":" + s.tasks.joinToString(",") { it.id }
                DayView.SectionKind.Others -> "others:" + s.tasks.joinToString(",") { it.id }
            }
        }
        assertEquals(listOf("earlier:parcel", "home:van,plants", "others:passport"), shape, "a mission's task under its category")
        assertTrue(view.perGoal["home"]?.total == 3 && view.perGoal["move"] == null, "pills are categories")
        val homeOnly = DayView(l.tasksOn(TODAY), emptyMap(), goals, GoalFilter.OfGoal("home"), missions = true)
        assertEquals(listOf("parcel", "plants", "van"), homeOnly.tasks.map { it.id }.sorted())
        val old = DayView(l.tasksOn(TODAY), emptyMap(), goals, null)
        assertTrue(old.sections.none { it.kind == DayView.SectionKind.Earlier }, "the prototype's layout without missions")
    }

    @Test
    fun theFormSavesATaskWithNoDayOrADeadline() {
        val form = TaskForm.adding(goalId = "move", date = TODAY, today = TODAY, noDay = true).copy(name = " Boxes ", deadline = day(4))
        assertEquals(TaskForm.Outcome.Undated(UndatedTask("n", "Boxes", "move", day(4), TODAY)), form.outcome(TODAY) { "n" })
        val dated = form.copy(noDay = false, carryOver = true)
        assertEquals(
            TaskForm.Outcome.Task(OneOffTask("n", "Boxes", goalId = "move", carryOver = true, deadline = day(4)), TODAY, null),
            dated.outcome(TODAY) { "n" },
        )
        val u = UndatedTask("u", "Oven", "move", day(9), day(-3))
        val edit = TaskForm.editing(u, TODAY)
        assertEquals(TaskForm.Outcome.Undated(u), edit.outcome(TODAY) { "x" }, "editing keeps the id and when it was added")
        assertEquals(TaskForm.Outcome.Task(u.plannedOn(day(1)), day(1), null), edit.copy(noDay = false, date = day(1)).outcome(TODAY) { "x" })
    }

    @Test
    fun theConversionMarkerIsKeptByMergingAndJoining() {
        val a = SavedGame(Game(baseline = 0, missionsFrom = day(-1)), 1.0, null)
        val b = SavedGame(Game(baseline = 0, missionsFrom = day(-3)), 2.0, null)
        val c = SavedGame(Game(baseline = 0), 3.0, null)
        assertEquals(day(-3), Game.merging(listOf(a, b, c)).missionsFrom)
        assertEquals(TODAY, Game(baseline = 0).combining(Game(baseline = 0, missionsFrom = TODAY)).missionsFrom)
        assertEquals(TODAY, Game.read(Json.parse(Json.write(Game(baseline = 0, missionsFrom = TODAY).toJson())))!!.missionsFrom)
        assertFalse("missionsFrom" in Game(baseline = 0).toJson(), "written only once set")
    }
}
