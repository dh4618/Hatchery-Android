package io.github.dh4618.hatchery.core

// The don't-forget extras of the Missions plan (docs/missions/MISSIONS-PLAN.md in the iOS
// repository, section 6): the chest for finishing a mission (design G). The deadline and
// Sunday reminders (designs C and F) are in Reminders.kt; Plan today (D) is
// Missions.planToday; the pet's note (E) is Up next's first task. The iOS app's
// MissionExtras.swift, rule for rule.

/** A mission achieved and its chest not yet collected. */
data class MissionChest(
    val missionId: String,
    val name: String,
    /** Its tasks done. */
    val tasks: Int,
    /** What the chest pays (Missions.chestStars). */
    val stars: Int,
    /** The day its first task was added or planned, if any is known. */
    val started: DateKey?,
)

/** The chests waiting: missions achieved since the account moved to missions, with a task
 *  done, whose chest nobody has collected. Goals achieved before then were paid under the old
 *  rules and pay nothing more. Reopening a mission before collecting puts its chest away;
 *  collected, it stays collected, however often it is reopened. */
fun Missions.chestsWaiting(goals: List<Goal>, log: TaskLog, undated: List<UndatedTask>, game: Game): List<MissionChest> {
    val from = game.missionsFrom ?: return emptyList()
    return goals.mapNotNull { g ->
        val achieved = g.achievedDate
        if (!g.isMission || achieved == null || achieved < from || g.id in game.missionChests) return@mapNotNull null
        val done = progress(g.id, log, undated).first
        if (done <= 0) return@mapNotNull null
        var started: DateKey? = null
        fun note(d: DateKey?) { if (d != null) started = started?.let { minOf(it, d) } ?: d }
        for (date in log.dates) for (t in log.days.getValue(date).oneOff) if (t.goalId == g.id) note(t.addedOn ?: date)
        for (u in undated) if (u.goalId == g.id) note(u.addedOn)
        MissionChest(g.id, g.name, done, chestStars(done), started)
    }
}

/** The badge on a mission's card for its tasks' own deadlines: how many fall due on the
 *  soonest one, if that is within MARK_DAYS (or passed) and before the mission's own deadline,
 *  which the card already shows. Null otherwise. */
fun Missions.soonestDue(missionId: String, log: TaskLog, undated: List<UndatedTask>, goals: List<Goal>): Pair<Int, DateKey>? {
    val own = goals.firstOrNull { it.id == missionId }?.deadline
    val dues = ArrayList<DateKey>()
    for (date in log.dates) for (t in log.days.getValue(date).oneOff) {
        if (t.goalId != missionId || log.doneOn[t.id] != null) continue
        deadline(t.deadline, t.goalId, goals)?.let { dues += it }
    }
    for (u in undated) if (u.goalId == missionId) deadline(u.deadline, u.goalId, goals)?.let { dues += it }
    val soonest = dues.minOrNull() ?: return null
    if (days(log.today, soonest) > MARK_DAYS || (own != null && soonest >= own)) return null
    return dues.count { it == soonest } to soonest
}

/** Collects a mission's chest: null if it was collected already. */
fun Game.claimingMissionChest(chest: MissionChest): Game? {
    if (chest.missionId in missionChests || chest.stars <= 0) return null
    return copy(missionChests = missionChests + (chest.missionId to minOf(chest.stars, Missions.CHEST_MAX)))
}

/** Several copies' mission chests together: each mission at the most any copy paid. */
internal fun mostOf(all: List<Map<String, Int>>): Map<String, Int> {
    val out = HashMap<String, Int>()
    for (m in all) for ((id, n) in m) out[id] = maxOf(out[id] ?: 0, n)
    return out.toSortedMap()
}
