package io.github.dh4618.hatchery.core

import java.time.Instant
import java.time.ZoneId

// Date keys and the arithmetic on them, with no knowledge of tasks or storage.
//
// A day is a key, "YYYY-MM-DD": the local calendar date you are living in, not an instant.
// Keys compare correctly as plain strings, which every rule relies on — "is this before its
// start date" is `<` on two keys — so they stay strings, as they are in storage, rather than
// becoming dates that drag a time zone into every comparison.
//
// The arithmetic is civil-calendar maths on whole days (Howard Hinnant's algorithms). It has
// no time zone and no daylight saving to get wrong, and gives the same answer as the iOS app
// and the web prototype.

typealias DateKey = String

data class Civil(val year: Int, val month: Int, val day: Int)

object Dates {
    /** The weekday numbering the stored data uses: 0 is Sunday, as JavaScript's getDay(). */
    const val SUNDAY = 0

    /** Days since 1970-01-01 for a civil date. */
    fun dayNumber(year: Int, month: Int, day: Int): Int {
        val y = if (month <= 2) year - 1 else year
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val mp = if (month > 2) month - 3 else month + 9
        val doy = (153 * mp + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146_097 + doe - 719_468
    }

    /** The civil date for a count of days since 1970-01-01. */
    fun civil(dayNumber: Int): Civil {
        val z = dayNumber + 719_468
        val era = (if (z >= 0) z else z - 146_096) / 146_097
        val doe = z - era * 146_097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146_096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = if (mp < 10) mp + 3 else mp - 9
        return Civil(yoe + era * 400 + (if (m <= 2) 1 else 0), m, d)
    }

    fun parse(key: DateKey): Civil {
        val parts = key.split("-").filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: 0 }
        return Civil(parts.getOrElse(0) { 0 }, parts.getOrElse(1) { 1 }, parts.getOrElse(2) { 1 })
    }

    fun key(year: Int, month: Int, day: Int): DateKey = "$year-${pad(month)}-${pad(day)}"

    fun dayNumber(key: DateKey): Int = parse(key).let { dayNumber(it.year, it.month, it.day) }

    fun key(dayNumber: Int): DateKey = civil(dayNumber).let { key(it.year, it.month, it.day) }

    fun addDays(key: DateKey, n: Int): DateKey = key(dayNumber(key) + n)

    /** 0 is Sunday, 6 is Saturday. 1970-01-01 was a Thursday. */
    fun weekday(key: DateKey): Int {
        val w = (dayNumber(key) + 4) % 7
        return if (w < 0) w + 7 else w
    }

    fun dayOfMonth(key: DateKey): Int = parse(key).day

    fun daysInMonth(key: DateKey): Int {
        val p = parse(key)
        val (ny, nm) = if (p.month == 12) (p.year + 1) to 1 else p.year to (p.month + 1)
        return dayNumber(ny, nm, 1) - dayNumber(p.year, p.month, 1)
    }

    /** The Monday on or before `key`, matching the week strip. */
    fun startOfWeek(key: DateKey): DateKey {
        val w = weekday(key)
        return addDays(key, if (w == 0) -6 else 1 - w)
    }

    /** Where the week strip's arrows go from `key`, `weeks` on or back: on, to that week's
     *  Monday; back, to its Sunday, the day nearest the one you left. Today if that week holds
     *  today, so the way back to today is one tap. */
    fun weekJump(key: DateKey, weeks: Int, today: DateKey): DateKey {
        val monday = addDays(startOfWeek(key), weeks * 7)
        if (startOfWeek(today) == monday) return today
        return if (weeks < 0) addDays(monday, 6) else monday
    }

    /** Every key from `start` to `end` inclusive, ascending; empty if the range runs
     *  backwards, which is what a period starting after today does. */
    fun range(start: DateKey, end: DateKey): List<DateKey> {
        if (start.isEmpty() || end.isEmpty() || start > end) return emptyList()
        return (dayNumber(start)..dayNumber(end)).map { key(it) }
    }

    /** The key for the calendar day an instant falls on, where the person is. */
    fun keyAt(epochSeconds: Double, zone: ZoneId = ZoneId.systemDefault()): DateKey {
        val d = Instant.ofEpochMilli((epochSeconds * 1000).toLong()).atZone(zone).toLocalDate()
        return key(d.year, d.monthValue, d.dayOfMonth)
    }

    private fun pad(n: Int): String = if (n < 10) "0$n" else "$n"
}
