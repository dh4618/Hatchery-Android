package io.github.dh4618.hatchery.core

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The task form's rules, the repeat summaries, and reading a backup.

private const val TODAY = "2026-11-18"
private fun newId(): String = UUID.randomUUID().toString()

class TaskFormTests {
    @Test
    fun anEmptyNameSavesNothing() {
        val f = TaskForm.adding(date = TODAY, today = TODAY)
        assertTrue(f.outcome(TODAY, ::newId) == null && !f.canSave)
        assertNull(f.copy(name = "   ").outcome(TODAY, ::newId))
    }

    @Test
    fun aOneOffGoesOnItsDay() {
        val f = TaskForm.adding(goalId = "g1", date = "2026-11-20", today = TODAY).copy(name = "  Buy milk ", carryOver = true)
        val o = assertIs<TaskForm.Outcome.Task>(f.outcome(TODAY) { "t1" })
        assertEquals(OneOffTask("t1", "Buy milk", goalId = "g1", carryOver = true), o.task)
        assertTrue(o.on == "2026-11-20" && o.alsoPreset == null)
    }

    @Test
    fun aPresetCanBeSavedAlongside() {
        val f = TaskForm.adding(date = TODAY, today = TODAY).copy(name = "Laundry", hasTime = true, time = "08:30", saveAsPreset = true)
        val ids = listOf("t1", "p1").iterator()
        val o = assertIs<TaskForm.Outcome.Task>(f.outcome(TODAY) { ids.next() })
        assertEquals("08:30", o.task.time)
        assertEquals(Preset("p1", "Laundry", "08:30"), o.alsoPreset)
    }

    @Test
    fun aRepeatStartsTodayAndEndsNeverUnlessToldOtherwise() {
        val f = TaskForm.adding(repeats = true, date = TODAY, today = TODAY).copy(name = "Gym", days = listOf(1, 3, 5), startDate = "")
        val o = assertIs<TaskForm.Outcome.Repeating>(f.outcome(TODAY) { "r1" })
        assertEquals(RepeatingTask("r1", "Gym", freq = "weekly", days = listOf(1, 3, 5), monthDays = emptyList(), createdDate = TODAY, endDate = null), o.task)
    }

    @Test
    fun aRepeatThatEndsBeforeItStartsIsRefused() {
        val f = TaskForm.adding(repeats = true, date = TODAY, today = TODAY).copy(name = "x", startDate = "2026-11-20", endDate = "2026-11-19")
        assertNull(f.outcome(TODAY, ::newId))
        assertNotNull(f.copy(endDate = "2026-11-20").outcome(TODAY, ::newId), "ending the day it starts is fine")
    }

    @Test
    fun monthlyStartsOnTheDayBeingViewedAndSortsItsDates() {
        var f = TaskForm.adding(date = "2026-11-15", today = TODAY)
        assertEquals(listOf(15), f.monthDays, "switching to monthly on the 15th already means the 15th")
        f = f.copy(name = "Rent", repeats = true, freq = "monthly", monthDays = listOf(31, 1))
        val r = assertIs<TaskForm.Outcome.Repeating>(f.outcome(TODAY) { "r" }).task
        assertTrue(r.isMonthly && r.monthDays == listOf(1, 31))
        f = f.copy(monthDays = emptyList(), startDate = "2026-12-07")
        val r2 = assertIs<TaskForm.Outcome.Repeating>(f.outcome(TODAY) { "r" }).task
        assertEquals(listOf(7), r2.monthDays, "an empty grid falls back to the start's own day")
    }

    @Test
    fun editingKeepsTheIdAndOpensOnWhatIsStored() {
        val r = RepeatingTask("r9", "Water", "07:00", "g1", "monthly", monthDays = listOf(5), createdDate = "2026-01-01", endDate = "2026-12-31")
        val f = TaskForm.editing(r, TODAY)
        assertTrue(f.mode == TaskForm.Mode.EDIT && f.presetMode && f.repeats && f.hasTime && f.time == "07:00" && f.freq == "monthly" && f.monthDays == listOf(5))
        assertTrue(f.startDate == "2026-01-01" && f.endDate == "2026-12-31")
        val saved = assertIs<TaskForm.Outcome.Repeating>(f.copy(name = "Water plants").outcome(TODAY) { "new" }).task
        assertTrue(saved.id == "r9" && saved.name == "Water plants")

        val p = Preset("p9", "Pack", carryOver = true)
        val pf = TaskForm.editing(p, TODAY)
        assertTrue(pf.carryOver, "editing a preset keeps its keep-until-complete")
        assertEquals(p, assertIs<TaskForm.Outcome.OfPreset>(pf.outcome(TODAY) { "new" }).preset)
    }

    @Test
    fun theChipsKeepAtLeastOne() {
        var f = TaskForm.adding(date = TODAY, today = TODAY).copy(days = listOf(2))
        f = f.togglingWeekday(2)
        assertEquals(listOf(2), f.days)
        f = f.togglingWeekday(4).togglingWeekday(2)
        assertEquals(listOf(4), f.days)
        f = f.copy(monthDays = listOf(3)).togglingMonthDay(3)
        assertEquals(listOf(3), f.monthDays)
    }

    @Test
    fun quickAddFillsFromAPreset() {
        val f = TaskForm.adding(date = TODAY, today = TODAY).using(Preset("p", "Laundry", "18:00", carryOver = true))
        assertTrue(f.name == "Laundry" && f.hasTime && f.time == "18:00" && f.carryOver)
    }
}

class SummaryTests {
    private val t: Translate = { key, vars ->
        when {
            key == "common.listSep" -> ", "
            vars.isEmpty() -> key
            else -> key + "(" + vars.entries.sortedBy { it.key }.joinToString(",") { "${it.key}=${it.value}" } + ")"
        }
    }
    private val abbr = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    @Test
    fun weekly() {
        assertEquals("days.everyDay", Summaries.days(Schedule.allDays, t, abbr))
        assertEquals("days.everyDay", Summaries.days(null, t, abbr))
        assertEquals("days.weekdays", Summaries.days(listOf(1, 2, 3, 4, 5), t, abbr))
        assertEquals("days.weekends", Summaries.days(listOf(6, 0), t, abbr))
        assertEquals("Mon, Wed, Fri", Summaries.days(listOf(5, 1, 3), t, abbr), "Monday-first")
        assertEquals("Mon, Sun", Summaries.days(listOf(0, 1), t, abbr))
    }

    @Test
    fun monthly() {
        val r = RepeatingTask("r", "x", freq = "monthly", monthDays = listOf(31, 1))
        assertEquals("days.monthlyOn(days=days.dayOfMonth(day=1st), days.monthEnd)", Summaries.repeating(r, t, abbr, english = true))
        assertEquals("days.monthlyOn(days=days.dayOfMonth(day=1), days.monthEnd)", Summaries.repeating(r, t, abbr, english = false))
    }

    @Test
    fun ordinals() {
        assertEquals(
            listOf("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st", "22nd", "23rd", "31st", "101st", "111th"),
            listOf(1, 2, 3, 4, 11, 12, 13, 21, 22, 23, 31, 101, 111).map(Summaries::ordinal),
        )
    }
}

class BackupTests {
    @Test
    fun whatIsWrittenIsReadBack() {
        val s = Snapshot(
            goals = listOf(Positioned(Goal("g", "Home"), 0.0)),
            recurring = listOf(Positioned(RepeatingTask("r", "Water", createdDate = "2026-01-01"), 0.0)),
            presets = listOf(Positioned(Preset("p", "Pack"), 0.0)),
            tasks = listOf(StoredTask(OneOffTask("t", "Read"), TODAY, 0.0)),
            ticks = listOf(Tick(TODAY, "t", true, 0.0)),
            skips = emptyList(),
            games = listOf(SavedGame(Game(baseline = 0, spent = 1, eggs = listOf(Entry("e"))), 1.8e9)),
        )
        val back = assertNotNull(Backup.read(Backup.of(s, 1.8e9).text()))
        assertTrue(back.goals == s.goals && back.recurring == s.recurring && back.presets == s.presets)
        assertTrue(back.days == s.days && back.game == s.game)
        assertEquals("2027-01-15T08:00:00Z", Backup.of(s, 1.8e9).exportedAt)
    }

    @Test
    fun aSectionOfTheWrongShapeIsAbsent() {
        val b = assertNotNull(Backup.read("""{"goals":[{"id":"g","name":"A"}],"days":[1,2],"game":[],"presets":"nope"}"""))
        assertEquals(listOf("g"), b.goals?.map { it.id })
        assertTrue(b.days == null && b.game == null && b.presets == null)
    }

    @Test
    fun somethingThatIsNotABackupIsRefused() {
        assertNull(Backup.read("not json"))
        assertNull(Backup.read("{}"))
        assertNull(Backup.read("[1]"))
    }
}
