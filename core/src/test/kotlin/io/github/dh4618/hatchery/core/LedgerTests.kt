package io.github.dh4618.hatchery.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Every change as records and writes — and that the writes, applied to the documents the
// records were, give the documents the new records are. That is what lets the phone keep the
// records and the account keep the writes, and both mean the same thing.

private const val NOW = 1_800_000_000.0

class LedgerTests {
    /** The documents a set of records is, by collection and id. */
    private fun docs(r: Records): Map<String, Document> =
        Documents.all(r).associate { "${it.kind.collection}/${it.id}" to it.data }

    /** Applies a change's writes to the documents before it. */
    private fun applied(before: Records, change: Change): Map<String, Document> {
        val d = docs(before).toMutableMap()
        for (w in change.writes) when (w) {
            is Write.Put -> d["${w.kind.collection}/${w.id}"] = w.data
            is Write.Delete -> d.remove("${w.kind.collection}/${w.id}")
        }
        return d
    }

    private fun check(before: Records, change: Change): Records {
        assertEquals(docs(change.records), applied(before, change), "the writes say what the records say")
        return change.records
    }

    private val start = Records(
        goals = listOf(Positioned(Goal("g1", "Home"), 0.0)),
        tasks = listOf(StoredTask(OneOffTask("t1", "Read"), "2026-11-29", 0.0)),
        ticks = listOf(Tick("2026-11-29", "t1", true, NOW)),
        games = listOf(SavedGame(Game(baseline = 0), NOW, "other-phone")),
    )

    @Test
    fun newThingsGoAtTheEndAndChangedOnesKeepTheirPlace() {
        var r = check(start, Ledger.saveGoal(start, Goal("g2", "Work")))
        assertEquals(1.0, r.goals.first { it.value.id == "g2" }.position)
        r = check(r, Ledger.saveGoal(r, Goal("g1", "Home, renamed")))
        assertEquals(listOf("Home, renamed", "Work"), Snapshot.of(r).goals.map { it.name })

        r = check(r, Ledger.saveTask(r, OneOffTask("t2", "Write"), "2026-11-29"))
        assertEquals(1.0, r.tasks.first { it.task.id == "t2" }.position, "after the day's other task")
        r = check(r, Ledger.saveTask(r, OneOffTask("t3", "Elsewhere"), "2026-11-30"))
        assertEquals(0.0, r.tasks.first { it.task.id == "t3" }.position, "first on its own day")
        r = check(r, Ledger.saveTask(r, OneOffTask("t1", "Read more"), "2026-11-30"))
        assertEquals("2026-11-30", r.tasks.first { it.task.id == "t1" }.date, "moved to the day it was saved on")
    }

    @Test
    fun deletingATaskTakesItsTickOnItsDay() {
        val r = check(start, Ledger.deleteTask(start, "t1"))
        assertTrue(r.tasks.isEmpty() && r.ticks.isEmpty())
        assertEquals(0, Snapshot.of(r).log("2026-11-29").completedTotal)
    }

    @Test
    fun aTickIsOneRecordSayingTheLatestWord() {
        var r = check(start, Ledger.setDone(start, false, "t1", "2026-11-29", NOW + 5))
        assertEquals(1, r.ticks.size)
        assertEquals(false, Snapshot.of(r).days["2026-11-29"]?.completed?.get("t1"))
        r = check(r, Ledger.skip(r, "r1", "2026-11-29"))
        r = check(r, Ledger.skip(r, "r1", "2026-11-29"))
        assertEquals(1, r.skips.size)
    }

    @Test
    fun theHatcheryIsSavedAsThisDevicesCopy() {
        var r = check(start, Ledger.saveGame(start, Game(baseline = 0, spent = 1), "this-phone", NOW))
        r = check(r, Ledger.saveGame(r, Game(baseline = 0, spent = 2), "this-phone", NOW + 1))
        assertEquals(listOf("other-phone", "this-phone"), r.games.map { it.device })
        assertEquals(2, Snapshot.of(r).game.spent)
    }

    @Test
    fun aRestoreReplacesWhatTheBackupHoldsAndNothingElse() {
        val backup = Backup(
            goals = listOf(Goal("b1", "Restored")),
            days = mapOf("2026-12-01" to Day(listOf(OneOffTask("bt", "Back")), mapOf("bt" to true), listOf("r9"))),
            game = Game(baseline = 0, spent = 7),
        )
        val withPreset = Ledger.savePreset(start, Preset("p", "Keep me")).records
        val r = check(withPreset, Ledger.restore(withPreset, backup, "this-phone", NOW))
        val s = Snapshot.of(r)
        assertEquals(listOf("b1"), s.goals.map { it.id })
        assertEquals(listOf("p"), s.presets.map { it.id }, "what the backup does not hold stays")
        assertEquals(setOf("2026-12-01"), s.days.keys)
        assertEquals(listOf("r9"), s.days["2026-12-01"]?.removedRecurring)
        assertEquals(listOf("this-phone"), r.games.map { it.device }, "every other copy of the hatchery is gone")
        assertEquals(7, s.game.spent)
    }

    @Test
    fun joiningAndClearing() {
        val add = Records.joining(Records(goals = listOf(Positioned(Goal("mine", "Garden"), 0.0))), start, "this-phone", NOW)
        val r = check(start, Ledger.add(start, add))
        assertEquals(listOf("g1", "mine"), Snapshot.of(r).goals.map { it.id })
        val gone = check(r, Ledger.clear(r))
        assertTrue(gone.isEmpty)
    }

    @Test
    fun theFileReadsBackAsWritten() {
        val r = Ledger.saveRepeat(start, RepeatingTask("r", "Rent", freq = "monthly", monthDays = listOf(31))).records
        val back = assertNotNull(RecordsFile.read(RecordsFile.write(r)))
        assertEquals(docs(r), docs(back))
        assertTrue(RecordsFile.read(RecordsFile.write(Records()))!!.isEmpty)
        assertNull(RecordsFile.read("{\"goals\":"), "a damaged file is not an empty one")
    }
}
