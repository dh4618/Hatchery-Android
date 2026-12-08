package io.github.dh4618.hatchery.core

// The daily quest, as the web app's game.js and the iOS app's Quest.swift have it.
//
// Stars come from the daily quest. Ticking tasks reaches its milestones — one task, three,
// five — and each pays its stars once a day, when you collect it. A tick counts on the day it
// was ticked, not the day its task is on, so a day pays at most `Quest.MAX`, however many tasks
// are ticked.
//
// A collected reward is kept. Unticking afterwards doesn't take it back, and ticking again
// doesn't pay it twice: what was collected is written down per day (`Game.claims`), and the
// stars are worked out from that list, so two devices collecting the same reward pay once.
//
// The all-done bonus: finish every task on today's page — at least `Quest.BONUS_MINIMUM` of
// them, so one small task can't earn it — and a chest pays `Quest.BONUS_STARS` more. Once
// collected it is kept, even if more tasks are added to the day after. Today's or nothing —
// not collected by midnight, it's gone. Whether today is all done is
// the caller's to say, since which tasks a day has is the schedule's business.

data class Milestone(val at: Int, val stars: Int)

object Quest {
    val milestones = listOf(Milestone(1, 1), Milestone(3, 2), Milestone(5, 2))
    /** The most a day's milestones pay. */
    val MAX = milestones.sumOf { it.stars }
    /** What the all-done bonus pays. */
    const val BONUS_STARS = 1
    /** How many tasks a day needs for its all-done bonus: the second milestone's count. */
    const val BONUS_MINIMUM = 3

    /** Whether a day with `tasks` tasks, `done` of them ticked, has earned its bonus. */
    fun earnsBonus(tasks: Int, done: Int): Boolean = tasks >= BONUS_MINIMUM && done >= tasks

    /** One milestone of one day: reached, and collected. */
    data class Step(val milestone: Milestone, val reached: Boolean, val claimed: Boolean) {
        val at: Int get() = milestone.at
        val stars: Int get() = milestone.stars
    }

    /** One day's quest: how many tasks were ticked that day, and where each milestone stands. */
    data class DayQuest(val date: DateKey, val ticked: Int, val steps: List<Step>) {
        /** The stars that day has paid. */
        val collected: Int get() = steps.filter { it.claimed }.sumOf { it.stars }
        val max: Int get() = MAX
    }

    fun day(days: Map<DateKey, Day>, game: Game, date: DateKey): DayQuest {
        val ticked = DailyStars.counts(days).byDay[date] ?: 0
        val claimed = game.claims[date].orEmpty()
        return DayQuest(date, ticked, milestones.map { Step(it, ticked >= it.at, it.at in claimed) })
    }

    /** A reward reached and not yet collected. */
    data class Reward(val date: DateKey, val at: Int, val stars: Int)

    /** Rewards waiting, oldest first: today's, and any left on an earlier day since the quest
     *  began. None before the quest has begun, and none for a day still to come. */
    fun pending(days: Map<DateKey, Day>, game: Game, today: DateKey): List<Reward> {
        val from = game.questFrom ?: return emptyList()
        return DailyStars.counts(days).byDay.keys.sorted().filter { it >= from && it <= today }.flatMap { date ->
            day(days, game, date).steps.filter { it.reached && !it.claimed }.map { Reward(date, it.at, it.stars) }
        }
    }
}

/** Today's all-done bonus. */
enum class BonusState(val raw: String) { LOCKED("locked"), READY("ready"), CLAIMED("claimed") }

/** Every star the quest has paid: its milestones, the bonuses, and the mission chests. */
val Game.questStars: Int
    get() = claims.values.sumOf { ats -> Quest.milestones.filter { it.at in ats }.sumOf { it.stars } } +
        bonus.size * Quest.BONUS_STARS + missionChests.values.sum()

/** Collect one reward: null unless it is waiting. */
fun Game.claimingReward(days: Map<DateKey, Day>, today: DateKey, date: DateKey, at: Int): Game? {
    if (Quest.pending(days, this, today).none { it.date == date && it.at == at }) return null
    val had = claims[date].orEmpty()
    val next = claims + (date to Quest.milestones.map { it.at }.filter { it == at || it in had })
    return copy(claims = next.toSortedMap().toMap())
}

fun Game.bonusState(today: DateKey, allDone: Boolean): BonusState = when {
    today in bonus -> BonusState.CLAIMED
    allDone && questFrom != null -> BonusState.READY
    else -> BonusState.LOCKED
}

fun Game.claimingBonus(today: DateKey, allDone: Boolean): Game? {
    if (bonusState(today, allDone) != BonusState.READY) return null
    return copy(bonus = (bonus + today).sorted())
}

/** Starting the hatchery and the quest. A new save gets both at once: the quest from today, and
 *  the baseline at what the old rules count with it, so stars start at zero. A save from before
 *  the quest gets `questFrom` alone — today's ticks then count toward today's quest instead, and
 *  are paid again by collecting it. Null when there is nothing to start. */
fun Game.startingQuest(days: Map<DateKey, Day>, today: DateKey): Game? {
    if (questFrom != null && baseline != null) return null
    val started = copy(questFrom = questFrom ?: today)
    return if (started.baseline == null) started.copy(baseline = DailyStars.counted(days, started, today)) else started
}

/** Every reward collected on any of `all`, per day, in milestone order. */
internal fun unionOfClaims(all: List<Map<DateKey, List<Int>>>): Map<DateKey, List<Int>> {
    val out = sortedMapOf<DateKey, List<Int>>()
    for (claims in all) for ((date, ats) in claims) {
        val had = out[date].orEmpty()
        out[date] = Quest.milestones.map { it.at }.filter { it in had || it in ats }
    }
    return out.toMap()
}
