package io.github.dh4618.hatchery.core

// Every change a person can make, as what it does to the records a store holds and the
// documents it writes. Both stores apply the same edits — the phone's keeps the records in a
// file, the account's sends the writes to Firestore — so they cannot drift apart in what a
// change means: where a new item goes, what deleting a task takes with it, which copy of the
// hatchery is this device's.
//
// The same rules as the iOS app's ledger and cloud store.

sealed interface Write {
    data class Put(val kind: Documents.Kind, val id: String, val data: Document) : Write
    data class Delete(val kind: Documents.Kind, val id: String) : Write
}

/** The records after a change, and the writes that make it so. */
data class Change(val records: Records, val writes: List<Write>)

object Ledger {
    // ---- goals, repeats, presets: saved whole, by id, at the end of their list when new ----

    fun saveGoal(r: Records, goal: Goal): Change {
        val p = Positioned(goal, r.goals.firstOrNull { it.value.id == goal.id }?.position ?: Snapshot.nextPosition(r.goals.map { it.position }))
        return Change(r.copy(goals = upsert(r.goals, p) { it.value.id == goal.id }), listOf(Write.Put(Documents.Kind.GOALS, goal.id, Documents.goal(p))))
    }

    fun deleteGoal(r: Records, id: String): Change =
        Change(r.copy(goals = r.goals.filterNot { it.value.id == id }), listOf(Write.Delete(Documents.Kind.GOALS, id)))

    fun saveRepeat(r: Records, repeat: RepeatingTask): Change {
        val p = Positioned(repeat, r.repeats.firstOrNull { it.value.id == repeat.id }?.position ?: Snapshot.nextPosition(r.repeats.map { it.position }))
        return Change(r.copy(repeats = upsert(r.repeats, p) { it.value.id == repeat.id }), listOf(Write.Put(Documents.Kind.REPEATS, repeat.id, Documents.repeating(p))))
    }

    /** The repeat goes; the days it was ticked on keep their ticks, so the stars stay. */
    fun deleteRepeat(r: Records, id: String): Change =
        Change(r.copy(repeats = r.repeats.filterNot { it.value.id == id }), listOf(Write.Delete(Documents.Kind.REPEATS, id)))

    fun savePreset(r: Records, preset: Preset): Change {
        val p = Positioned(preset, r.presets.firstOrNull { it.value.id == preset.id }?.position ?: Snapshot.nextPosition(r.presets.map { it.position }))
        return Change(r.copy(presets = upsert(r.presets, p) { it.value.id == preset.id }), listOf(Write.Put(Documents.Kind.PRESETS, preset.id, Documents.preset(p))))
    }

    fun deletePreset(r: Records, id: String): Change =
        Change(r.copy(presets = r.presets.filterNot { it.value.id == id }), listOf(Write.Delete(Documents.Kind.PRESETS, id)))

    // ---- tasks with no day ----

    /** Saves a task with no day, at the end of its list when new. */
    fun saveUndated(r: Records, task: UndatedTask): Change {
        val p = Positioned(task, r.undated.firstOrNull { it.value.id == task.id }?.position ?: Snapshot.nextPosition(r.undated.map { it.position }))
        return Change(r.copy(undated = upsert(r.undated, p) { it.value.id == task.id }), listOf(Write.Put(Documents.Kind.UNDATED, task.id, Documents.undated(p))))
    }

    fun deleteUndated(r: Records, id: String): Change =
        Change(r.copy(undated = r.undated.filterNot { it.value.id == id }), listOf(Write.Delete(Documents.Kind.UNDATED, id)))

    // ---- tasks on days ----

    /** Puts a task on `date`, or — for one already saved — changes it and moves it there,
     *  keeping its place. */
    fun saveTask(r: Records, task: OneOffTask, date: DateKey): Change {
        val position = r.tasks.firstOrNull { it.task.id == task.id }?.position
            ?: Snapshot.nextPosition(r.tasks.filter { it.date == date }.map { it.position })
        val stored = StoredTask(task, date, position)
        return Change(r.copy(tasks = upsert(r.tasks, stored) { it.task.id == task.id }), listOf(Write.Put(Documents.Kind.TASKS, task.id, Documents.task(stored))))
    }

    /** The task goes from the day it is stored on, and so does its tick there. */
    fun deleteTask(r: Records, id: String): Change {
        val date = r.tasks.firstOrNull { it.task.id == id }?.date
        val writes = mutableListOf<Write>(Write.Delete(Documents.Kind.TASKS, id))
        var ticks = r.ticks
        if (date != null) {
            ticks = ticks.filterNot { it.date == date && it.taskId == id }
            writes.add(Write.Delete(Documents.Kind.TICKS, Documents.tickId(date, id)))
        }
        return Change(r.copy(tasks = r.tasks.filterNot { it.task.id == id }, ticks = ticks), writes)
    }

    /** Ticks or unticks: one record per task per day, saying the latest word. A tick remembers
     *  `tickedOn`, the day it was made — today — which its star counts toward under the daily
     *  limit. */
    fun setDone(r: Records, done: Boolean, taskId: String, date: DateKey, at: Double, tickedOn: DateKey? = null): Change {
        val tick = Tick(date, taskId, done, at, if (done) tickedOn else null)
        val ticks = r.ticks.filterNot { it.date == date && it.taskId == taskId } + tick
        return Change(r.copy(ticks = ticks), listOf(Write.Put(Documents.Kind.TICKS, Documents.tickId(date, taskId), Documents.tick(tick))))
    }

    /** Skips a repeat on one day. */
    fun skip(r: Records, repeatId: String, date: DateKey): Change {
        val skip = Skip(date, repeatId)
        val skips = r.skips.filterNot { it.date == date && it.repeatId == repeatId } + skip
        return Change(r.copy(skips = skips), listOf(Write.Put(Documents.Kind.SKIPS, Documents.skipId(date, repeatId), Documents.skip(skip))))
    }

    // ---- the hatchery ----

    /** This device's copy of the hatchery. `game` is built on the merge of every copy, so it
     *  already holds what the others did. */
    fun saveGame(r: Records, game: Game, device: String, at: Double): Change {
        val saved = SavedGame(game, at, device)
        return Change(r.copy(games = upsert(r.games, saved) { it.device == device }), listOf(Write.Put(Documents.Kind.GAMES, device, Documents.game(saved))))
    }

    // ---- many at once ----

    /** Replaces what a backup holds and leaves alone what it does not: a backup with no
     *  hatchery in it leaves the pets where they are. Every copy of the hatchery goes, so no
     *  other device's older copy is merged back in. */
    fun restore(r: Records, backup: Backup, device: String, at: Double): Change {
        var replaced = Records()
        val kinds = ArrayList<Documents.Kind>()
        backup.goals?.let { goals ->
            kinds.add(Documents.Kind.GOALS)
            replaced = replaced.copy(goals = goals.mapIndexed { i, g -> Positioned(g, i.toDouble()) })
        }
        backup.recurring?.let { recurring ->
            kinds.add(Documents.Kind.REPEATS)
            replaced = replaced.copy(repeats = recurring.mapIndexed { i, x -> Positioned(x, i.toDouble()) })
        }
        backup.presets?.let { presets ->
            kinds.add(Documents.Kind.PRESETS)
            replaced = replaced.copy(presets = presets.mapIndexed { i, x -> Positioned(x, i.toDouble()) })
        }
        backup.days?.let { days ->
            kinds += listOf(Documents.Kind.TASKS, Documents.Kind.TICKS, Documents.Kind.SKIPS)
            val tasks = ArrayList<StoredTask>()
            val ticks = ArrayList<Tick>()
            val skips = ArrayList<Skip>()
            for (date in days.keys.sorted()) {
                val day = days.getValue(date)
                day.oneOff.forEachIndexed { i, t -> tasks.add(StoredTask(t, date, i.toDouble())) }
                for ((taskId, done) in day.completed) ticks.add(Tick(date, taskId, done, at, if (done) day.tickedOn[taskId] else null))
                for (repeatId in day.removedRecurring) skips.add(Skip(date, repeatId))
            }
            replaced = replaced.copy(tasks = tasks, ticks = ticks, skips = skips)
        }
        backup.game?.let { game ->
            kinds.add(Documents.Kind.GAMES)
            replaced = replaced.copy(games = listOf(SavedGame(game, at, device)))
        }
        // A backup's days hold every task with a day; one from before missions has no list, and
        // restoring it clears the list too, so nothing waits that the backup never had.
        if (backup.days != null || backup.undated != null) {
            kinds.add(Documents.Kind.UNDATED)
            replaced = replaced.copy(undated = (backup.undated ?: emptyList()).mapIndexed { i, u -> Positioned(u, i.toDouble()) })
        }

        val writes = ArrayList<Write>()
        for (kind in kinds) for (id in Documents.ids(kind, r)) writes.add(Write.Delete(kind, id))
        for (doc in Documents.all(replaced)) writes.add(Write.Put(doc.kind, doc.id, doc.data))
        var next = r
        for (kind in kinds) {
            next = when (kind) {
                Documents.Kind.GOALS -> next.copy(goals = replaced.goals)
                Documents.Kind.REPEATS -> next.copy(repeats = replaced.repeats)
                Documents.Kind.PRESETS -> next.copy(presets = replaced.presets)
                Documents.Kind.TASKS -> next.copy(tasks = replaced.tasks)
                Documents.Kind.TICKS -> next.copy(ticks = replaced.ticks)
                Documents.Kind.SKIPS -> next.copy(skips = replaced.skips)
                Documents.Kind.GAMES -> next.copy(games = replaced.games)
                Documents.Kind.UNDATED -> next.copy(undated = replaced.undated)
            }
        }
        return Change(next, writes)
    }

    /** Adds records made elsewhere — a phone's, on its first sign-in (see `Records.joining`). */
    fun add(r: Records, add: Records): Change {
        var games = r.games
        for (g in add.games) games = upsert(games, g) { it.device == g.device }
        val next = r.copy(
            goals = r.goals + add.goals, repeats = r.repeats + add.repeats, presets = r.presets + add.presets,
            tasks = r.tasks + add.tasks, ticks = r.ticks + add.ticks, skips = r.skips + add.skips, games = games,
            undated = r.undated + add.undated,
        )
        return Change(next, Documents.all(add).map { Write.Put(it.kind, it.id, it.data) })
    }

    /** Everything, gone — once it is in an account, or with the account. */
    fun clear(r: Records): Change =
        Change(Records(), Documents.Kind.entries.flatMap { kind -> Documents.ids(kind, r).map { Write.Delete(kind, it) } })

    private fun <T> upsert(list: List<T>, item: T, matches: (T) -> Boolean): List<T> {
        val i = list.indexOfFirst(matches)
        return if (i < 0) list + item else list.mapIndexed { j, x -> if (j == i) item else x }
    }
}

/** A store's records as one JSON file — how the phone keeps them while nobody is signed in:
 *  `{collection: {document id: document}}`, the same documents the account holds. */
object RecordsFile {
    fun write(r: Records): String {
        val out = LinkedHashMap<String, LinkedHashMap<String, Document>>()
        for (kind in Documents.Kind.entries) out[kind.collection] = LinkedHashMap()
        for (doc in Documents.all(r)) out.getValue(doc.kind.collection)[doc.id] = doc.data
        return Json.write(out)
    }

    /** Null when the text is not a records file at all, so a damaged file is never read as an
     *  empty one and saved over. */
    fun read(text: String): Records? {
        val o = asObject(Json.parseOrNull(text)) ?: return null
        var r = Records()
        for (kind in Documents.Kind.entries) {
            val docs = asObject(o[kind.collection]) ?: continue
            r = Documents.read(kind, docs.mapNotNull { (id, d) -> asObject(d)?.let { id to it } }, r)
        }
        return r
    }
}
