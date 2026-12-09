package io.github.dh4618.hatchery.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The don't-forget extras (MissionExtras.kt, Reminders.kt): the iOS app's
// MissionExtrasTests.swift, case for case.

private const val TODAY: DateKey = "2026-12-05" // a Saturday
private fun day(n: Int): DateKey = Dates.addDays(TODAY, n)
private fun log(days: Map<DateKey, Day>) = TaskLog(days, emptyList(), TODAY)

class MissionChestRewardTests {
    private val game = Game(missionsFrom = day(-10))

    private fun days(mission: String, n: Int): Map<DateKey, Day> {
        val tasks = (0 until n).map { OneOffTask("$mission-$it", "Step $it", goalId = mission, addedOn = day(-8)) }
        return mapOf(day(-2) to Day(oneOff = tasks, completed = tasks.associate { it.id to true }))
    }

    @Test fun anAchievedMissionHasAChestScaledByItsTasks() {
        val m = Goal("m", "Move flat", kind = "project", achievedDate = day(-1))
        assertEquals(listOf(MissionChest("m", "Move flat", 7, 2, day(-8))), Missions.chestsWaiting(listOf(m), log(days("m", 7)), emptyList(), game))
    }

    @Test fun noChestBeforeItIsAchievedOrWithNothingDone() {
        assertTrue(Missions.chestsWaiting(listOf(Goal("m", "M", kind = "project")), log(days("m", 3)), emptyList(), game).isEmpty())
        assertTrue(Missions.chestsWaiting(listOf(Goal("m", "M", kind = "project", achievedDate = day(-1))), log(emptyMap()), emptyList(), game).isEmpty())
    }

    @Test fun goalsAchievedBeforeMissionsPayNothingMore() {
        val old = Goal("m", "M", kind = "project", achievedDate = day(-20))
        assertTrue(Missions.chestsWaiting(listOf(old), log(days("m", 3)), emptyList(), game).isEmpty())
        assertTrue(Missions.chestsWaiting(listOf(old), log(days("m", 3)), emptyList(), Game()).isEmpty())
    }

    @Test fun collectingPaysOnceAndAddsToTheStars() {
        val m = Goal("m", "M", kind = "project", achievedDate = day(-1))
        val chest = Missions.chestsWaiting(listOf(m), log(days("m", 20)), emptyList(), game).single()
        assertEquals(Missions.CHEST_MAX, chest.stars)
        val paid = game.claimingMissionChest(chest)!!
        assertEquals(game.questStars + 5, paid.questStars)
        assertNull(paid.claimingMissionChest(chest))
        assertTrue(Missions.chestsWaiting(listOf(m), log(days("m", 20)), emptyList(), paid).isEmpty())
    }

    @Test fun aCollectedChestIsKeptAndMergedByTheMost() {
        val a = game.copy(missionChests = mapOf("m" to 2))
        val b = game.copy(missionChests = mapOf("m" to 3, "n" to 1))
        assertEquals(mapOf("m" to 3, "n" to 1), Game.read(Json.parse(Json.write(b.toJson())))!!.missionChests)
        val odd = Game.read(Json.parse("""{"missionChests":{"m":9,"n":"x","o":2,"":1}}"""))!!
        assertEquals(mapOf("o" to 2), odd.missionChests)
        assertEquals(mapOf("m" to 3, "n" to 1), a.combining(b).missionChests)
    }
}

class MissionReminderTests {
    private val mission = Goal("m", "Move flat", kind = "project", deadline = day(5))

    @Test fun aTaskDueTodayIsRemindedThisMorningOrNotAtAll() {
        val u = UndatedTask("u", "Cancel broadband", deadline = TODAY)
        assertEquals(Reminders.Deadline(TODAY, listOf("Cancel broadband"), emptyList()), Reminders.nextDeadline(log(emptyMap()), listOf(u), emptyList(), 8))
        assertNull(Reminders.nextDeadline(log(emptyMap()), listOf(u), emptyList(), 10))
    }

    @Test fun aTaskTakesItsMissionsDeadlineAndADoneOneIsLeftOut() {
        val waiting = UndatedTask("u", "Book van", "m")
        val days = mapOf(
            day(1) to Day(oneOff = listOf(OneOffTask("t", "Pack books", goalId = "m"))),
            day(-1) to Day(oneOff = listOf(OneOffTask("d", "Find flat", goalId = "m")), completed = mapOf("d" to true)),
        )
        assertEquals(
            Reminders.Deadline(day(2), emptyList(), listOf(Reminders.DueMission("Move flat", day(5), 2))),
            Reminders.nextDeadline(log(days), listOf(waiting), listOf(mission), 12),
        )
    }

    @Test fun anAchievedOrFinishedMissionIsNotMentioned() {
        val achieved = mission.copy(achievedDate = TODAY)
        assertEquals(day(4), Reminders.nextDeadline(log(emptyMap()), listOf(UndatedTask("u", "x", "m", deadline = day(4))), listOf(achieved), 12)?.day)
        assertNull(Reminders.nextDeadline(log(emptyMap()), emptyList(), listOf(mission), 12))
    }

    @Test fun sundayEveningIsTheNextOne() {
        assertEquals(day(1), Reminders.nextSunday(TODAY, 9))
        assertEquals(day(1), Reminders.nextSunday(day(1), 17))
        assertEquals(day(8), Reminders.nextSunday(day(1), 18))
    }
}

class MissionSoonestDueTests {
    private val mission = Goal("m", "Move flat", kind = "project", deadline = day(20))

    @Test fun countsTheTasksDueSoonestWithinAWeek() {
        val undated = listOf(
            UndatedTask("a", "Van", "m", deadline = day(4)),
            UndatedTask("b", "Keys", "m", deadline = day(4)),
            UndatedTask("c", "Boxes", "m", deadline = day(6)),
        )
        assertEquals(2 to day(4), Missions.soonestDue("m", log(emptyMap()), undated, listOf(mission)))
    }

    @Test fun nothingFarOffDoneOrOnlyTheMissionsOwnDeadline() {
        assertNull(Missions.soonestDue("m", log(emptyMap()), listOf(UndatedTask("a", "x", "m", deadline = day(9))), listOf(mission)))
        val ticked = mapOf(day(-1) to Day(oneOff = listOf(OneOffTask("t", "x", goalId = "m", deadline = day(2))), completed = mapOf("t" to true)))
        assertNull(Missions.soonestDue("m", log(ticked), emptyList(), listOf(mission)))
        assertNull(Missions.soonestDue("m", log(emptyMap()), listOf(UndatedTask("a", "x", "m")), listOf(mission.copy(deadline = day(3)))))
    }

    @Test fun anOverdueTaskCountsToo() {
        assertEquals(1 to day(-2), Missions.soonestDue("m", log(emptyMap()), listOf(UndatedTask("a", "x", "m", deadline = day(-2))), listOf(mission)))
    }
}
