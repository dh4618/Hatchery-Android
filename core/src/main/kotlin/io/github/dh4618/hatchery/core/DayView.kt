package io.github.dh4618.hatchery.core

// The day page as data: which tasks show under the goal filter, the sections they fall into
// and in what order, and the counts on the goal pills.

sealed interface GoalFilter {
    data class OfGoal(val id: String) : GoalFilter
    /** "Others": tasks with no goal id at all. */
    data object NoGoal : GoalFilter
}

class DayView(all: List<TaskInstance>, completed: Map<String, Boolean>, goals: List<Goal>, filter: GoalFilter?) {
    sealed interface SectionKind {
        data object Timed : SectionKind
        data class OfGoal(val goal: Goal) : SectionKind
        data object Others : SectionKind
    }

    data class Section(val kind: SectionKind, val tasks: List<TaskInstance>)

    data class Count(val done: Int = 0, val total: Int = 0)

    /** The tasks the filter lets through. */
    val tasks: List<TaskInstance>
    val sections: List<Section>
    /** How many of `tasks` are done — so the progress bar follows the filter. */
    val done: Int
    /** Per goal id, from the whole day so every pill keeps its own total while one of them
     *  is selected. Tasks with no goal id count under `Goals.NO_GOAL_ID`. */
    val perGoal: Map<String, Count>

    init {
        val isDone = { t: TaskInstance -> completed[t.id] == true }
        tasks = when (filter) {
            null -> all
            GoalFilter.NoGoal -> all.filter { it.goalId == null }
            is GoalFilter.OfGoal -> all.filter { it.goalId == filter.id }
        }
        // Everything with a time first in time order, then a group per goal in the pills'
        // order, then anything without a goal. Done tasks sink to the bottom of their own
        // section, and tasks that tie keep the order they were added in.
        val doneLast = { a: TaskInstance, b: TaskInstance -> !isDone(a) && isDone(b) }
        val out = ArrayList<Section>()
        val timed = tasks.filter { it.time != null }.stableSorted { a, b ->
            if (isDone(a) != isDone(b)) !isDone(a) else a.time!! < b.time!!
        }
        if (timed.isNotEmpty()) out.add(Section(SectionKind.Timed, timed))
        val untimed = tasks.filter { it.time == null }
        for (goal in goals) {
            val items = untimed.filter { it.goalId == goal.id }.stableSorted(doneLast)
            if (items.isNotEmpty()) out.add(Section(SectionKind.OfGoal(goal), items))
        }
        val known = goals.map { it.id }.toSet()
        val others = untimed.filter { it.goalId == null || it.goalId !in known }.stableSorted(doneLast)
        if (others.isNotEmpty()) out.add(Section(SectionKind.Others, others))
        sections = out

        done = tasks.count(isDone)
        val counts = LinkedHashMap<String, Count>()
        for (t in all) {
            val key = t.goalId ?: Goals.NO_GOAL_ID
            val c = counts[key] ?: Count()
            counts[key] = Count(c.done + (if (isDone(t)) 1 else 0), c.total + 1)
        }
        perGoal = counts
    }

    /** Every task shown and every one of them done — the header's mascot cheers. */
    val isFinished: Boolean get() = tasks.isNotEmpty() && done == tasks.size
}
