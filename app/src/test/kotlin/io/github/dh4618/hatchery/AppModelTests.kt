package io.github.dh4618.hatchery

import io.github.dh4618.hatchery.core.Quest
import io.github.dh4618.hatchery.core.BonusState
import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ApplicationProvider
import io.github.dh4618.hatchery.core.Backup
import io.github.dh4618.hatchery.core.Dates
import io.github.dh4618.hatchery.core.Game
import io.github.dh4618.hatchery.core.Goal
import io.github.dh4618.hatchery.core.Ledger
import io.github.dh4618.hatchery.core.OneOffTask
import io.github.dh4618.hatchery.core.TaskForm
import io.github.dh4618.hatchery.model.AppModel
import io.github.dh4618.hatchery.model.LocalStore
import io.github.dh4618.hatchery.model.World
import io.github.dh4618.hatchery.ui.ThemeId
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
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/** The app model and the phone's store, on Android: what each action saves, and that what
 *  is saved is still there when the app comes back. The rules themselves are tested in the
 *  core; these test the wiring. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class AppModelTests {
    private lateinit var app: Application
    private lateinit var file: File
    private val noon = LocalDate.of(2026, 11, 18).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val today = "2026-11-18"

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        file = File(app.filesDir, "records-test.json").also { it.delete() }
        app.getSharedPreferences("hatchery", 0).edit().clear().commit()
    }

    private fun model(store: LocalStore = LocalStore(file)) = AppModel(app, store, accounts = null, clock = { noon })
    private fun world(m: AppModel) = World(m.snapshot, m.today)

    @Test
    fun aTaskSavedIsThereWhenTheAppComesBack() {
        val m = model()
        val form = TaskForm.adding(date = today, today = today).copy(name = "Buy milk")
        assertTrue(m.save(form))
        m.toggle(world(m).log.tasksOn(today).single().id, today)
        val again = model()
        assertEquals(listOf("Buy milk"), world(again).log.tasksOn(today).map { it.name })
        assertTrue(world(again).log.isDone(today, world(again).log.tasksOn(today).single().id), "the tick was kept too")
    }

    @Test
    fun aFormThatIsNotFitToSaveStaysOpenAndSavesNothing() {
        val m = model()
        assertFalse(m.save(TaskForm.adding(date = today, today = today)))
        assertTrue(m.snapshot.days.isEmpty())
    }

    @Test
    fun collectingTheFirstQuestStarAndBuyingSpendsIt() {
        val m = model()
        m.local.apply { Ledger.saveTask(it, OneOffTask("t", "Read"), today) }
        m.settle()
        m.local.apply { Ledger.saveGame(it, Game(baseline = 0, questFrom = today), m.deviceId, noon / 1000.0) }
        m.toggle("t", today)
        assertEquals(0, world(m).balance, "not until it is collected")
        m.collect(world(m).pending.single(), null)
        assertEquals(1, world(m).balance)
        m.buyEgg()
        assertEquals(0, world(m).balance)
        assertEquals(1, world(m).game.eggs.size)
        m.buyEgg()
        assertEquals(1, world(m).game.eggs.size, "no stars, no egg")
    }

    @Test
    fun anUntickWithNoCounterInViewStillCountsButFliesNothing() {
        val m = model()
        m.local.apply { Ledger.saveTask(it, OneOffTask("t", "Read"), today) }
        m.toggle("t", today, from = Offset(10f, 10f))
        assertTrue(m.flights.isEmpty(), "no counter on screen yet: no star to fly")
        assertTrue(world(m).log.isDone(today, "t"))
    }

    @Test
    fun untickingAStepOfAnAchievedGoalAsksFirst() {
        val m = model()
        m.local.apply { Ledger.saveGoal(it, Goal("g", "Move", kind = "project", achievedDate = today)) }
        m.local.apply { Ledger.saveTask(it, OneOffTask("t", "Book van", goalId = "g"), today) }
        m.local.apply { Ledger.setDone(it, true, "t", today, 1.0) }
        m.toggle("t", today)
        val ask = assertNotNull(m.confirm)
        assertTrue(world(m).log.isDone(today, "t"), "nothing changes until it is answered")
        ask.action()
        assertFalse(world(m).log.isDone(today, "t"))
        assertNull(world(m).goal("g")?.achievedDate)
    }

    @Test
    fun deletingAGoalClearsAFilterOnIt() {
        val m = model()
        m.local.apply { Ledger.saveGoal(it, Goal("g", "Home")) }
        m.goalFilter = io.github.dh4618.hatchery.core.GoalFilter.OfGoal("g")
        m.deleteGoal("g")
        m.confirm!!.action()
        assertNull(m.goalFilter)
        assertTrue(m.snapshot.goals.isEmpty())
    }

    @Test
    fun aBackupRoundTripsThroughTheApp() {
        val m = model()
        m.local.apply { Ledger.saveGoal(it, Goal("g", "Home")) }
        m.local.apply { Ledger.saveTask(it, OneOffTask("t", "Read", goalId = "g"), today) }
        val text = assertNotNull(m.backupText())
        val other = model(LocalStore(null))
        assertTrue(other.restore(Backup.read(text)!!))
        assertEquals(listOf("Home"), other.snapshot.goals.map { it.name })
        assertEquals(listOf("Read"), other.snapshot.days[today]?.oneOff?.map { it.name })
    }

    @Test
    fun aDamagedFileIsSetAsideNotSavedOver() {
        file.writeText("{\"goals\": ")
        val store = LocalStore(file)
        assertNotNull(store.unreadable)
        assertTrue(store.records.isEmpty)
        val aside = File(file.parentFile, store.unreadable!!)
        assertEquals("{\"goals\": ", aside.readText())
        assertNotNull(model(store).saveError, "and the app says so")
    }

    @Test
    fun theThemeAndLanguageAreRemembered() {
        val m = model()
        m.theme = ThemeId.DRACULA
        m.language = io.github.dh4618.hatchery.ui.Language.ZH_CN
        val again = model()
        assertEquals(ThemeId.DRACULA, again.theme)
        assertEquals(io.github.dh4618.hatchery.ui.Language.ZH_CN, again.language)
        assertEquals(m.deviceId, again.deviceId)
    }

    @Test
    fun midnightMovesTodayAndTheDayYouWereOn() {
        var now = noon
        val m = AppModel(app, LocalStore(null), accounts = null, clock = { now })
        now += 24 * 3600 * 1000L
        m.refreshToday()
        assertEquals(Dates.addDays(today, 1), m.today)
        assertEquals(m.today, m.selectedDate)
    }

    // The daily quest through the model: ticks remember today and reach milestones, which pay
    // only when collected and stay when tasks are unticked; finishing every task opens the chest.
    @Test
    fun theQuestPaysWhenCollectedAndTheChestWhenEveryTaskIsDone() {
        val store = LocalStore(file)
        val m = model(store)
        repeat(7) { i -> assertTrue(m.save(TaskForm.adding(date = today, today = today).copy(name = "Task $i"))) }
        val ids = world(m).log.tasksOn(today).map { it.id }
        assertEquals(today, world(m).game.questFrom, "a new account starts the quest today")
        for (id in ids.take(3)) m.toggle(id, today)
        assertEquals(today, world(m).snapshot.days.getValue(today).tickedOn[ids[0]], "a tick remembers the day it was made")
        assertEquals(0, world(m).balance, "a tick pays nothing of its own")
        assertEquals(listOf(1, 3), world(m).pending.map { it.at })
        for (reward in world(m).pending) m.collect(reward, null)
        assertEquals(3, world(m).balance)
        assertTrue(world(m).pending.isEmpty())

        m.toggle(ids[0], today)
        assertEquals(3, world(m).balance, "unticking keeps what was collected")
        m.toggle(ids[0], today)
        assertTrue(world(m).pending.isEmpty(), "and ticking again pays nothing twice")

        for (id in ids.drop(3)) m.toggle(id, today)
        assertEquals(BonusState.READY, world(m).bonus, "every task done: the chest is ready")
        for (reward in world(m).pending) m.collect(reward, null)
        m.collectBonus(null)
        assertEquals(Quest.MAX + Quest.BONUS_STARS, world(m).balance)
        assertEquals(BonusState.CLAIMED, world(m).bonus)

        // And it is all still there when the app comes back.
        assertEquals(Quest.MAX + Quest.BONUS_STARS, world(model()).balance)
    }

}
