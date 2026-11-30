package io.github.dh4618.hatchery.core

// What a goal is: its colour, its kind and whether it has been achieved.

object Goals {
    /** How many goal colours a palette has. A sixth goal wraps back to the first. */
    const val COLOR_SLOTS = 5

    /** "Others" — tasks with no goal we can find — is a pseudo-goal wherever goals are
     *  listed; this is its id wherever one is needed. */
    const val NO_GOAL_ID = "__no_goal__"

    /** Which of the palette's goal colours a goal wears, 0 to 4; null for no goal, which is
     *  drawn muted. Its place in the list unless its colour was cycled by hand. */
    fun colorIndex(goal: Goal?, goals: List<Goal>): Int? {
        if (goal == null || goal.id.isEmpty()) return null
        goal.colorSlot?.let { return wrap(it) }
        val index = goals.indexOfFirst { it.id == goal.id }.let { if (it < 0) 0 else it }
        return wrap(index)
    }

    internal fun wrap(slot: Int): Int = ((slot % COLOR_SLOTS) + COLOR_SLOTS) % COLOR_SLOTS

    /** The colour slot the next tap on a goal's badge moves it to. */
    fun nextColorSlot(goal: Goal, goals: List<Goal>): Int {
        val current = goal.colorSlot ?: goals.indexOfFirst { it.id == goal.id }
        return (current + 1) % COLOR_SLOTS
    }
}
