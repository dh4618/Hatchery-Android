package io.github.dh4618.hatchery.core

// What a goal is: its colour, its kind and whether it has been achieved.

object Goals {
    /** How many goal colours a palette has. A ninth category wears the first again. */
    const val COLOR_SLOTS = 8
    /** How many there were before eight. A goal from before `color` wears its `colorSlot`, or
     *  its place in the list, among these, as it always did. */
    const val LEGACY_SLOTS = 5

    /** "Others" — tasks with no goal we can find — is a pseudo-goal wherever goals are
     *  listed; this is its id wherever one is needed. */
    const val NO_GOAL_ID = "__no_goal__"

    /** Which of the palette's goal colours a goal wears; null for no goal, which is drawn
     *  muted. Its `color`; for one from before that, its place in the list unless its colour
     *  was cycled by hand, among the first five. */
    fun colorIndex(goal: Goal?, goals: List<Goal>): Int? {
        if (goal == null || goal.id.isEmpty()) return null
        goal.color?.let { return wrap(it, COLOR_SLOTS) }
        goal.colorSlot?.let { return wrap(it) }
        val index = goals.indexOfFirst { it.id == goal.id }.let { if (it < 0) 0 else it }
        return wrap(index)
    }

    internal fun wrap(slot: Int, slots: Int = LEGACY_SLOTS): Int = ((slot % slots) + slots) % slots

    /** The colour a new category gets, since none is chosen by hand: the one the fewest
     *  categories in use wear, the first of those on a tie. So the first eight all differ,
     *  and after that repeats spread out evenly. */
    fun freshColor(goals: List<Goal>): Int {
        val used = IntArray(COLOR_SLOTS)
        for (g in goals) if (!g.isMission && !g.isAchieved) colorIndex(g, goals)?.let { used[it] += 1 }
        return used.indices.minBy { used[it] }
    }

    /** Categories with no `color` yet, each given the one it wears now, to be saved: once
     *  written, adding or deleting a category moves nobody else's. */
    fun unwritten(goals: List<Goal>): List<Goal> =
        goals.filter { !it.isMission && it.color == null }.map { it.copy(color = colorIndex(it, goals)) }

    /** The colour slot the next tap on a goal's badge moves it to. */
    fun nextColorSlot(goal: Goal, goals: List<Goal>): Int {
        val current = goal.colorSlot ?: goals.indexOfFirst { it.id == goal.id }
        return (current + 1) % LEGACY_SLOTS
    }
}
