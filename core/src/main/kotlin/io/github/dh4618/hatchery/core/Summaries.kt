package io.github.dh4618.hatchery.core

// Saying when a repeat happens, in either language.
//
// Takes the translate function and the weekday abbreviations, so the summary reads naturally
// in both languages — including the list separator, which is 、 rather than a comma in
// Chinese.

typealias Translate = (key: String, vars: Map<String, String>) -> String

object Summaries {
    /** "Every day", "Weekdays", "Weekends", or the days Monday-first. `weekdayAbbr` is
     *  Monday-first, as `Schedule.weekdayOrder`. */
    fun days(days: List<Int>?, t: Translate, weekdayAbbr: List<String>): String {
        val set = (days?.takeIf { it.isNotEmpty() } ?: Schedule.allDays).toSet()
        if (set.size == 7) return t("days.everyDay", emptyMap())
        if (set == setOf(1, 2, 3, 4, 5)) return t("days.weekdays", emptyMap())
        if (set == setOf(0, 6)) return t("days.weekends", emptyMap())
        return Schedule.weekdayOrder
            .filter { it in set }
            .joinToString(t("common.listSep", emptyMap())) { weekdayAbbr[Schedule.weekdayOrder.indexOf(it)] }
    }

    fun repeating(r: RepeatingTask, t: Translate, weekdayAbbr: List<String>, english: Boolean): String {
        if (!r.isMonthly) return days(r.days, t, weekdayAbbr)
        // 31 is always the last day of the month, since shorter months clamp onto it, so it
        // reads better named than as a date most months don't have.
        val list = r.monthDaysOrFirst.sorted().joinToString(t("common.listSep", emptyMap())) {
            if (it == 31) t("days.monthEnd", emptyMap())
            else t("days.dayOfMonth", mapOf("day" to if (english) ordinal(it) else it.toString()))
        }
        return t("days.monthlyOn", mapOf("days" to list))
    }

    /** "1st", "2nd", "3rd", "4th", "11th", "21st" — English ordinals. Languages that do not
     *  inflect them get the bare number, and their pattern adds whatever marker they need. */
    fun ordinal(n: Int): String {
        if (n % 100 in 11..13) return "${n}th"
        return when (n % 10) {
            1 -> "${n}st"
            2 -> "${n}nd"
            3 -> "${n}rd"
            else -> "${n}th"
        }
    }
}
