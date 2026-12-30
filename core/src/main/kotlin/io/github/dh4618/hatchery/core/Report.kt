package io.github.dh4618.hatchery.core

import java.text.Collator

// A range of days as a per-goal report.
//
// What happened on each day arrives through the task log's `tasksOn`, the same answer the
// day page shows — so the report cannot disagree with it. A repeat you skipped that day is
// "not due", not a miss: it never reaches here, and the denominator shrinks.

class Report(dates: List<DateKey>, log: TaskLog, goals: List<Goal>, presets: List<Preset>) {
    data class Repeat(
        val id: String,
        val name: String,
        val time: String?,
        /** One per day it was due, in date order: done or not. */
        val dots: List<Boolean>,
        val done: Int,
        val due: Int,
        /** The day of each dot. */
        val dates: List<DateKey> = emptyList(),
    )

    /** On-demand work is counted, not scored: completions only, folded by name. */
    data class OneOff(
        val key: String,
        val name: String,
        val count: Int,
        /** The days it was done, in date order. */
        val dates: List<DateKey> = emptyList(),
    )

    data class Section(
        /** null for "Others". */
        val goal: Goal?,
        val repeats: List<Repeat>,
        val oneOffs: List<OneOff>,
        val done: Int,
        val due: Int,
    )

    private class MutableRepeat(val id: String, val name: String, val time: String?) {
        val dots = ArrayList<Boolean>()
        val dates = ArrayList<DateKey>()
        var done = 0
        fun freeze() = Repeat(id, name, time, dots.toList(), done, dots.size, dates.toList())
    }

    private class MutableOneOff(val key: String, var name: String) {
        val dates = ArrayList<DateKey>()
    }

    private class Bucket {
        val repeats = LinkedHashMap<String, MutableRepeat>()
        val oneOffs = LinkedHashMap<String, MutableOneOff>()
    }

    /** In goal order; goals with nothing in the period are left out. */
    val sections: List<Section>
    /** Tasks with no goal we can find, if there were any. */
    val others: Section?

    /** Every section, "Others" last. */
    val all: List<Section> get() = sections + listOfNotNull(others)
    /** Everything ticked: each time a repeat was done, and every one-off. */
    val ticked: Int get() = all.sumOf { s -> s.done + s.oneOffs.sumOf { it.count } }
    /** Every repeat, scored together. */
    val done: Int get() = all.sumOf { it.done }
    val due: Int get() = all.sumOf { it.due }

    init {
        val known = goals.map { it.id }.toSet()
        val buckets = HashMap<String, Bucket>()
        // "Others" means no goal we can find, so a task whose goal was deleted lands
        // somewhere reachable rather than in a nameless section of its own.
        val keyFor = { goalId: String? -> goalId?.takeIf { it in known } ?: Goals.NO_GOAL_ID }

        for (ds in dates) {
            for (task in log.tasksOn(ds)) {
                val done = log.isDone(ds, task.id)
                val b = buckets.getOrPut(keyFor(task.goalId)) { Bucket() }
                if (task.isRecurring) {
                    val r = b.repeats.getOrPut(task.id) { MutableRepeat(task.id, task.name, task.time) }
                    r.dots.add(done)
                    r.dates.add(ds)
                    if (done) r.done += 1
                    continue
                }
                // Not done is not a failure for something with no schedule.
                if (!done) continue
                val name = Schedule.fold(task.name)
                if (name.isEmpty()) continue
                val o = b.oneOffs.getOrPut(name) { MutableOneOff(name, task.name) }
                o.name = task.name
                o.dates.add(ds)
            }
        }

        // A template is not a failure for going unused, and dropping it would lose the fact
        // that it exists. Its own spelling is the canonical one.
        for (p in presets) {
            val name = Schedule.fold(p.name)
            if (name.isEmpty()) continue
            val b = buckets.getOrPut(keyFor(p.goalId)) { Bucket() }
            val o = b.oneOffs[name]
            if (o != null) o.name = p.name else b.oneOffs[name] = MutableOneOff(name, p.name)
        }

        fun section(key: String, goal: Goal?): Section? {
            val b = buckets[key] ?: return null
            val repeats = b.repeats.values.map { it.freeze() }.stableSorted { a, x -> precedes(a.name, x.name) }
            // Most done first: the point of the list is which ones you actually got to.
            val oneOffs = b.oneOffs.values.map { OneOff(it.key, it.name, it.dates.size, it.dates.toList()) }.stableSorted { a, x ->
                if (a.count != x.count) a.count > x.count else precedes(a.name, x.name)
            }
            if (repeats.isEmpty() && oneOffs.isEmpty()) return null
            return Section(goal, repeats, oneOffs, repeats.sumOf { it.done }, repeats.sumOf { it.due })
        }
        sections = goals.mapNotNull { section(it.id, it) }
        others = section(Goals.NO_GOAL_ID, null)
    }

    companion object {
        /** Names in the order a person reads a list: the locale's collation, so case and
         *  accents do not split it — what iOS's localizedCompare and the browser's
         *  localeCompare do.
         *
         *  Both of those put a space before any letter, as Android's ICU collator does too,
         *  but the JDK's collator skips spaces — so on a computer running the tests, "  Laundry"
         *  would sort under L. A space is read as an underscore, which every one of them puts
         *  before letters and digits, so the order is the same everywhere. */
        fun precedes(a: String, b: String): Boolean = collator.compare(spaced(a), spaced(b)) < 0

        private val collator: Collator get() = Collator.getInstance()

        private fun spaced(s: String): String = buildString(s.length) { for (c in s) append(if (c.isWhitespace()) '_' else c) }

        /** Whole percent, and never NaN: no due days reports 0, which the caller shows as a
         *  dash rather than "0%". */
        fun percent(done: Int, due: Int): Int =
            if (due > 0) Math.round(done.toDouble() / due.toDouble() * 100).toInt() else 0
    }
}
