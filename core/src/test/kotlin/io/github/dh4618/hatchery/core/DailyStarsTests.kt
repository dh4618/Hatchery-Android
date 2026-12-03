package io.github.dh4618.hatchery.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Stars — the daily quest, its bonus, and the limit from before it — beyond what the parity
// cases cover: how a tick's day is saved and read back — on the phone, in the account, in a
// backup — and how two devices' hatcheries agree. The rules themselves are held to the web app's by ParityTests, and are the
// iOS app's DailyStarsTests, case for case.

private const val T = "2026-12-01"

private fun day(ticked: Int, on: DateKey?): Day = Day(
    completed = (0 until ticked).associate { "t$it" to true },
    tickedOn = if (on == null) emptyMap() else (0 until ticked).associate { "t$it" to on },
)

class DailyStarsTests {
    @Test
    fun beforeTheQuestADayEarnedAtMostFive() {
        val g = Game(baseline = 0)
        assertEquals(5, Game.DAILY_STARS)
        assertEquals(3, DailyStars.counted(mapOf(T to day(3, T)), g, T))
        assertEquals(5, DailyStars.counted(mapOf(T to day(8, T)), g, T))
        assertEquals(9, DailyStars.counted(mapOf(T to day(9, null)), g, T), "ticks with no day have no limit")
        assertEquals(0, DailyStars.counted(mapOf(T to day(3, T)), Game(baseline = 0, questFrom = T), T),
            "from the quest's first day, ticks count toward the quest instead")
    }

    @Test
    fun untickingAnOldTaskAfterSpendingIsLetOff() {
        val spentAll = Game(baseline = 0, spent = 3)
        assertNull(spentAll.settlingDebt(DailyStars.counted(mapOf(T to day(3, T)), spentAll, T)))
        val total = DailyStars.counted(mapOf(T to day(2, T)), spentAll, T)
        val settled = assertNotNull(spentAll.settlingDebt(total))
        assertTrue(settled.forgiven == 1 && settled.debts.isEmpty() && settled.stars(total).balance == 0)
        assertNull(settled.settlingDebt(total), "settled once")
    }

    @Test
    fun questRewardsArePaidOnceAndKept() {
        var g = assertNotNull(Game(baseline = 0).startingQuest(emptyMap(), T))
        assertEquals(T, g.questFrom)
        var days = mapOf(T to day(1, T))
        assertEquals(0, g.stars(0).balance, "a tick pays nothing of its own")
        assertEquals(listOf(Quest.Reward(T, 1, 1)), Quest.pending(days, g, T))
        g = assertNotNull(g.claimingReward(days, T, T, 1))
        assertTrue(g.stars(0).balance == 1 && g.claims == mapOf(T to listOf(1)))
        assertNull(g.claimingReward(days, T, T, 1), "once")
        days = mapOf(T to day(9, T))
        g = assertNotNull(g.claimingReward(days, T, T, 5)?.claimingReward(days, T, T, 3))
        assertTrue(g.claims == mapOf(T to listOf(1, 3, 5)) && g.stars(0).balance == Quest.MAX)
        assertTrue(Quest.pending(mapOf(T to day(0, T)), g, T).isEmpty(), "unticking takes nothing back")
    }

    @Test
    fun theAllDoneBonusIsTodaysOnly() {
        val g = Game(baseline = 0, questFrom = T)
        assertEquals(BonusState.LOCKED, g.bonusState(T, false))
        val got = assertNotNull(g.claimingBonus(T, true))
        assertTrue(got.bonus == listOf(T) && got.stars(0).balance == Quest.BONUS_STARS)
        assertTrue(got.bonusState(T, true) == BonusState.CLAIMED && got.claimingBonus(T, true) == null)
        assertEquals(BonusState.READY, got.bonusState("2026-12-02", true), "tomorrow is a new chest")
        assertEquals(BonusState.LOCKED, Game(baseline = 0).bonusState(T, true), "not before the quest")
    }

    @Test
    fun aGameRoundTripsItsQuestAndWritesNoneWhenThereIsNone() {
        val g = Game(baseline = 0, questFrom = T, claims = mapOf(T to listOf(1, 3)), bonus = listOf(T))
        assertEquals(g, Game.read(Json.parse(Json.write(g.toJson()))))
        val clear = Game(baseline = 0).toJson()
        assertFalse("questFrom" in clear || "claims" in clear || "bonus" in clear)
        val odd = Game.read(Json.parse("""{"questFrom":"soon","claims":{"2026-12-01":[5,1,1,2,"x"],"nonsense":[1],"2026-12-02":[]},"bonus":["2026-12-01","2026-12-01","x",3]}"""))!!
        assertTrue(odd.questFrom == null && odd.claims == mapOf(T to listOf(1, 5)) && odd.bonus == listOf(T))
    }

    // ---- saving the tick's day ----

    @Test
    fun theSnapshotKnowsWhichDayEachTickWasMade() {
        val ticks = listOf(
            Tick("2026-11-30", "a", true, 1.0, T),
            Tick("2026-11-30", "b", true, 1.0),
            Tick("2026-11-30", "c", false, 1.0, T),
        )
        val s = Snapshot.of(Records(ticks = ticks))
        assertEquals(mapOf("a" to T), s.days.getValue("2026-11-30").tickedOn, "a tick from before the limit has no day, and an untick none")
    }

    @Test
    fun aTickDocumentCarriesItsDayOnlyWhenItHasOne() {
        val ticked = Documents.tick(Tick("2026-11-30", "a", true, 1.0, T))
        assertEquals(T, ticked["on"])
        assertEquals(T, Documents.tick(ticked)?.on)
        val old = Documents.tick(Tick("2026-11-30", "a", true, 1.0))
        assertFalse("on" in old, "written as it always was")
        assertNull(Documents.tick(old)?.on)
        assertFalse("on" in Documents.tick(Tick("2026-11-30", "a", false, 1.0, T)))
    }

    @Test
    fun aDayRoundTripsWithAndWithoutTickDays() {
        assertFalse("tickedOn" in Day(completed = mapOf("a" to true)).toJson(), "a day from before is written as before")
        val withDays = Day(completed = mapOf("a" to true), tickedOn = mapOf("a" to T))
        assertEquals(withDays, Day.read(Json.parse(Json.write(withDays.toJson()))))
        val odd = Day.read(Json.parse("""{"completed":{"a":true},"tickedOn":{"a":5,"b":"","c":"2026-12-01"}}"""))!!
        assertEquals(mapOf("c" to T), odd.tickedOn, "read forgivingly")
    }

    @Test
    fun aGameRoundTripsItsDebtsAndWritesNoneWhenThereAreNone() {
        val owing = Game(baseline = 0, spent = 4, debts = mapOf("2026-12-02" to 2), forgiven = 2)
        assertEquals(owing, Game.read(Json.parse(Json.write(owing.toJson()))))
        val clear = Game(baseline = 0).toJson()
        assertFalse("debts" in clear || "forgiven" in clear)
        val odd = Game.read(Json.parse("""{"debts":{"2026-12-02":2,"nonsense":3,"2026-12-03":-1},"forgiven":-4}"""))!!
        assertEquals(mapOf("2026-12-02" to 2), odd.debts)
        assertEquals(0, odd.forgiven)
    }

    @Test
    fun aTickInTheLedgerKeepsItsDayAndARestoreKeepsTheBackups() {
        val ticked = Ledger.setDone(Records(), true, "a", "2026-11-30", 1.0, T).records
        assertEquals(T, ticked.ticks.single().on)
        val unticked = Ledger.setDone(ticked, false, "a", "2026-11-30", 2.0, T).records
        assertNull(unticked.ticks.single().on, "an untick forgets the day")
        val backup = Backup.read("""{"days":{"2026-11-29":{"oneOff":[],"completed":{"x":true,"y":true},"removedRecurring":[],"tickedOn":{"x":"2026-11-29"}}}}""")!!
        val restored = Ledger.restore(Records(), backup, "phone", 3.0).records
        assertEquals(mapOf("x" to "2026-11-29"), Snapshot.of(restored).days.getValue("2026-11-29").tickedOn)
    }

    // ---- two devices ----

    @Test
    fun twoDevicesNoticingTheSameUntickOweOnce() {
        val a = Game(baseline = 0, spent = 3, debts = mapOf("2026-12-02" to 1), forgiven = 1)
        val b = Game(baseline = 0, spent = 3, debts = mapOf("2026-12-02" to 1, "2026-12-05" to 2), forgiven = 3)
        val merged = Game.merging(listOf(SavedGame(a, 1.0), SavedGame(b, 5.0)))
        assertEquals(mapOf("2026-12-02" to 1, "2026-12-05" to 2), merged.debts)
        assertEquals(3, merged.forgiven)
    }

    @Test
    fun twoCopiesKeepEveryRewardEitherCollected() {
        val a = Game(baseline = 0, questFrom = "2026-11-30", claims = mapOf(T to listOf(1)), bonus = listOf("2026-11-30"))
        val b = Game(baseline = 0, questFrom = T, claims = mapOf(T to listOf(3), "2026-12-02" to listOf(1)), bonus = listOf(T))
        val merged = Game.merging(listOf(SavedGame(a, 1.0), SavedGame(b, 5.0)))
        assertEquals("2026-11-30", merged.questFrom)
        assertEquals(mapOf(T to listOf(1, 3), "2026-12-02" to listOf(1)), merged.claims)
        assertEquals(listOf("2026-11-30", T), merged.bonus)
    }

    @Test
    fun joiningKeepsBothSidesQuestStars() {
        val account = Game(baseline = 0, spent = 1, questFrom = T, claims = mapOf(T to listOf(1, 3)), bonus = listOf(T))
        val phone = Game(baseline = 0, questFrom = "2026-11-30", claims = mapOf(T to listOf(1)), bonus = listOf(T))
        val joined = account.combining(phone)
        assertTrue(joined.claims == mapOf(T to listOf(1, 3)) && joined.bonus == listOf(T) && joined.questFrom == "2026-11-30")
        assertEquals(account.stars(0).balance + phone.stars(0).balance, joined.stars(0).balance,
            "the same reward on both sides still pays both")
    }

    @Test
    fun joiningAnAccountKeepsWhatBothSidesOwe() {
        val account = Game(baseline = 0, spent = 2, debts = mapOf("2026-12-02" to 1), forgiven = 1)
        val phone = Game(baseline = 0, spent = 1, debts = mapOf("2026-12-02" to 2, "2026-12-03" to 1), forgiven = 3)
        val joined = account.combining(phone)
        assertEquals(mapOf("2026-12-02" to 3, "2026-12-03" to 1), joined.debts)
        assertEquals(4, joined.forgiven)
    }
}

class BonusMinimumTests {
    @kotlin.test.Test
    fun aDayNeedsThreeTasksAllTicked() {
        kotlin.test.assertEquals(3, Quest.BONUS_MINIMUM)
        kotlin.test.assertFalse(Quest.earnsBonus(0, 0))
        kotlin.test.assertFalse(Quest.earnsBonus(1, 1))
        kotlin.test.assertFalse(Quest.earnsBonus(2, 2))
        kotlin.test.assertTrue(Quest.earnsBonus(3, 3))
        kotlin.test.assertFalse(Quest.earnsBonus(4, 3))
        kotlin.test.assertTrue(Quest.earnsBonus(6, 6))
    }
}
