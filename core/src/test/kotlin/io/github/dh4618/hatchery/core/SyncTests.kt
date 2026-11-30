package io.github.dh4618.hatchery.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Records as cloud documents, two hatcheries becoming one, and a phone's records joining an
// account — the iOS app's SyncTests, so the two apps agree on the account's format.

private const val T0 = 1_800_000_000.0

class DocumentTests {
    /** Through JSON and back, as a document database hands a document back: numbers as
     *  whatever the reader makes of them, not as the types they were written as. */
    private fun roundTrip(d: Document): Document = asObject(Json.parse(Json.write(d)))!!

    @Test
    fun everyKindReadsBackAsWritten() {
        val records = Records(
            goals = listOf(Positioned(Goal("g", "Home", "project", "2026-11-01", 3, "leaf"), 2.0)),
            repeats = listOf(Positioned(RepeatingTask("r", "Rent", "09:00", "g", "monthly", listOf(1, 2), listOf(31), "2026-01-01", "2027-01-01"), 0.5)),
            presets = listOf(Positioned(Preset("p", "Laundry", carryOver = true), 1.0)),
            tasks = listOf(StoredTask(OneOffTask("t", "Call", "10:30", "g", true), "2026-11-29", 3.0)),
            ticks = listOf(Tick("2026-11-29", "t", true, T0)),
            skips = listOf(Skip("2026-11-28", "r")),
            games = listOf(
                SavedGame(
                    Game(
                        baseline = 0, spent = 4, eggs = listOf(Entry("e", "fox", 0)), creatures = listOf(Entry("c", "cat", 2)),
                        activeId = "c", icon = Icon("cat", Stage.YOUNG), owned = listOf("cushion"), room = mapOf("nest" to "nest-woven"),
                    ),
                    T0, "phone",
                ),
            ),
        )
        var back = Records()
        for (kind in Documents.Kind.entries) {
            val docs = Documents.all(records).filter { it.kind == kind }.map { it.id to roundTrip(it.data) }
            back = Documents.read(kind, docs, back)
        }
        assertTrue(back.goals.map { it.value } == records.goals.map { it.value } && back.goals[0].position == 2.0)
        assertTrue(back.repeats.map { it.value } == records.repeats.map { it.value } && back.repeats[0].position == 0.5)
        assertEquals(records.presets.map { it.value }, back.presets.map { it.value })
        assertTrue(back.tasks.map { it.task } == records.tasks.map { it.task } && back.tasks[0].date == "2026-11-29" && back.tasks[0].position == 3.0)
        assertTrue(back.ticks.size == 1 && back.ticks[0].done && back.ticks[0].at == T0 && back.ticks[0].taskId == "t")
        assertTrue(back.skips.size == 1 && back.skips[0].repeatId == "r")
        assertTrue(back.games.size == 1 && back.games[0].game == records.games[0].game && back.games[0].device == "phone")
        assertEquals(Snapshot.of(records).days, Snapshot.of(back).days)
    }

    /** What the iOS app writes, field for field — the documents in docs/cloud-format.md. */
    @Test
    fun theDocumentsAreTheOnesTheIosAppWrites() {
        val goal = Documents.goal(Positioned(Goal("g", "Home"), 1.0))
        assertEquals(mapOf("id" to "g", "name" to "Home", "position" to 1.0), goal, "empty optional fields are left out")
        val task = Documents.task(StoredTask(OneOffTask("t", "Call", carryOver = true), "2026-11-29", 0.0))
        assertEquals(mapOf("id" to "t", "name" to "Call", "carryOver" to true, "date" to "2026-11-29", "position" to 0.0), task)
        val tick = Documents.tick(Tick("2026-11-29", "t", true, T0))
        assertEquals(mapOf("date" to "2026-11-29", "taskId" to "t", "done" to true, "at" to T0), tick)
        val game = Documents.game(SavedGame(Game(baseline = 0), T0, "phone"))
        assertEquals(
            mapOf(
                "baseline" to 0, "spent" to 0, "eggs" to emptyList<Any>(), "creatures" to emptyList<Any>(), "activeId" to null,
                "icon" to null, "owned" to emptyList<Any>(), "room" to emptyMap<String, Any>(), "at" to T0,
            ),
            game, "the hatchery writes its empty fields as null",
        )
    }

    @Test
    fun idsAreWhatTheyAreAbout() {
        val r = Records(ticks = listOf(Tick("2026-11-29", "a", true, T0)), skips = listOf(Skip("2026-11-29", "r")))
        assertEquals(listOf("2026-11-29_a"), Documents.ids(Documents.Kind.TICKS, r))
        assertEquals(listOf("2026-11-29_r"), Documents.ids(Documents.Kind.SKIPS, r))
    }

    @Test
    fun theDocumentsIdStandsForTheRecords() {
        assertEquals("real", Documents.goal("real", mapOf("id" to "stale", "name" to "Home", "position" to 1L))?.value?.id)
    }

    @Test
    fun somethingThatIsNotARecordIsSkipped() {
        assertNull(Documents.task("t", mapOf("name" to "No day")), "a task needs its day")
        assertNull(Documents.tick(mapOf("taskId" to "a")))
        assertEquals("", Documents.goal("g", mapOf("name" to 42L, "position" to "x"))?.value?.name, "a field of the wrong type costs that field")
        val r = Documents.read(
            Documents.Kind.TASKS,
            listOf("a" to mapOf("name" to "x"), "b" to mapOf("name" to "y", "date" to "2026-11-29")),
            Records(),
        )
        assertEquals(listOf("b"), r.tasks.map { it.task.id })
    }
}

class CombiningTests {
    @Test
    fun whatEachSpentCountsTogether() {
        // Each side earned on its own ticks; once both sets of ticks count, so does what each
        // spent, or the joined account would be handed the other side's stars free.
        val account = Game(baseline = 2, spent = 5)
        val phone = Game(baseline = 1, spent = 3)
        val joined = account.combining(phone)
        assertTrue(joined.baseline == 0 && joined.spent == 11)
        assertEquals(account.stars(12).balance + phone.stars(8).balance, joined.stars(20).balance)
    }

    @Test
    fun everythingRaisedIsKeptAndTheAccountsChoicesStand() {
        val account = Game(
            baseline = 0, spent = 3, eggs = listOf(Entry("a1")), creatures = listOf(Entry("a2", "fox", 2)),
            activeId = "a2", icon = Icon("fox", Stage.KID), owned = listOf("cushion"), room = mapOf("nest" to "nest-woven"),
        )
        val phone = Game(
            baseline = 0, spent = 2, eggs = listOf(Entry("p1", "frog", 0)), creatures = listOf(Entry("p2", "cat", 3)),
            activeId = "p2", icon = Icon("cat", Stage.ADULT), owned = listOf("cushion"), room = mapOf("carpet" to "carpet-round"),
        )
        val joined = account.combining(phone)
        assertTrue(joined.creatures.map { it.id } == listOf("a2", "p2") && joined.eggs.map { it.id } == listOf("a1", "p1"))
        assertTrue(joined.activeId == "a2" && joined.icon == Icon("fox", Stage.KID))
        assertEquals(listOf("cushion"), joined.owned)
        assertEquals(mapOf("nest" to "nest-woven", "carpet" to "carpet-round"), joined.room)
    }

    @Test
    fun anEmptyAccountTakesThePhonesHatchery() {
        val phone = Game(baseline = 0, spent = 2, creatures = listOf(Entry("c", "cat", 1)), activeId = "c")
        val joined = Game(baseline = 0).combining(phone)
        assertTrue(joined.creatures == phone.creatures && joined.activeId == "c" && joined.spent == 2)
    }

    @Test
    fun aCopySavedFromItOutweighsTheAccountsOldCopies() {
        val old = Game(baseline = 4, spent = 1, eggs = listOf(Entry("a")))
        val joined = old.combining(Game(baseline = 0, spent = 2, eggs = listOf(Entry("b"))))
        val merged = Game.merging(listOf(SavedGame(old, T0), SavedGame(joined, T0 + 1)))
        assertTrue(merged.spent == joined.spent && merged.baseline == 0)
        assertEquals(joined.stars(30).balance, merged.stars(30).balance)
    }
}

class JoiningTests {
    private val account = Records(
        goals = listOf(Positioned(Goal("g1", "Work"), 0.0), Positioned(Goal("g2", "Home"), 1.0)),
        tasks = listOf(StoredTask(OneOffTask("t1", "Account task"), "2026-11-29", 0.0)),
        ticks = listOf(Tick("2026-11-29", "t1", true, T0)),
        games = listOf(SavedGame(Game(baseline = 0, spent = 3, eggs = listOf(Entry("ae"))), T0, "ipad")),
    )

    @Test
    fun nothingLocalAddsNothing() {
        assertTrue(Records.joining(Records(), account, "phone", T0).isEmpty)
    }

    @Test
    fun newRecordsGoAfterTheAccountsOwn() {
        val local = Records(
            goals = listOf(Positioned(Goal("g9", "Garden"), 0.0), Positioned(Goal("g2", "Home (phone)"), 1.0)),
            tasks = listOf(StoredTask(OneOffTask("t9", "Phone task"), "2026-11-29", 0.0), StoredTask(OneOffTask("t8", "Earlier"), "2026-11-28", 0.0)),
        )
        val add = Records.joining(local, account, "phone", T0)
        assertEquals(listOf("g9"), add.goals.map { it.value.id }, "a goal the account already has is not overwritten")
        assertEquals(2.0, add.goals[0].position)
        assertEquals(listOf("t8", "t9"), add.tasks.map { it.task.id })
        assertEquals(1.0, add.tasks.firstOrNull { it.task.id == "t9" }?.position, "after the account's task on that day")
        assertEquals(0.0, add.tasks.firstOrNull { it.task.id == "t8" }?.position)
    }

    @Test
    fun theAccountsTickStandsAndTheRestAreAdded() {
        val local = Records(
            ticks = listOf(
                Tick("2026-11-29", "t1", false, T0 + 60),
                Tick("2026-11-29", "t9", true, T0),
                Tick("2026-11-29", "t9", false, T0 + 5),
            ),
        )
        val add = Records.joining(local, account, "phone", T0)
        assertTrue(add.ticks.size == 1 && add.ticks[0].taskId == "t9" && !add.ticks[0].done, "the latest local word")
    }

    @Test
    fun theHatcheriesAreCombinedIntoThisDevicesCopy() {
        val local = Records(games = listOf(SavedGame(Game(baseline = 0, spent = 2, eggs = listOf(Entry("pe"))), T0)))
        val add = Records.joining(local, account, "phone", T0)
        assertTrue(add.games.size == 1 && add.games[0].device == "phone")
        val after = Game.merging(account.games + add.games)
        assertTrue(after.eggs.map { it.id }.sorted() == listOf("ae", "pe") && after.spent == 5)
    }
}
