package io.github.dh4618.hatchery.core

// Everything saved, as the records a store holds, and how one store's records join
// another's — what happens the first time a phone that has been used signed out signs in to
// an account.

/** What a store holds: small records, each with what it needs to be put back in order.
 *  `Snapshot.of` turns them into goals, days and the hatchery. */
data class Records(
    val goals: List<Positioned<Goal>> = emptyList(),
    val repeats: List<Positioned<RepeatingTask>> = emptyList(),
    val presets: List<Positioned<Preset>> = emptyList(),
    val tasks: List<StoredTask> = emptyList(),
    val ticks: List<Tick> = emptyList(),
    val skips: List<Skip> = emptyList(),
    val games: List<SavedGame> = emptyList(),
    /** Tasks with no day, in missions and in Someday (Missions.kt). */
    val undated: List<Positioned<UndatedTask>> = emptyList(),
) {
    val isEmpty: Boolean
        get() = goals.isEmpty() && repeats.isEmpty() && presets.isEmpty() && tasks.isEmpty() &&
            ticks.isEmpty() && skips.isEmpty() && games.isEmpty() && undated.isEmpty()

    companion object {
        /** What `local` adds to `account` when they become one, as records to write to the
         *  account. Nothing already in the account is changed:
         *
         *  - goals, repeats, presets and tasks the account does not have are added after its
         *    own, in the order they were in;
         *  - a tick or a skip is added if the account has none for that task on that day — if
         *    it has, the account's word stands;
         *  - the two hatcheries are combined (see `Game.combining`) into one copy, saved as
         *    `device`'s.
         *
         *  Ids decide what is "the same": records made on different devices never share one,
         *  so two goals both called "Home" are kept as two, for the person to tidy. */
        fun joining(local: Records, account: Records, device: String, now: Double): Records {
            fun <T> appended(mine: List<Positioned<T>>, theirs: List<Positioned<T>>, id: (T) -> String): List<Positioned<T>> {
                val known = theirs.map { id(it.value) }.toSet()
                var next = Snapshot.nextPosition(theirs.map { it.position })
                val out = ArrayList<Positioned<T>>()
                for (item in mine.sortedBy { it.position }) {
                    if (id(item.value) in known) continue
                    out.add(Positioned(item.value, next))
                    next += 1
                }
                return out
            }

            val knownTasks = account.tasks.map { it.task.id }.toSet()
            val lastOnDay = HashMap<DateKey, Double>()
            for (t in account.tasks) lastOnDay[t.date] = maxOf(lastOnDay[t.date] ?: -1.0, t.position)
            val tasks = ArrayList<StoredTask>()
            for (t in local.tasks.sortedWith(compareBy<StoredTask> { it.date }.thenBy { it.position })) {
                if (t.task.id in knownTasks) continue
                val position = (lastOnDay[t.date] ?: -1.0) + 1
                lastOnDay[t.date] = position
                tasks.add(StoredTask(t.task, t.date, position))
            }

            val knownTicks = account.ticks.map { Documents.tickId(it.date, it.taskId) }.toSet()
            val seenTicks = HashSet<String>()
            val ticks = ArrayList<Tick>()
            // Latest first, so a key that appears twice locally keeps its latest word.
            for (tick in local.ticks.sortedByDescending { it.at }) {
                val key = Documents.tickId(tick.date, tick.taskId)
                if (key in knownTicks || !seenTicks.add(key)) continue
                ticks.add(tick)
            }
            ticks.sortWith(compareBy<Tick> { it.date }.thenBy { it.taskId })

            val knownSkips = account.skips.map { Documents.skipId(it.date, it.repeatId) }.toSet()
            val seenSkips = HashSet<String>()
            val skips = local.skips.filter {
                val key = Documents.skipId(it.date, it.repeatId)
                key !in knownSkips && seenSkips.add(key)
            }

            val games = if (local.games.isEmpty()) emptyList() else {
                val combined = Game.merging(account.games).combining(Game.merging(local.games))
                listOf(SavedGame(combined, now, device))
            }
            return Records(
                goals = appended(local.goals, account.goals) { it.id },
                repeats = appended(local.repeats, account.repeats) { it.id },
                presets = appended(local.presets, account.presets) { it.id },
                tasks = tasks, ticks = ticks, skips = skips, games = games,
                undated = appended(local.undated, account.undated) { it.id },
            )
        }
    }
}

fun Snapshot.Companion.of(r: Records): Snapshot =
    Snapshot(r.goals, r.repeats, r.presets, r.tasks, r.ticks, r.skips, r.games, r.undated)

/** Two separate histories becoming one — a phone's hatchery joining the one already in an
 *  account. Not `merging`, which reconciles copies of *one* history: here each side's stars
 *  were earned on its own ticks, which now count together, so what each spent counts together
 *  too. `this` is the account's, and its choices — the one on show, the pinned icon, what is
 *  in each slot — stand where it made them.
 *
 *  The baseline is folded into what was spent, so the result starts from zero: a copy saved
 *  from it then outweighs any older copy of the account's in `merging`, which takes the most
 *  spent and the earliest baseline. */
fun Game.combining(other: Game): Game {
    val order = ArrayList<String>()
    val entries = HashMap<String, Entry>()
    val creature = HashSet<String>()
    val all = creatures.map { it to true } + eggs.map { it to false } +
        other.creatures.map { it to true } + other.eggs.map { it to false }
    for ((entry, isCreature) in all) {
        if (isCreature) creature.add(entry.id)
        val known = entries[entry.id]
        if (known != null) {
            entries[entry.id] = known.copy(progress = maxOf(known.progress, entry.progress), species = known.species ?: entry.species)
        } else {
            order.add(entry.id)
            entries[entry.id] = entry
        }
    }
    val owned = owned.toMutableList()
    for (id in other.owned) if (id !in owned) owned.add(id)
    return copy(
        spent = spent + other.spent + (baseline ?: 0) + (other.baseline ?: 0),
        baseline = 0,
        // What each side owed it still owes, and what each was let off counts together too.
        debts = (debts.keys + other.debts.keys).sorted().associateWith { (debts[it] ?: 0) + (other.debts[it] ?: 0) },
        // The quest's rewards are kept per day, so the same reward collected on both sides is
        // one entry once they are joined. Each side earned it on its own ticks, so the star the
        // union drops is let off instead, and neither side's balance shrinks.
        forgiven = forgiven + other.forgiven + questStars + other.questStars -
            Game(claims = unionOfClaims(listOf(claims, other.claims)), bonus = (bonus + other.bonus).distinct(),
                missionChests = mostOf(listOf(missionChests, other.missionChests))).questStars,
        questFrom = listOfNotNull(questFrom, other.questFrom).minOrNull(),
        claims = unionOfClaims(listOf(claims, other.claims)),
        bonus = (bonus + other.bonus).distinct().sorted(),
        gifts = (gifts + other.gifts).distinct(),
        missionsFrom = listOfNotNull(missionsFrom, other.missionsFrom).minOrNull(),
        missionChests = mostOf(listOf(missionChests, other.missionChests)),
        creatures = order.filter { it in creature }.map { entries.getValue(it) },
        eggs = order.filter { it !in creature }.map { entries.getValue(it) },
        owned = owned,
        activeId = activeId ?: other.activeId,
        icon = icon ?: other.icon,
        room = other.room + room,
        homes = other.homes + homes,
        activeFrom = null,
    ).settled()
}
