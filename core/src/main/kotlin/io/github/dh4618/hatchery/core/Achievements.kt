package io.github.dh4618.hatchery.core

// Hidden achievements, as the web app's game.js and the iOS app's Achievements.swift have them.
//
// Some pets never come out of a store egg: each comes from a hidden achievement instead — the
// art names which (`Sprites.from`) — and arrives as an egg of its own the first time that
// achievement is met. Nothing lists them; the collection shows such a pet greyed out, with a
// hint. History counts: a best streak, a project and a long run of an every-day task from
// before any of this still earn their egg.

data class Achievement(
    /** A name, fixed: the art's `from` and every save's `gifts` refer to it, so `streak-5` keeps
     *  its id if its streak becomes seven days. */
    val id: String,
    val kind: Kind,
    /** The number it takes. Tuning, like the egg price, and expected to change. */
    val at: Int,
) {
    enum class Kind(val raw: String) { STREAK("streak"), PROJECT("project"), DAILY("daily") }
}

object Achievements {
    val STREAK_EGGS = listOf(5, 10)
    /** A project goal achieved with at least this many of its tasks ticked. */
    const val PROJECT_TASKS = 5
    /** Days running that an every-day repeating task is done. */
    const val DAILY_RUN = 30

    val all = listOf(
        Achievement("streak-5", Achievement.Kind.STREAK, STREAK_EGGS[0]),
        Achievement("streak-10", Achievement.Kind.STREAK, STREAK_EGGS[1]),
        Achievement("project", Achievement.Kind.PROJECT, PROJECT_TASKS),
        Achievement("daily-30", Achievement.Kind.DAILY, DAILY_RUN),
    )

    /** What the achievements are judged on: the best streak ever, the most ticked tasks under
     *  one achieved project goal, and the longest run of an every-day repeating task. `tasks`,
     *  how many tasks there are of any kind, brings the starter egg (Game.STARTER). */
    data class Facts(val streak: Int, val project: Int, val daily: Int, val tasks: Int = 0)

    fun facts(days: Map<DateKey, Day>, recurring: List<RepeatingTask>, goals: List<Goal>, today: DateKey, undated: Int = 0): Facts {
        val streak = Streak.of(days, today).longest

        // Which goal each task belongs to: repeating tasks by their goalId, one-off tasks by
        // theirs. A project counts every tick of its tasks.
        val goalOf = HashMap<String, String>()
        fun note(id: String, goal: String?) { if (!goal.isNullOrEmpty()) goalOf[id] = goal else goalOf.remove(id) }
        for (r in recurring) note(r.id, r.goalId)
        for (key in days.keys.sorted()) for (t in days.getValue(key).oneOff) note(t.id, t.goalId)
        val projects = goals.filter { it.kind == "project" && !it.achievedDate.isNullOrEmpty() }.map { it.id }.toSet()
        val perGoal = HashMap<String, Int>()
        for (day in days.values) for ((id, done) in day.completed) {
            val goal = goalOf[id]
            if (done && goal != null && goal in projects) perGoal[goal] = (perGoal[goal] ?: 0) + 1
        }
        val project = perGoal.values.maxOrNull() ?: 0

        // Every-day repeats: weekly on all seven days, walked from when each began to when it
        // ended, or today. A day it was skipped, or not done, ends the run.
        var daily = 0
        for (r in recurring) {
            val created = r.createdDate
            if (r.isMonthly || created.isNullOrEmpty()) continue
            val weekdays = r.days?.takeIf { it.isNotEmpty() } ?: listOf(0, 1, 2, 3, 4, 5, 6)
            if (!(0..6).all { it in weekdays }) continue
            val end = r.endDate
            val last = if (!end.isNullOrEmpty() && end < today) end else today
            var run = 0
            var date: String = created
            while (date <= last) {
                run = if (days[date]?.completed?.get(r.id) == true) run + 1 else 0
                daily = maxOf(daily, run)
                date = Dates.addDays(date, 1)
            }
        }
        val tasks = recurring.size + undated + days.values.sumOf { it.oneOff.size }
        return Facts(streak, project, daily, tasks)
    }

    /** The achievements met, in order. */
    fun earned(facts: Facts): List<String> = all.filter {
        when (it.kind) {
            Achievement.Kind.STREAK -> facts.streak >= it.at
            Achievement.Kind.PROJECT -> facts.project >= it.at
            Achievement.Kind.DAILY -> facts.daily >= it.at
        }
    }.map { it.id }

    /** An earned egg not yet arrived: the achievement, and the pet it brings; null for the
     *  starter's, still in its blind box. */
    data class Gift(val id: String, val species: String?)

    /** A pet not yet had, and the achievement it comes from, if any. */
    data class Unmet(val species: String, val from: String?)
}

/** The eggs earned and not yet arrived: an achievement met, a pet drawn that comes from it, and
 *  its egg not yet given. In achievement order — after the starter egg: the first task's gift
 *  to an account with no pets at all, so a hatchery started before it never gets one. */
fun Game.giftsWaiting(facts: Achievements.Facts, from: Map<String, String> = Sprites.from): List<Achievements.Gift> {
    val given = gifts.toSet()
    val starter = if (facts.tasks > 0 && Game.STARTER_GIFT !in given && eggs.isEmpty() && creatures.isEmpty()) {
        listOf(Achievements.Gift(Game.STARTER_GIFT, null))
    } else emptyList()
    return starter + Achievements.earned(facts).filter { it !in given }.mapNotNull { id ->
        Sprites.speciesIds.firstOrNull { from[it] == id }?.let { Achievements.Gift(id, it) }
    }
}

/** The starter egg, until the hatchery's first pet hatches: still in its blind box (no species
 *  yet), then an egg. */
val Game.starterEgg: Entry?
    get() = if (Game.STARTER_GIFT in gifts && creatures.isEmpty()) eggs.firstOrNull { it.species != null } ?: eggs.firstOrNull() else null

/** Taking an earned egg in: an opened egg of its pet, from scratch — the starter's still in its
 *  blind box — and the achievement written down so it never pays again. Null when it isn't waiting — and when the shelf is full, which
 *  is how it waits on the doorstep until a hatch makes room. */
fun Game.acceptingGift(id: String, eggId: String, facts: Achievements.Facts, from: Map<String, String> = Sprites.from): Game? {
    val gift = giftsWaiting(facts, from).firstOrNull { it.id == id } ?: return null
    if (eggs.size >= Game.MAX_EGGS) return null
    return copy(eggs = eggs + Entry(eggId, gift.species, 0), gifts = gifts + id)
}

/** The pets not yet had — no egg of one, no creature — for the collection to show greyed out,
 *  each with the achievement it comes from, if any. An archived pet is not among them: there
 *  is no meeting one any more. */
fun Game.undiscovered(from: Map<String, String> = Sprites.from, archived: List<String> = Sprites.archived): List<Achievements.Unmet> {
    val had = (eggs + creatures).mapNotNull { it.species }.toSet()
    return Sprites.speciesIds.filter { it !in had && it !in archived }.map { Achievements.Unmet(it, from[it]) }
}
