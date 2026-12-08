package io.github.dh4618.hatchery.core

import java.time.Instant

// A backup: everything, as one JSON file the person keeps somewhere safe. The same file the
// iOS app writes, so a backup moves between the two.
//
// Restoring replaces what a backup holds and leaves alone what it does not — a backup with no
// `game`, say, leaves the pets where they are. Read forgivingly, like everything stored: a
// section of the wrong shape is treated as absent rather than failing the whole restore.

data class Backup(
    val exportedAt: String? = null,
    val goals: List<Goal>? = null,
    val recurring: List<RepeatingTask>? = null,
    val presets: List<Preset>? = null,
    val days: Map<DateKey, Day>? = null,
    val game: Game? = null,
    /** Tasks with no day; absent from backups made before missions, and from those with none. */
    val undated: List<UndatedTask>? = null,
) {
    /** The file's contents, readable by a person. */
    fun text(): String = Json.write(toJson(), pretty = true, sortKeys = true)

    fun toJson(): JsonObject = buildMap {
        exportedAt?.let { put("exportedAt", it) }
        goals?.let { l -> put("goals", l.map { it.toJson() }) }
        recurring?.let { l -> put("recurring", l.map { it.toJson() }) }
        presets?.let { l -> put("presets", l.map { it.toJson() }) }
        days?.let { d -> put("days", d.mapValues { it.value.toJson() }) }
        game?.let { put("game", it.toJson()) }
        undated?.let { l -> put("undated", l.map { it.toJson() }) }
    }

    companion object {
        /** Everything in a snapshot. `exportedAt` is seconds since 1970. */
        fun of(s: Snapshot, exportedAt: Double): Backup = Backup(
            exportedAt = Instant.ofEpochSecond(exportedAt.toLong()).toString(),
            goals = s.goals, recurring = s.recurring, presets = s.presets, days = s.days, game = s.game,
            undated = s.undated.takeIf { it.isNotEmpty() },
        )

        /** Reads a backup file; null if it is not one. */
        fun read(text: String): Backup? {
            val o = asObject(Json.parseOrNull(text)) ?: return null
            val backup = Backup(
                exportedAt = o.string("exportedAt"),
                goals = o.lossy("goals", Goal::read),
                recurring = o.lossy("recurring", RepeatingTask::read),
                presets = o.lossy("presets", Preset::read),
                days = readDays(o["days"]),
                // An object, not a list: a list in its place is not a hatchery.
                game = Game.read(o["game"]),
                undated = o.lossy("undated", UndatedTask::read),
            )
            val holdsAnything = backup.goals != null || backup.recurring != null || backup.presets != null ||
                backup.days != null || backup.game != null || backup.undated != null
            return if (holdsAnything) backup else null
        }

        /** The iOS app reads `days` as one strict map: a day that is not a day costs the whole
         *  section, not just that day. */
        private fun readDays(v: Any?): Map<DateKey, Day>? {
            val o = asObject(v) ?: return null
            val out = LinkedHashMap<DateKey, Day>()
            for ((k, d) in o) out[k] = Day.read(d) ?: return null
            return out
        }
    }
}
