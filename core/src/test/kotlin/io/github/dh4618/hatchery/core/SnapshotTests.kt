package io.github.dh4618.hatchery.core

import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Turning saved records back into what the rules work on — and agreeing, on every device,
// about what two devices saved at once.

private const val T0 = 1_800_000_000.0
private fun at(seconds: Double) = T0 + seconds

class SnapshotTests {
    private fun snapshot(
        goals: List<Positioned<Goal>> = emptyList(),
        tasks: List<StoredTask> = emptyList(),
        ticks: List<Tick> = emptyList(),
        skips: List<Skip> = emptyList(),
    ) = Snapshot(goals, emptyList(), emptyList(), tasks, ticks, skips, emptyList())

    @Test
    fun listsFollowTheirPositionsAndTiesBreakOnId() {
        val s = snapshot(goals = listOf(Positioned(Goal("b", "B"), 1.0), Positioned(Goal("a", "A"), 1.0), Positioned(Goal("c", "C"), 0.0)))
        assertEquals(listOf("c", "a", "b"), s.goals.map { it.id }, "two devices adding at once still agree on the order")
    }

    @Test
    fun aRepeatedIdIsKeptOnce() {
        val s = snapshot(goals = listOf(Positioned(Goal("a", "first"), 0.0), Positioned(Goal("a", "again"), 3.0)))
        assertEquals(listOf("first"), s.goals.map { it.name })
    }

    @Test
    fun daysAreBuiltFromTheirTasksTicksAndSkips() {
        val s = snapshot(
            tasks = listOf(
                StoredTask(OneOffTask("t2", "Second"), "2026-11-02", 1.0),
                StoredTask(OneOffTask("t1", "First"), "2026-11-02", 0.0),
                StoredTask(OneOffTask("t3", "Elsewhere"), "2026-11-03", 0.0),
            ),
            ticks = listOf(Tick("2026-11-02", "t1", true, at(0.0)), Tick("2026-11-05", "r1", true, at(0.0))),
            skips = listOf(Skip("2026-11-04", "r1")),
        )
        assertEquals(listOf("t1", "t2"), s.days["2026-11-02"]?.oneOff?.map { it.id }, "tasks in their order on the day")
        assertEquals(mapOf("t1" to true), s.days["2026-11-02"]?.completed)
        assertEquals(listOf("t3"), s.days["2026-11-03"]?.oneOff?.map { it.id })
        assertEquals(listOf("r1"), s.days["2026-11-04"]?.removedRecurring, "a day with only a skip exists")
        assertEquals(mapOf("r1" to true), s.days["2026-11-05"]?.completed, "and so does one with only a tick")
        assertEquals(2, s.log("2026-11-05").completedTotal)
    }

    @Test
    fun theLatestWordOnATickWins() {
        val ticks = listOf(
            Tick("d", "t", true, at(0.0)),
            Tick("d", "t", false, at(5.0)),
            Tick("d", "u", false, at(1.0)),
            Tick("d", "u", true, at(1.0)),
        )
        for (order in listOf(ticks, ticks.reversed())) {
            val s = snapshot(ticks = order)
            assertEquals(false, s.days["d"]?.completed?.get("t"), "an untick after a tick is an untick")
            assertEquals(true, s.days["d"]?.completed?.get("u"), "at the same instant, done wins")
        }
    }

    @Test
    fun aSkipSavedTwiceIsOneSkip() {
        assertEquals(listOf("r"), snapshot(skips = listOf(Skip("d", "r"), Skip("d", "r"))).days["d"]?.removedRecurring)
    }

    @Test
    fun aTaskSavedTwiceIsShownOnce() {
        val task = OneOffTask("t", "x")
        assertEquals(1, snapshot(tasks = listOf(StoredTask(task, "d", 0.0), StoredTask(task, "d", 1.0))).days["d"]?.oneOff?.size)
    }

    @Test
    fun nextPositionGoesAfterEverything() {
        assertEquals(0.0, Snapshot.nextPosition(emptyList()))
        assertEquals(5.0, Snapshot.nextPosition(listOf(0.0, 4.0, 2.0)))
    }

    @Test
    fun todaysKeyIsTheLocalCalendarDay() {
        // 2026-11-28 20:30 UTC is already the 29th in Auckland.
        assertEquals("2026-11-29", Dates.keyAt(1_795_897_800.0, ZoneId.of("Pacific/Auckland")))
        assertEquals("2026-11-28", Dates.keyAt(1_795_897_800.0, ZoneId.of("UTC")))
    }
}

class GameMergeTests {
    @Test
    fun nothingSavedIsAFreshHatchery() {
        val g = Game.merging(emptyList())
        assertTrue(g.baseline == 0 && g.eggs.isEmpty() && g.creatures.isEmpty() && g.spent == 0)
    }

    @Test
    fun oneCopyIsThatCopy() {
        val g = Game(baseline = 2, spent = 3, eggs = listOf(Entry("e1")))
        assertEquals(g, Game.merging(listOf(SavedGame(g, T0))))
    }

    // Each phone bought an egg before hearing from the other.
    @Test
    fun nothingEitherDeviceDidIsLost() {
        val phone = Game(baseline = 0, spent = 2, eggs = listOf(Entry("a", "fox")), creatures = listOf(Entry("c", "cat", 2)), activeId = "a", owned = listOf("cushion"))
        val pad = Game(baseline = 0, spent = 1, eggs = listOf(Entry("b")), creatures = listOf(Entry("c", "cat", 3)), activeId = "c")
        val merged = Game.merging(listOf(SavedGame(phone, at(10.0)), SavedGame(pad, at(20.0))))
        assertEquals(setOf("a", "b"), merged.eggs.map { it.id }.toSet(), "both eggs are kept")
        assertEquals(3, merged.creatures.firstOrNull { it.id == "c" }?.progress, "a pet keeps the furthest it got")
        assertEquals(2, merged.spent, "nothing bought is refunded")
        assertEquals(listOf("cushion"), merged.owned, "what either bought is owned")
        assertEquals("c", merged.activeId, "the choice on show is the copy saved last")
    }

    @Test
    fun anEggThatHatchedOnOneDeviceIsACreature() {
        val before = Game(baseline = 0, eggs = listOf(Entry("e", "frog", 0)), activeId = "e")
        val after = Game(baseline = 0, spent = Game.stageAt[1], creatures = listOf(Entry("e", "frog", Game.stageAt[1])), activeId = "e")
        val merged = Game.merging(listOf(SavedGame(before, at(30.0)), SavedGame(after, at(10.0))))
        assertTrue(merged.eggs.isEmpty() && merged.creatures.map { it.id } == listOf("e"))
        assertEquals(Game.stageAt[1], merged.creatures[0].progress)
    }

    @Test
    fun theEarliestBaselineIsKept() {
        val copies = listOf(SavedGame(Game(baseline = 4), at(1.0)), SavedGame(Game(baseline = null), at(2.0)), SavedGame(Game(baseline = 7), at(3.0)))
        assertEquals(4, Game.merging(copies).baseline)
    }

    @Test
    fun everyDeviceMergesTheSameWayWhateverOrderItFetchesIn() {
        val copies = listOf(
            SavedGame(Game(baseline = 0, spent = 1, eggs = listOf(Entry("x")), owned = listOf("cushion")), at(5.0)),
            SavedGame(Game(baseline = 0, spent = 1, creatures = listOf(Entry("y", "fox", 1)), activeId = "y"), at(5.0)),
            SavedGame(Game(baseline = 1, spent = 0, eggs = listOf(Entry("z", "cat"))), at(1.0)),
        )
        val first = Game.merging(copies)
        for (order in listOf(copies.reversed(), listOf(copies[1], copies[2], copies[0]), listOf(copies[2], copies[0], copies[1]))) {
            assertEquals(first, Game.merging(order))
        }
    }
}
