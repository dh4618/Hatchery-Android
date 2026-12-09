package io.github.dh4618.hatchery

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.dh4618.hatchery.core.Dates
import io.github.dh4618.hatchery.core.TaskForm
import io.github.dh4618.hatchery.model.AppModel
import io.github.dh4618.hatchery.model.LocalStore
import io.github.dh4618.hatchery.model.MissionDraft
import io.github.dh4618.hatchery.model.StreakAlarm
import io.github.dh4618.hatchery.model.World
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Missions in the app: the wiring of the don't-forget extras. The rules are tested in the
 *  core (MissionsTests, MissionExtrasTests). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class MissionAppTests {
    private lateinit var app: Application
    private lateinit var file: File
    private val noon = LocalDate.of(2026, 11, 18).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val today = "2026-11-18"

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        file = File(app.filesDir, "records-missions.json").also { it.delete() }
        app.getSharedPreferences("hatchery", 0).edit().clear().commit()
    }

    private fun model() = AppModel(app, LocalStore(file), accounts = null, clock = { noon })
    private fun world(m: AppModel) = World(m.snapshot, m.today)

    @Test
    fun aMissionsChestWaitsOnceItIsAchievedAndPaysOnce() {
        val m = model()
        assertTrue(m.saveMission(MissionDraft(name = "Move flat")))
        val mission = world(m).missions.single()
        assertTrue(m.save(TaskForm.adding(goalId = mission.id, date = today, today = today).copy(name = "Book van")))
        m.toggle(world(m).log.tasksOn(today).single().id, today)
        assertTrue(world(m).chests.isEmpty(), "not until it is achieved")
        m.achieve(mission.id)
        val chest = world(m).chests.single()
        assertEquals(1, chest.stars)
        val before = world(m).balance
        m.collect(chest, null)
        assertEquals(before + 1, world(m).balance)
        assertTrue(world(m).chests.isEmpty())
        m.reopen(mission.id)
        m.achieve(mission.id)
        assertTrue(world(m).chests.isEmpty(), "collected once, however often it is reopened")
    }

    @Test
    fun planTodayOpensOnceADayWhenSomethingIsDueSoon() {
        val m = model()
        assertFalse(m.showPlanDay)
        val due = Dates.addDays(today, 2)
        assertTrue(m.save(TaskForm.adding(date = today, today = today, noDay = true).copy(name = "Renew passport", deadline = due)))
        assertTrue(m.showPlanDay, "due within four days")
        m.planAll(world(m).planToday.items)
        assertFalse(m.showPlanDay)
        assertEquals(listOf("Renew passport"), world(m).log.tasksOn(today).map { it.name })
        m.refresh()
        assertFalse(m.showPlanDay, "once a day")
    }

    @Test
    fun aDeadlineIsRemindedThatMorningAndTickingItTakesItAway() {
        val m = model()
        assertTrue(m.deadlineReminder, "on to start with")
        val due = Dates.addDays(today, 3)
        assertTrue(m.save(TaskForm.adding(date = today, today = today).copy(name = "Pay deposit", deadline = due)))
        val nine = LocalDate.parse(due).atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val (at, title, body) = assertNotNull(StreakAlarm.waiting(app, StreakAlarm.DEADLINE))
        assertEquals(nine, at)
        assertEquals("Due today", title)
        assertEquals("Pay deposit is due today.", body)
        m.toggle(world(m).log.tasksOn(today).single().id, today)
        assertNull(StreakAlarm.waiting(app, StreakAlarm.DEADLINE))
    }

    @Test
    fun theSundayNudgeIsOffUntilTurnedOn() {
        val m = model()
        assertTrue(m.save(TaskForm.adding(date = today, today = today, noDay = true).copy(name = "Sort photos")))
        assertNull(StreakAlarm.waiting(app, StreakAlarm.SUNDAY))
        m.setSundayNudge(true, permitted = true)
        val sunday = LocalDate.of(2026, 11, 22).atTime(18, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals(sunday, assertNotNull(StreakAlarm.waiting(app, StreakAlarm.SUNDAY)).first)
    }

    @Test
    fun thePetsNoteGoesAwayUntilTomorrow() {
        val m = model()
        assertNull(m.noteLaterDay)
        m.noteLater()
        assertEquals(today, model().noteLaterDay, "remembered")
    }

    @Test
    fun aTaskMovedToAnotherDayStaysAnOrdinaryTask() {
        val m = model()
        assertTrue(m.save(TaskForm.adding(date = today, today = today).copy(name = "Call the bank")))
        val task = world(m).log.tasksOn(today).single()
        val friday = Dates.addDays(today, 2)
        m.plan(io.github.dh4618.hatchery.core.Waiting(task.id, task.name, storedOn = today), friday)
        assertTrue(world(m).log.tasksOn(today).isEmpty())
        val moved = world(m).log.tasksOn(friday).single()
        assertEquals("Call the bank", moved.name)
        assertNull(moved.addedOn, "not a list task: missing it later doesn't send it to Someday")
    }

    @Test
    fun theFirstDeadlineAsksForNotificationsOnce() {
        val m = model()
        m.askForDeadlineReminders(permitted = false)
        assertTrue(m.askingNotifications)
        m.answeredNotifications(false)
        assertFalse(m.askingNotifications)
        m.askForDeadlineReminders(permitted = false)
        assertFalse(m.askingNotifications, "asked once")
        val again = model()
        again.askForDeadlineReminders(permitted = false)
        assertFalse(again.askingNotifications, "remembered")
    }

    @Test
    fun noAskWhenTheAppMayAlreadyNotifyOrRemindersAreOff() {
        val m = model()
        m.askForDeadlineReminders(permitted = true)
        assertFalse(m.askingNotifications)
        m.setDeadlineReminder(false, permitted = false)
        m.askForDeadlineReminders(permitted = false)
        assertFalse(m.askingNotifications)
    }
}
