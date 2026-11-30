package io.github.dh4618.hatchery.core

// When a repeating task happens lives on RepeatingTask.repeatsOn; the lists the forms and
// the week strip share live here.

object Schedule {
    val allDays = listOf(0, 1, 2, 3, 4, 5, 6)
    /** Monday-first, as the week strip and the weekday chips show it. 0 is Sunday. */
    val weekdayOrder = listOf(1, 2, 3, 4, 5, 6, 0)
    val monthDays = (1..31).toList()

    /** Two tasks are "the same activity" if their names match once trimmed and case-folded.
     *  Deliberately not comparing time. */
    fun sameTaskName(a: String?, b: String?): Boolean = fold(a) == fold(b)

    internal fun fold(s: String?): String = (s ?: "").trim().lowercase()
}
