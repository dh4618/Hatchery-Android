package io.github.dh4618.hatchery.sync

import android.content.SharedPreferences
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import io.github.dh4618.hatchery.core.Change
import io.github.dh4618.hatchery.core.Document
import io.github.dh4618.hatchery.core.Documents
import io.github.dh4618.hatchery.core.Ledger
import io.github.dh4618.hatchery.core.Records
import io.github.dh4618.hatchery.core.Sync
import io.github.dh4618.hatchery.core.Write
import io.github.dh4618.hatchery.model.RecordStore
import kotlinx.coroutines.tasks.await

/** The account's store: Firestore, under `users/{uid}`, one collection per kind of record —
 *  the same documents the iOS app reads and writes (see docs/cloud-format.md).
 *
 *  Firestore keeps a copy on the phone, so this works offline: a change is in that copy at
 *  once and goes to the server when it can, and listeners hear about it — and about every
 *  other device's changes — as they land. What this holds is always the latest those
 *  listeners have said; a change also updates it straight away, so the next tap reads it.
 *
 *  It reads the whole account from the server only on a phone's first sync and once a week
 *  after. Otherwise it starts from Firestore's copy on the phone, which costs no reads, and
 *  listens only to what changed since a day before the last sync. Every write says when it
 *  was made, and a deletion leaves a tombstone, so that is enough. The rules are `Sync`, in
 *  the core; `prefs` remembers when this phone last synced. */
class CloudStore(
    val uid: String,
    private val device: String,
    private val prefs: SharedPreferences? = null,
) : RecordStore {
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
    /** The documents behind `records`, by collection and id, as the listeners last said. */
    private val docs = HashMap<Documents.Kind, MutableMap<String, Document>>()
    private val fromServer = HashSet<Documents.Kind>()
    private val listeners = ArrayList<ListenerRegistration>()
    private val db = FirebaseFirestore.getInstance()
    /** When this launch's listeners started, and whether they read everything. */
    private val started = System.currentTimeMillis() / 1000.0
    private var full = true
    /** What the phone's copy held for each collection, before listening. */
    private val cached = HashMap<Documents.Kind, List<Pair<String, Document>>>()
    private var stopped = false

    init {
        readCache()
    }

    /** Runs `action` once the account has been read from the server — now, if it has. */
    fun afterSync(action: () -> Unit) {
        if (isSynced) action() else whenSynced.add(action)
    }

    fun stop() {
        stopped = true
        for (l in listeners) l.remove()
        listeners.clear()
    }

    // ---- remembering when it synced ----

    private val marksKey get() = "sync.$uid"

    private var marks: Sync.Marks
        get() {
            // Kept as text: a Double would lose seconds as a Float, which is all prefs hold.
            val p = prefs ?: return Sync.Marks()
            return Sync.Marks(last = p.getString("$marksKey.last", null)?.toDoubleOrNull(), full = p.getString("$marksKey.full", null)?.toDoubleOrNull())
        }
        set(value) {
            val p = prefs ?: return
            p.edit().apply {
                if (value.last != null) putString("$marksKey.last", value.last.toString()) else remove("$marksKey.last")
                if (value.full != null) putString("$marksKey.full", value.full.toString()) else remove("$marksKey.full")
            }.apply()
        }

    // ---- reading ----

    private fun collection(kind: Documents.Kind): CollectionReference =
        db.collection("users").document(uid).collection(kind.collection)

    /** First, what the phone's copy already holds — read from the phone, so it costs nothing
     *  — to decide whether to ask the server for everything or only what changed. */
    private fun readCache() {
        for (kind in Documents.Kind.entries) {
            // Firestore calls back on the main thread.
            collection(kind).get(Source.CACHE).addOnCompleteListener { task ->
                val found = if (task.isSuccessful) task.result.documents.map { it.id to (it.data ?: emptyMap<String, Any?>()) } else emptyList()
                readFromCache(kind, found)
            }
        }
    }

    private fun readFromCache(kind: Documents.Kind, found: List<Pair<String, Document>>) {
        cached[kind] = found
        if (stopped || cached.size < Documents.Kind.entries.size) return
        val anything = cached.values.any { it.isNotEmpty() }
        val since = Sync.since(marks, cached = anything, now = started)
        full = since == null
        if (since != null) {
            // Only changes are coming, so start from everything the phone already has.
            for ((k, list) in cached) {
                Sync.apply(list.map { Sync.Change.Put(it.first, it.second) }, docs.getOrPut(k) { HashMap() })
                rebuild(k)
            }
            onChange?.invoke()
        }
        cached.clear()
        listen(since)
    }

    private fun listen(since: Double?) {
        for (kind in Documents.Kind.entries) {
            val query: Query = if (since == null) collection(kind) else collection(kind).whereGreaterThanOrEqualTo(Sync.UPDATED, since)
            listeners += query.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    onError?.invoke(error.message ?: error.toString())
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener
                val changes = snapshot.documentChanges.map {
                    if (it.type == DocumentChange.Type.REMOVED) Sync.Change.Gone(it.document.id)
                    else Sync.Change.Put(it.document.id, it.document.data)
                }
                received(kind, changes, fromServer = !snapshot.metadata.isFromCache)
            }
        }
    }

    private fun received(kind: Documents.Kind, changes: List<Sync.Change>, fromServer: Boolean) {
        Sync.apply(changes, docs.getOrPut(kind) { HashMap() })
        rebuild(kind)
        if (fromServer) this.fromServer.add(kind)
        onChange?.invoke()
        if (!isSynced && this.fromServer.size == Documents.Kind.entries.size) {
            isSynced = true
            marks = Sync.synced(marks, started = started, full = full)
            val actions = whenSynced.toList()
            whenSynced.clear()
            for (action in actions) action()
        }
    }

    /** `records` of one kind, from the documents behind them. */
    private fun rebuild(kind: Documents.Kind) {
        val part = Documents.read(kind, Sync.ordered(docs[kind] ?: emptyMap()), Records())
        records = when (kind) {
            Documents.Kind.GOALS -> records.copy(goals = part.goals)
            Documents.Kind.REPEATS -> records.copy(repeats = part.repeats)
            Documents.Kind.PRESETS -> records.copy(presets = part.presets)
            Documents.Kind.TASKS -> records.copy(tasks = part.tasks)
            Documents.Kind.TICKS -> records.copy(ticks = part.ticks)
            Documents.Kind.SKIPS -> records.copy(skips = part.skips)
            Documents.Kind.GAMES -> records.copy(games = part.games)
            Documents.Kind.UNDATED -> records.copy(undated = part.undated)
        }
    }

    // ---- changing ----

    override fun apply(edit: (Records) -> Change) {
        val change = edit(records)
        records = change.records
        for (w in change.writes) when (w) {
            is Write.Put -> docs.getOrPut(w.kind) { HashMap() }[w.id] = w.data
            is Write.Delete -> docs[w.kind]?.remove(w.id)
        }
        for (batch in batches(change.writes)) {
            batch.commit().addOnFailureListener { e -> onError?.invoke(e.message ?: e.toString()) }
        }
        onChange?.invoke()
    }

    /** Everything in the account, gone — for deleting the account. Waits for the server,
     *  since the account itself goes next and could not finish this afterwards. */
    suspend fun deleteEverything() {
        val change = Ledger.clear(records)
        for (batch in batches(change.writes, hard = true)) batch.commit().await()
        records = change.records
        docs.clear()
        marks = Sync.Marks()
        onChange?.invoke()
    }

    /** Firestore takes at most 500 writes in one batch. Every write says when it was made,
     *  and a deletion leaves a tombstone rather than nothing, so phones that only ask what
     *  changed hear of both — except when the account itself is going (`hard`). */
    private fun batches(writes: List<Write>, hard: Boolean = false): List<com.google.firebase.firestore.WriteBatch> {
        val at = System.currentTimeMillis() / 1000.0
        return writes.chunked(400).map { chunk ->
            val batch = db.batch()
            for (w in chunk) when (w) {
                is Write.Put -> batch.set(collection(w.kind).document(w.id), Sync.stamped(w.data, at))
                is Write.Delete ->
                    if (hard) batch.delete(collection(w.kind).document(w.id))
                    else batch.set(collection(w.kind).document(w.id), Sync.tombstone(at))
            }
            batch
        }
    }
}
