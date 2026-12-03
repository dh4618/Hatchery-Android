package io.github.dh4618.hatchery.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Asking the server only for what changed — the iOS app's IncrementalSyncTests, so the two
// apps agree on when to read everything and how a change reaches the phone's copy.

private const val NOW = 1_800_000_000.0
private const val HOUR = 60 * 60.0
private const val DAY = 24 * HOUR

class IncrementalSyncTests {
    @Test
    fun aPhoneThatHasNeverSyncedReadsEverything() {
        assertNull(Sync.since(Sync.Marks(), cached = true, now = NOW))
        assertNull(Sync.since(Sync.Marks(last = NOW - HOUR), cached = true, now = NOW))
    }

    @Test
    fun afterAFullReadALaunchAsksForADayBeforeTheLastSync() {
        val marks = Sync.Marks(last = NOW - 3 * HOUR, full = NOW - 2 * DAY)
        assertEquals(NOW - 3 * HOUR - DAY, Sync.since(marks, cached = true, now = NOW))
    }

    @Test
    fun aWeekOnItReadsEverythingAgain() {
        assertNull(Sync.since(Sync.Marks(last = NOW - HOUR, full = NOW - 7 * DAY), cached = true, now = NOW))
        assertNotNull(Sync.since(Sync.Marks(last = NOW - HOUR, full = NOW - 7 * DAY + 60), cached = true, now = NOW))
    }

    @Test
    fun anEmptyCopyOnThePhoneReadsEverything() {
        assertNull(Sync.since(Sync.Marks(last = NOW - HOUR, full = NOW - DAY), cached = false, now = NOW))
    }

    @Test
    fun aClockThatWentBackReadsEverything() {
        assertNull(Sync.since(Sync.Marks(last = NOW + HOUR, full = NOW - DAY), cached = true, now = NOW))
        assertNull(Sync.since(Sync.Marks(last = NOW - HOUR, full = NOW + HOUR), cached = true, now = NOW))
    }

    @Test
    fun aSyncIsRememberedFromWhenItsListenersStarted() {
        val before = Sync.Marks(last = NOW - DAY, full = NOW - 3 * DAY)
        assertEquals(Sync.Marks(last = NOW, full = NOW - 3 * DAY), Sync.synced(before, started = NOW, full = false))
        assertEquals(Sync.Marks(last = NOW, full = NOW), Sync.synced(before, started = NOW, full = true))
    }

    @Test
    fun everyWriteIsStampedAndADeletionIsATombstone() {
        val doc = Sync.stamped(mapOf("name" to "Home"), NOW)
        assertEquals("Home", doc["name"])
        assertEquals(NOW, doc[Sync.UPDATED])
        assertFalse(Sync.isTombstone(doc))
        val gone = Sync.tombstone(NOW)
        assertTrue(Sync.isTombstone(gone))
        assertEquals(NOW, gone[Sync.UPDATED])
    }

    @Test
    fun whatAListenerReportsUpdatesTheCopy() {
        val docs = mutableMapOf<String, Document>("a" to mapOf("n" to 1), "b" to mapOf("n" to 2), "c" to mapOf("n" to 3))
        Sync.apply(
            listOf(
                Sync.Change.Put("a", mapOf("n" to 10)),      // changed
                Sync.Change.Put("b", Sync.tombstone(NOW)),   // deleted, by a tombstone
                Sync.Change.Gone("c"),                       // deleted outright, by an older app
                Sync.Change.Put("d", mapOf("n" to 4)),       // new
                Sync.Change.Put("e", Sync.tombstone(NOW)),   // deleted before this phone saw it
            ),
            docs,
        )
        assertEquals(listOf("a", "d"), docs.keys.sorted())
        assertEquals(10, docs["a"]?.get("n"))
        assertEquals(listOf("a", "d"), Sync.ordered(docs).map { it.first })
    }

    @Test
    fun aStampedDocumentStillReadsAsItsRecord() {
        val goal = Positioned(Goal("g", "Home"), 1.0)
        val records = Documents.read(Documents.Kind.GOALS, listOf("g" to Sync.stamped(Documents.goal(goal), NOW)), Records())
        assertEquals(listOf(goal.value), records.goals.map { it.value })
        val none = Documents.read(Documents.Kind.TICKS, listOf("x" to Sync.tombstone(NOW)), Records())
        assertTrue(none.ticks.isEmpty())
    }
}
