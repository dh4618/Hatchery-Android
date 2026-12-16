package io.github.dh4618.hatchery.core

// The day page as data: which tasks show under the goal filter, the sections they fall into
// and in what order, and the counts on the goal pills.
//
// With `missions`, the pills and sections are categories: a mission's task falls under the
// mission's category (Missions.kt), or Others when it has none, and keep-until-complete tasks
// carried from earlier days come first, in "From earlier". Without it, the web prototype's
// layout, which the parity cases hold it to: every goal its own section and pill.

sealed interface GoalFilter {
    data class OfGoal(val id: String) : GoalFilter
    /** "Others": tasks with no goal id at all. */
    data object NoGoal : GoalFilter
}

/** `holding`: tasks just ticked or unticked, by id, with whether they were done before. They
 *  keep the place they had for a moment, so the row doesn't jump from under the finger; the
 *  counts go by what is done now. */
class DayView(
    all: List<TaskInstance>, completed: Map<String, Boolean>, allGoals: List<Goal>, filter: GoalFilter?,
    missions: Boolean = false, holding: Map<String, Boolean> = emptyMap(),
) {
    sealed interface SectionKind {
        /** Keep-until-complete tasks carried from earlier days, first of all. */
        data object Earlier : SectionKind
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
        val goals = if (missions) allGoals.filter { !it.isMission } else allGoals
        val parent = if (missions) allGoals.filter { it.isMission }.associate { it.id to it.parentId } else emptyMap()
        // A task's category: its goal's, or for a mission's task, the mission's.
        val category = { t: TaskInstance -> t.goalId?.let { id -> if (id in parent) parent[id] else id } }
        tasks = when (filter) {
            null -> all
            GoalFilter.NoGoal -> all.filter { category(it) == null }
            is GoalFilter.OfGoal -> all.filter { category(it) == filter.id }
        }
        // Everything with a time first in time order, then a group per goal in the pills'
        // order, then anything without a goal. Done tasks sink to the bottom of their own
        // section, and tasks that tie keep the order they were added in.
        val sunk = { t: TaskInstance -> holding[t.id] ?: isDone(t) }
        val doneLast = { a: TaskInstance, b: TaskInstance -> !sunk(a) && sunk(b) }
        val out = ArrayList<Section>()
        val earlier = if (missions) tasks.filter { it.carriedFrom != null }.stableSorted(doneLast) else emptyList()
        if (earlier.isNotEmpty()) out.add(Section(SectionKind.Earlier, earlier))
        val own = if (missions) tasks.filter { it.carriedFrom == null } else tasks
        val timed = own.filter { it.time != null }.stableSorted { a, b ->
            if (sunk(a) != sunk(b)) !sunk(a) else a.time!! < b.time!!
        }
        if (timed.isNotEmpty()) out.add(Section(SectionKind.Timed, timed))
        val untimed = own.filter { it.time == null }
        for (goal in goals) {
            val items = untimed.filter { category(it) == goal.id }.stableSorted(doneLast)
            if (items.isNotEmpty()) out.add(Section(SectionKind.OfGoal(goal), items))
        }
        val known = goals.map { it.id }.toSet()
        val others = untimed.filter { category(it).let { c -> c == null || c !in known } }.stableSorted(doneLast)
        if (others.isNotEmpty()) out.add(Section(SectionKind.Others, others))
        sections = out

        done = tasks.count(isDone)
        val counts = LinkedHashMap<String, Count>()
        for (t in all) {
            val key = category(t) ?: Goals.NO_GOAL_ID
            val c = counts[key] ?: Count()
            counts[key] = Count(c.done + (if (isDone(t)) 1 else 0), c.total + 1)
        }
        perGoal = counts
    }

    /** Every task shown and every one of them done — the header's mascot cheers. */
    val isFinished: Boolean get() = tasks.isNotEmpty() && done == tasks.size
}
