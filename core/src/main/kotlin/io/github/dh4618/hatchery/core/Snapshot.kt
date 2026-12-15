package io.github.dh4618.hatchery.core

// Everything the app knows, assembled from what is saved.
//
// Saved records are small and many — a goal, a task, a tick, a skipped repeat — because that
// is what syncs well: two devices editing different things never touch the same record. This
// file turns them back into the shapes the rules work on, and it is where the two things a
// sync can produce are resolved.
//
//   Order. Lists keep a position, and two devices adding at once can give two items the same
//   one. Ties break on id, so every device puts them in the same order.
//
//   Duplicates. A record identified by what it is about — the tick for one task on one day,
//   the one hatchery — can exist twice when two devices each create it before they have
//   heard from each other. Every device resolves them the same way.
//
// Times are seconds since 1970, as they are stored.

/** A record with a place in a list. */
data class Positioned<T>(val value: T, val position: Double)

/** A task stored on a day. */
data class StoredTask(val task: OneOffTask, val date: DateKey, val position: Double)

/** Whether a task was ticked on a day, and when that was last said. `on` is the day the tick
 *  was made — today, when it was ticked — which is the day its star counts toward under the
 *  daily limit; none for an untick, or a tick saved before the limit. */
data class Tick(val date: DateKey, val taskId: String, val done: Boolean, val at: Double, val on: DateKey? = null)

/** A repeat skipped on one day. */
data class Skip(val date: DateKey, val repeatId: String)

/** The hatchery as saved, and when — and, in the cloud, which device saved this copy. */
data class SavedGame(val game: Game, val at: Double, val device: String? = null)

class Snapshot(
    goals: List<Positioned<Goal>>,
    recurring: List<Positioned<RepeatingTask>>,
    presets: List<Positioned<Preset>>,
    tasks: List<StoredTask>,
    ticks: List<Tick>,
    skips: List<Skip>,
    games: List<SavedGame>,
    undated: List<Positioned<UndatedTask>> = emptyList(),
) {
    val goals: List<Goal> = ordered(goals) { it.id }
    /** Tasks with no day, in missions and in Someday, in their lists' order. A task planned for
     *  a day is on the day; if a sync left a copy on the list too, the day's wins. */
    val undated: List<UndatedTask> = tasks.map { it.task.id }.toSet().let { onDays -> ordered(undated) { it.id }.filter { it.id !in onDays } }
    val recurring: List<RepeatingTask> = ordered(recurring) { it.id }
    val presets: List<Preset> = ordered(presets) { it.id }
    val days: Map<DateKey, Day>
    val game: Game = Game.merging(games)

    init {
        val oneOff = HashMap<DateKey, MutableList<OneOffTask>>()
        val completed = HashMap<DateKey, MutableMap<String, Boolean>>()
        val removed = HashMap<DateKey, MutableList<String>>()
        val seenTasks = HashSet<String>()
        val inOrder = tasks.sortedWith(compareBy<StoredTask> { it.date }.thenBy { it.position }.thenBy { it.task.id })
        for (t in inOrder) if (seenTasks.add(t.task.id)) oneOff.getOrPut(t.date) { ArrayList() }.add(t.task)
        // The latest word on each tick wins; if two devices said it at the same instant, done
        // wins, so a tick is never lost to a tie.
        val latest = HashMap<String, Tick>()
        for (tick in ticks) {
            val key = "${tick.date}\u001F${tick.taskId}"
            val seen = latest[key]
            if (seen != null && (seen.at > tick.at || (seen.at == tick.at && seen.done))) continue
            latest[key] = tick
        }
        val tickedOn = HashMap<DateKey, MutableMap<String, DateKey>>()
        for (tick in latest.values) {
            completed.getOrPut(tick.date) { LinkedHashMap() }[tick.taskId] = tick.done
            val on = tick.on
            if (tick.done && !on.isNullOrEmpty()) tickedOn.getOrPut(tick.date) { LinkedHashMap() }[tick.taskId] = on
        }
        for (skip in skips) {
            val list = removed.getOrPut(skip.date) { ArrayList() }
            if (skip.repeatId !in list) list.add(skip.repeatId)
        }
        val out = HashMap<DateKey, Day>()
        for (date in oneOff.keys + completed.keys + removed.keys) {
            out[date] = Day(
                oneOff[date]?.toList() ?: emptyList(),
                completed[date]?.toMap() ?: emptyMap(),
                removed[date]?.sorted() ?: emptyList(),
                tickedOn[date]?.toMap() ?: emptyMap(),
            )
        }
        days = out
    }

    /** The task log the rules work on. */
    fun log(today: DateKey): TaskLog = TaskLog(days, recurring, today)

    companion object {
        val empty: Snapshot get() = Snapshot(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())

        /** By position, then id; the first of any repeated id. */
        fun <T> ordered(items: List<Positioned<T>>, id: (T) -> String): List<T> {
            val seen = HashSet<String>()
            return items
                .sortedWith(compareBy<Positioned<T>> { it.position }.thenBy { id(it.value) })
                .map { it.value }
                .filter { seen.add(id(it)) }
        }

        /** Where a new item goes: after everything already in the list. */
        fun nextPosition(after: List<Double>): Double = (after.maxOrNull() ?: -1.0) + 1
    }
}

/** One hatchery from however many copies were saved — normally one; more only when two
 *  devices each started one before syncing. Every device merges them the same way, and
 *  nothing anyone earned or raised is lost:
 *
 *  - every egg and creature in any copy is kept, at the furthest it got;
 *  - the stars spent are the most any copy spent, so nothing bought is refunded;
 *  - the baseline is the earliest, so nothing earned is forgotten;
 *  - everything bought in any copy is owned;
 *  - which pet is on show, what is in each slot and the pinned icon follow the copy saved
 *    last, since those are choices rather than progress. */
fun Game.Companion.merging(copies: List<SavedGame>): Game {
    if (copies.isEmpty()) return Game(baseline = 0)
    // Latest first; for copies saved at the same instant, the one that has spent more first,
    // then the rest of what it holds, so the order never depends on fetch order.
    val byRecency = copies.sortedWith { a, b ->
        when {
            a.at != b.at -> b.at.compareTo(a.at)
            a.game.spent != b.game.spent -> b.game.spent.compareTo(a.game.spent)
            else -> tieBreak(b.game).compareTo(tieBreak(a.game))
        }
    }
    if (byRecency.size == 1) return byRecency[0].game
    val latest = byRecency[0].game

    val order = ArrayList<String>()
    val merged = HashMap<String, Entry>()
    val creature = HashSet<String>()
    for (copy in byRecency.map { it.game }) {
        for ((entry, isCreature) in copy.creatures.map { it to true } + copy.eggs.map { it to false }) {
            if (isCreature) creature.add(entry.id)
            val known = merged[entry.id]
            if (known != null) {
                merged[entry.id] = known.copy(progress = maxOf(known.progress, entry.progress), species = known.species ?: entry.species)
            } else {
                order.add(entry.id)
                merged[entry.id] = entry
            }
        }
    }
    val owned = ArrayList<String>()
    for (id in byRecency.flatMap { it.game.owned }) if (id !in owned) owned.add(id)
    return latest.copy(
        creatures = order.filter { it in creature }.map { merged.getValue(it) },
        eggs = order.filter { it !in creature }.map { merged.getValue(it) },
        spent = copies.maxOf { it.game.spent },
        baseline = copies.mapNotNull { it.game.baseline }.minOrNull(),
        // Two devices noticing the same untick owe for it once: the most any copy says.
        debts = copies.fold(HashMap<DateKey, Int>()) { all, copy ->
            copy.game.debts.forEach { (d, n) -> all[d] = maxOf(all[d] ?: 0, n) }
            all
        }.toSortedMap().toMap(),
        forgiven = copies.maxOf { it.game.forgiven },
        // The quest: from its earliest start, every reward and bonus any copy collected.
        questFrom = copies.mapNotNull { it.game.questFrom }.minOrNull(),
        claims = unionOfClaims(copies.map { it.game.claims }),
        bonus = copies.flatMap { it.game.bonus }.distinct().sorted(),
        gifts = copies.flatMap { it.game.gifts }.distinct(),
        missionsFrom = copies.mapNotNull { it.game.missionsFrom }.minOrNull(),
        missionChests = mostOf(copies.map { it.game.missionChests }),
        owned = owned,
        // Where each pet lives is a choice, so the newest copy that says, per pet.
        homes = byRecency.reversed().fold(emptyMap()) { all, copy -> all + copy.game.homes },
        activeFrom = null,
    ).settled()
}

/** A total order on games saved at the same instant, from their contents — the same string
 *  the iOS app builds, so both platforms break a tie the same way. */
internal fun tieBreak(g: Game): String {
    val entries = (g.creatures + g.eggs).map { "${it.id}:${it.progress}" }.sorted().joinToString(",")
    val owned = g.owned.sorted().joinToString(", ", "[", "]") { "\"$it\"" }
    return "$owned|$entries|${g.activeId ?: ""}"
}
