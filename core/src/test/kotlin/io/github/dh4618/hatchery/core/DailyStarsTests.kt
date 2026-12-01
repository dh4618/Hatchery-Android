package io.github.dh4618.hatchery.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The daily limit, beyond what the parity cases cover: how a tick's day is saved and read back
// — on the phone, in the account, in a backup — and how two devices' hatcheries agree about
// what is owed. The rules themselves are held to the web app's by ParityTests, and are the
// iOS app's DailyStarsTests, case for case.

private const val T = "2026-12-01"

private fun day(ticked: Int, on: DateKey?): Day = Day(
    completed = (0 until ticked).associate { "t$it" to true },
    tickedOn = if (on == null) emptyMap() else (0 until ticked).associate { "t$it" to on },
)

class DailyStarsTests {
    @Test
    fun aDayEarnsAtMostFive() {
        val g = Game(baseline = 0)
        assertEquals(5, Game.DAILY_STARS)
        assertEquals(3, DailyStars.counted(mapOf(T to day(3, T)), g, T))
        assertEquals(5, DailyStars.counted(mapOf(T to day(8, T)), g, T))
        val today = DailyStars.today(mapOf(T to day(8, T)), g, T)
        assertTrue(today.ticked == 8 && today.earned == 5 && today.isFull && !today.earnsMore)
    }

    @Test
    fun starsCountTowardTheDayOfTheTickNotTheTask() {
        val g = Game(baseline = 0)
        assertEquals(5, DailyStars.counted(mapOf("2026-11-24" to day(4, T), "2026-11-25" to day(4, T)), g, T))
        assertEquals(8, DailyStars.counted(mapOf("2026-11-24" to day(4, "2026-11-24"), "2026-11-25" to day(4, "2026-11-25")), g, T))
    }

    @Test
    fun ticksFromBeforeTheLimitKeepEveryStar() {
        val old = mapOf(T to day(9, null))
        assertEquals(9, DailyStars.counted(old, Game(baseline = 0), T))
        assertEquals(0, DailyStars.today(old, Game(baseline = 0), T).ticked)
    }

    @Test
    fun untickingWithNoStarsLeftOwesTomorrow() {
        val spentAll = Game(baseline = 0, spent = 3)
        val before = mapOf(T to day(3, T))
        assertNull(spentAll.settlingDebt(DailyStars.counted(before, spentAll, T), T))
        val d = before.getValue(T)
        val after = mapOf(T to d.copy(completed = d.completed + ("t0" to false), tickedOn = d.tickedOn - "t0"))
        val total = DailyStars.counted(after, spentAll, T)
        val settled = assertNotNull(spentAll.settlingDebt(total, T))
        assertEquals(mapOf("2026-12-02" to 1), settled.debts)
        assertEquals(1, settled.forgiven)
        assertEquals(0, settled.stars(total).balance)
        assertNull(settled.settlingDebt(total, T), "settled once")
        assertEquals(listOf(5, 4, 5), listOf(T, "2026-12-02", "2026-12-03").map { settled.dailyLimit(it) })
    }

    @Test
    fun moreThanADaysWorthCarriesOn() {
        val g = Game(baseline = 0, debts = mapOf("2026-12-02" to 7), forgiven = 7)
        assertEquals(listOf(0, 3, 5), listOf("2026-12-02", "2026-12-03", "2026-12-04").map { g.dailyLimit(it) })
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
    fun joiningAnAccountKeepsWhatBothSidesOwe() {
        val account = Game(baseline = 0, spent = 2, debts = mapOf("2026-12-02" to 1), forgiven = 1)
        val phone = Game(baseline = 0, spent = 1, debts = mapOf("2026-12-02" to 2, "2026-12-03" to 1), forgiven = 3)
        val joined = account.combining(phone)
        assertEquals(mapOf("2026-12-02" to 3, "2026-12-03" to 1), joined.debts)
        assertEquals(4, joined.forgiven)
    }
}
