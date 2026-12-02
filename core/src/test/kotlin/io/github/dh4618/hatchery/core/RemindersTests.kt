package io.github.dh4618.hatchery.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RemindersTests {
    private val today = "2026-12-02"
    private fun ticked(keys: List<DateKey>) = keys.associateWith { Day(completed = mapOf("x" to true)) }
    private fun ago(n: Int) = Dates.addDays(today, -n)

    @Test
    fun aStreakNotYetKeptTodayIsRemindedAtThree() {
        val days = ticked(listOf(ago(1), ago(2), ago(3)))
        assertEquals(Reminders.StreakReminder(today, 3), Reminders.nextStreak(days, today, 9))
        assertEquals(Reminders.StreakReminder(today, 3), Reminders.nextStreak(days, today, 14))
        assertNull(Reminders.nextStreak(days, today, 15), "3pm has come: today's has gone")
    }

    @Test
    fun aDayAlreadyTickedWaitsForTomorrow() {
        val days = ticked(listOf(today, ago(1)))
        assertEquals(Reminders.StreakReminder(Dates.addDays(today, 1), 2), Reminders.nextStreak(days, today, 9))
        assertEquals(Reminders.StreakReminder(Dates.addDays(today, 1), 2), Reminders.nextStreak(days, today, 20))
    }

    @Test
    fun noStreakNoReminder() {
        assertNull(Reminders.nextStreak(emptyMap(), today, 9))
        assertNull(Reminders.nextStreak(ticked(listOf(ago(2), ago(3))), today, 9), "broken yesterday")
        assertEquals(Reminders.StreakReminder(Dates.addDays(today, 1), 1), Reminders.nextStreak(ticked(listOf(today)), today, 9))
    }
}
