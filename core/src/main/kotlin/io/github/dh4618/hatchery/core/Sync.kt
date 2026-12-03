package io.github.dh4618.hatchery.core

// Keeping a phone's copy of the account up to date without reading all of it again.
//
// Firestore charges a read for every document a listener returns, and a listener that has
// been away for more than half an hour reads its whole query again. Listening to a whole
// collection, an account read every record it has ever saved each time the app opened —
// a year of ticks, over and over. So instead:
//
// - Every document an app writes carries `updated`, the time it was written, in seconds
//   since 1970 by the writing device's clock.
// - A deletion writes a tombstone, `{deleted: true, updated}`, rather than deleting the
//   document, so a phone that only asks what changed still hears of it.
// - Once a phone has read the whole account from the server, it remembers when. From then
//   on it starts from what Firestore keeps on the phone (no reads) and listens only to the
//   documents updated since a day before it last synced — the day's overlap covers clocks
//   that disagree. Every week, and whenever the phone's copy looks empty, it reads the
//   whole account again, which also picks up anything written by an app too old to stamp
//   `updated`.
//
// The iOS app does the same (HatcheryCore/Sync.swift), with the same names and numbers.

object Sync {
    /** The field every written document carries: when it was written. */
    const val UPDATED = "updated"
    /** The field a tombstone carries. */
    const val DELETED = "deleted"

    /** How far before the last sync a phone looks again, for clocks that disagree. */
    const val OVERLAP_SECONDS = 24 * 60 * 60.0
    /** How long a phone goes on asking only for changes before reading everything again. */
    const val FULL_EVERY_SECONDS = 7 * 24 * 60 * 60.0

    /** When this phone last synced with the server, and when it last read everything, in
     *  seconds since 1970. */
    data class Marks(val last: Double? = null, val full: Double? = null)

    /** From when a launch's listeners should read, in seconds since 1970: null means
     *  everything. Everything when the phone has never read the whole account, when that was
     *  a week ago or more, when its copy holds nothing (cleared, or a new install), or when
     *  the clock has gone back before the last sync. */
    fun since(marks: Marks, cached: Boolean, now: Double): Double? {
        val last = marks.last ?: return null
        val full = marks.full ?: return null
        if (!cached || now - full >= FULL_EVERY_SECONDS || last > now || full > now) return null
        return last - OVERLAP_SECONDS
    }

    /** What to remember once every collection has been read from the server, for listeners
     *  that started at `started`. A full read is remembered as one. */
    fun synced(marks: Marks, started: Double, full: Boolean): Marks =
        Marks(last = started, full = if (full) started else marks.full)

    /** `doc`, saying when it was written. */
    fun stamped(doc: Document, at: Double): Document = doc + (UPDATED to at)

    /** What a deletion writes. */
    fun tombstone(at: Double): Document = mapOf(DELETED to true, UPDATED to at)

    fun isTombstone(doc: Document): Boolean = doc[DELETED] == true

    /** One document a listener reported: there now, with these fields, or gone. */
    sealed class Change {
        data class Put(val id: String, val data: Document) : Change()
        data class Gone(val id: String) : Change()
    }

    /** The documents held for one collection, after what a listener reported. A tombstone
     *  takes its document away, as a deletion does. */
    fun apply(changes: List<Change>, docs: MutableMap<String, Document>) {
        for (change in changes) when (change) {
            is Change.Put -> if (isTombstone(change.data)) docs.remove(change.id) else docs[change.id] = change.data
            is Change.Gone -> docs.remove(change.id)
        }
    }

    /** The documents held for one collection, in a steady order, for `Documents.read`. */
    fun ordered(docs: Map<String, Document>): List<Pair<String, Document>> =
        docs.keys.sorted().map { it to docs.getValue(it) }
}
