package io.github.dh4618.hatchery.sync

import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import io.github.dh4618.hatchery.core.Change
import io.github.dh4618.hatchery.core.Documents
import io.github.dh4618.hatchery.core.Ledger
import io.github.dh4618.hatchery.core.Records
import io.github.dh4618.hatchery.core.Write
import io.github.dh4618.hatchery.model.RecordStore
import kotlinx.coroutines.tasks.await

/** The account's store: Firestore, under `users/{uid}`, one collection per kind of record —
 *  the same documents the iOS app reads and writes (see docs/cloud-format.md).
 *
 *  Firestore keeps a copy on the phone, so this works offline: a change is in that copy at
 *  once and goes to the server when it can, and listeners hear about it — and about every
 *  other device's changes — as they land. What this holds is always the latest those
 *  listeners have said; a change also updates it straight away, so the next tap reads it. */
class CloudStore(val uid: String, private val device: String) : RecordStore {
    override var onChange: (() -> Unit)? = null
    /** A write the server refused, or a listener that failed. */
    var onError: ((String) -> Unit)? = null

    /** Every kind has been read from the server, not only from the phone's copy — so what
     *  this holds is the account as it is, which is what a first sign-in needs before it
     *  adds the phone's records to it. */
    var isSynced = false
        private set
    override val isComplete: Boolean get() = isSynced
    private val whenSynced = ArrayList<() -> Unit>()

    override var records: Records = Records()
        private set
    private val fromServer = HashSet<Documents.Kind>()
    private val listeners = ArrayList<ListenerRegistration>()
    private val db = FirebaseFirestore.getInstance()

    init {
        listen()
    }

    /** Runs `action` once the account has been read from the server — now, if it has. */
    fun afterSync(action: () -> Unit) {
        if (isSynced) action() else whenSynced.add(action)
    }

    fun stop() {
        for (l in listeners) l.remove()
        listeners.clear()
    }

    // ---- reading ----

    private fun collection(kind: Documents.Kind): CollectionReference =
        db.collection("users").document(uid).collection(kind.collection)

    private fun listen() {
        for (kind in Documents.Kind.entries) {
            // Firestore calls back on the main thread.
            listeners += collection(kind).addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    onError?.invoke(error.message ?: error.toString())
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener
                val part = Documents.read(kind, snapshot.documents.map { it.id to (it.data ?: emptyMap()) }, Records())
                received(kind, part, fromServer = !snapshot.metadata.isFromCache)
            }
        }
    }

    private fun received(kind: Documents.Kind, part: Records, fromServer: Boolean) {
        records = when (kind) {
            Documents.Kind.GOALS -> records.copy(goals = part.goals)
            Documents.Kind.REPEATS -> records.copy(repeats = part.repeats)
            Documents.Kind.PRESETS -> records.copy(presets = part.presets)
            Documents.Kind.TASKS -> records.copy(tasks = part.tasks)
            Documents.Kind.TICKS -> records.copy(ticks = part.ticks)
            Documents.Kind.SKIPS -> records.copy(skips = part.skips)
            Documents.Kind.GAMES -> records.copy(games = part.games)
        }
        if (fromServer) this.fromServer.add(kind)
        onChange?.invoke()
        if (!isSynced && this.fromServer.size == Documents.Kind.entries.size) {
            isSynced = true
            val actions = whenSynced.toList()
            whenSynced.clear()
            for (action in actions) action()
        }
    }

    // ---- changing ----

    override fun apply(edit: (Records) -> Change) {
        val change = edit(records)
        records = change.records
        for (batch in batches(change.writes)) {
            batch.commit().addOnFailureListener { e -> onError?.invoke(e.message ?: e.toString()) }
        }
        onChange?.invoke()
    }

    /** Everything in the account, gone — for deleting the account. Waits for the server,
     *  since the account itself goes next and could not finish this afterwards. */
    suspend fun deleteEverything() {
        val change = Ledger.clear(records)
        for (batch in batches(change.writes)) batch.commit().await()
        records = change.records
        onChange?.invoke()
    }

    /** Firestore takes at most 500 writes in one batch. */
    private fun batches(writes: List<Write>) = writes.chunked(400).map { chunk ->
        val batch = db.batch()
        for (w in chunk) when (w) {
            is Write.Put -> batch.set(collection(w.kind).document(w.id), w.data)
            is Write.Delete -> batch.delete(collection(w.kind).document(w.id))
        }
        batch
    }
}
