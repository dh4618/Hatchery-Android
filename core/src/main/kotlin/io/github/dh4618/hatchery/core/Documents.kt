package io.github.dh4618.hatchery.core

// Records as cloud documents: the shape each one is written in, and how it is read back —
// the format in the iOS repository's docs/cloud-format.md, which both apps write and read.
//
// A document is a plain map of JSON values — strings, numbers, booleans, null, lists and
// maps. The fields are the records' own fields, so a goal in the cloud reads exactly like a
// goal in a backup, plus what puts it back in place: its position in its list, the day a task
// is on, when a tick was said.
//
// Reading is as forgiving as everywhere else: a field of the wrong type costs that field, and
// a document that is not a record at all is skipped rather than failing the rest.
//
// Where they live, per account:
//
//     goals/{goal id}          repeats/{repeat id}        presets/{preset id}
//     tasks/{task id}          ticks/{date}_{task id}     skips/{date}_{repeat id}
//     games/{device id}        undated/{task id}

typealias Document = Map<String, Any?>

data class DocumentRef(val kind: Documents.Kind, val id: String, val data: Document)

object Documents {
    enum class Kind(val collection: String) {
        GOALS("goals"), REPEATS("repeats"), PRESETS("presets"), TASKS("tasks"), TICKS("ticks"), SKIPS("skips"), GAMES("games"),
        UNDATED("undated")
    }

    fun tickId(date: DateKey, taskId: String): String = "${date}_$taskId"
    fun skipId(date: DateKey, repeatId: String): String = "${date}_$repeatId"

    // ---- writing ----

    fun goal(p: Positioned<Goal>): Document = p.value.toJson() + ("position" to p.position)
    fun repeating(p: Positioned<RepeatingTask>): Document = p.value.toJson() + ("position" to p.position)
    fun preset(p: Positioned<Preset>): Document = p.value.toJson() + ("position" to p.position)
    fun task(t: StoredTask): Document = t.task.toJson() + mapOf("date" to t.date, "position" to t.position)
    /** `on`, the day the tick was made, only when there is one: an untick, or a tick saved
     *  before the daily limit, is written as it always was. */
    fun tick(t: Tick): Document = buildMap {
        put("date", t.date); put("taskId", t.taskId); put("done", t.done); put("at", t.at)
        val on = t.on
        if (t.done && !on.isNullOrEmpty()) put("on", on)
    }
    fun skip(s: Skip): Document = mapOf("date" to s.date, "repeatId" to s.repeatId)
    fun game(g: SavedGame): Document = g.game.toJson() + ("at" to g.at)
    /** A task with no day (Missions.kt). Its own collection, so an app from before missions
     *  never sees one. */
    fun undated(p: Positioned<UndatedTask>): Document = p.value.toJson() + ("position" to p.position)

    /** Every record as (kind, document id, document), for writing a set of records at once. */
    fun all(r: Records): List<DocumentRef> = buildList {
        for (g in r.goals) add(DocumentRef(Kind.GOALS, g.value.id, goal(g)))
        for (p in r.repeats) add(DocumentRef(Kind.REPEATS, p.value.id, repeating(p)))
        for (p in r.presets) add(DocumentRef(Kind.PRESETS, p.value.id, preset(p)))
        for (t in r.tasks) add(DocumentRef(Kind.TASKS, t.task.id, task(t)))
        for (t in r.ticks) add(DocumentRef(Kind.TICKS, tickId(t.date, t.taskId), tick(t)))
        for (s in r.skips) add(DocumentRef(Kind.SKIPS, skipId(s.date, s.repeatId), skip(s)))
        for (g in r.games) add(DocumentRef(Kind.GAMES, g.device ?: "unknown", game(g)))
        for (u in r.undated) add(DocumentRef(Kind.UNDATED, u.value.id, undated(u)))
    }

    // ---- reading ----
    //
    // The document's own id stands for the record's — a document renamed by hand still reads
    // as the record it is filed as.

    fun goal(id: String, d: Document): Positioned<Goal>? =
        Goal.read(d + ("id" to id))?.let { Positioned(it, number(d["position"]) ?: 0.0) }

    fun repeating(id: String, d: Document): Positioned<RepeatingTask>? =
        RepeatingTask.read(d + ("id" to id))?.let { Positioned(it, number(d["position"]) ?: 0.0) }

    fun preset(id: String, d: Document): Positioned<Preset>? =
        Preset.read(d + ("id" to id))?.let { Positioned(it, number(d["position"]) ?: 0.0) }

    fun task(id: String, d: Document): StoredTask? {
        val date = (d["date"] as? String)?.takeIf { it.isNotEmpty() } ?: return null
        val task = OneOffTask.read(d + ("id" to id)) ?: return null
        return StoredTask(task, date, number(d["position"]) ?: 0.0)
    }

    fun tick(d: Document): Tick? {
        val date = d["date"] as? String ?: return null
        val taskId = d["taskId"] as? String ?: return null
        val on = (d["on"] as? String)?.takeIf { it.isNotEmpty() }
        return Tick(date, taskId, d["done"] as? Boolean ?: false, number(d["at"]) ?: 0.0, on)
    }

    fun skip(d: Document): Skip? {
        val date = d["date"] as? String ?: return null
        val repeatId = d["repeatId"] as? String ?: return null
        return Skip(date, repeatId)
    }

    fun undated(id: String, d: Document): Positioned<UndatedTask>? =
        UndatedTask.read(d + ("id" to id))?.let { Positioned(it, number(d["position"]) ?: 0.0) }

    fun game(id: String, d: Document): SavedGame? =
        Game.read(d)?.let { SavedGame(it, number(d["at"]) ?: 0.0, id) }

    /** Reads one kind's documents into `records`, replacing what it held of that kind. */
    fun read(kind: Kind, docs: List<Pair<String, Document>>, records: Records): Records = when (kind) {
        Kind.GOALS -> records.copy(goals = docs.mapNotNull { goal(it.first, it.second) })
        Kind.REPEATS -> records.copy(repeats = docs.mapNotNull { repeating(it.first, it.second) })
        Kind.PRESETS -> records.copy(presets = docs.mapNotNull { preset(it.first, it.second) })
        Kind.TASKS -> records.copy(tasks = docs.mapNotNull { task(it.first, it.second) })
        Kind.TICKS -> records.copy(ticks = docs.mapNotNull { tick(it.second) })
        Kind.SKIPS -> records.copy(skips = docs.mapNotNull { skip(it.second) })
        Kind.GAMES -> records.copy(games = docs.mapNotNull { game(it.first, it.second) })
        Kind.UNDATED -> records.copy(undated = docs.mapNotNull { undated(it.first, it.second) })
    }

    /** The ids of what `records` holds of one kind, as its documents are named. */
    fun ids(kind: Kind, r: Records): List<String> = when (kind) {
        Kind.GOALS -> r.goals.map { it.value.id }
        Kind.REPEATS -> r.repeats.map { it.value.id }
        Kind.PRESETS -> r.presets.map { it.value.id }
        Kind.TASKS -> r.tasks.map { it.task.id }
        Kind.TICKS -> r.ticks.map { tickId(it.date, it.taskId) }
        Kind.SKIPS -> r.skips.map { skipId(it.date, it.repeatId) }
        Kind.GAMES -> r.games.map { it.device ?: "unknown" }
        Kind.UNDATED -> r.undated.map { it.value.id }
    }
}
