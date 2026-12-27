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
    fun aDeletedTaskComesBackTickedWithUndo() {
        val m = model()
        m.local.apply { Ledger.saveTask(it, OneOffTask("t", "Call the plumber"), today) }
        m.settle()
        m.toggle("t", today)
        m.deleteTask("t")
        assertTrue(world(m).log.tasksOn(today).isEmpty())
        assertEquals("Deleted “Call the plumber”", m.undo?.message)
        m.takeBack()
        assertNull(m.undo, "offered once")
        assertEquals(listOf("Call the plumber"), world(m).log.tasksOn(today).map { it.name })
        assertTrue(world(m).log.isDone(today, "t"), "ticked, as it was")
        assertEquals(listOf("Call the plumber"), world(model()).log.tasksOn(today).map { it.name }, "and saved")
    }

    @Test
    fun aDeletedQuickAddAndSomedayTaskComeBackWithUndo() {
        val m = model()
        m.local.apply { Ledger.savePreset(it, io.github.dh4618.hatchery.core.Preset("p", "Laundry")) }
        m.local.apply { Ledger.saveUndated(it, io.github.dh4618.hatchery.core.UndatedTask("u", "Sort old photos", addedOn = today)) }
        m.settle()
        m.deletePreset("p")
        m.takeBack()
        assertEquals(listOf("Laundry"), world(m).presets.map { it.name })
        m.deleteUndated("u")
        m.takeBack()
        assertEquals(listOf("Sort old photos"), world(m).undated.map { it.name })
    }

    @Test
    fun buyingARoomOrDecorationMarksItJustBought() {
        val m = model()
        // Three stars: enough for the Garden, and then none.
        m.local.apply { Ledger.saveGame(it, Game(baseline = -3), m.deviceId, noon / 1000.0) }
        m.buyScene("garden")
        assertEquals("garden", m.bought?.id)
        assertEquals(noon, m.bought?.at)
        m.buyItem("planter-tulips")
        assertEquals("garden", m.bought?.id, "no stars left: nothing bought, nothing to celebrate")
    }

    @Test
    fun petsARoomCantFitMoveToOneWithSpace() {
        val m = model()
        val five = listOf("cloudlet", "pebble", "ember", "sprig", "puddi").map { io.github.dh4618.hatchery.core.Entry("c-$it", it, 99) }
        m.local.apply { Ledger.saveGame(it, Game(baseline = 0, creatures = five, activeId = "c-cloudlet"), m.deviceId, noon / 1000.0) }
        m.settleRooms()
        assertNull(m.moved, "no other room yet")
        m.local.apply { Ledger.saveGame(it, world(m).game.copy(owned = listOf("garden")), m.deviceId, noon / 1000.0) }
        m.settleRooms()
        assertEquals(listOf(Game.Move("c-puddi", "garden")), m.moved)
        assertEquals("garden", world(model()).game.homeOf("c-puddi"), "and saved")
    }

    @Test
    fun aStoppedOrDeletedRepeatComesBackWithUndo() {
        val m = model()
        val walk = io.github.dh4618.hatchery.core.RepeatingTask("r", "Walk the dog", freq = "daily", createdDate = "2026-11-01")
        m.local.apply { Ledger.saveRepeat(it, walk) }
        m.settle()
        assertTrue(world(m).log.tasksOn(today).any { it.name == "Walk the dog" })

        m.stopRepeating("r", today)
        assertTrue(world(m).log.tasksOn(today).none { it.name == "Walk the dog" }, "gone from today on")
        assertEquals("Stopped repeating “Walk the dog”", m.undo?.message)
        m.takeBack()
        assertEquals(walk, world(m).recurring.single(), "as it was")

        m.deleteRepeat("r")
        assertNull(m.confirm, "no question first")
        assertTrue(world(m).recurring.isEmpty())
        assertEquals("Deleted “Walk the dog”", m.undo?.message)
        m.takeBack()
        assertEquals(walk, world(model()).recurring.single(), "back, and saved")
    }

    @Test
    fun goingToAnotherRoomPutsAPetFromThereOnShow() {
        val m = model()
        val pets = listOf("cloudlet", "pebble", "ember").map { io.github.dh4618.hatchery.core.Entry("c-$it", it, 99) }
        val game = Game(baseline = 0, creatures = pets, activeId = "c-cloudlet", owned = listOf("garden"), homes = mapOf("c-ember" to "garden"))
        m.local.apply { Ledger.saveGame(it, game, m.deviceId, noon / 1000.0) }
        m.select("c-pebble")
        m.showRoom("garden")
        assertEquals("garden", m.viewingScene)
        assertEquals("c-ember", world(m).game.activeId, "the only one there")
        m.showRoom(io.github.dh4618.hatchery.core.Scenes.LIVING_ROOM)
        assertEquals("c-pebble", world(m).game.activeId, "the one last on show there")
        m.showRoom("garden")
        m.moveTo(io.github.dh4618.hatchery.core.Scenes.LIVING_ROOM)
        m.showRoom("garden")
        assertEquals("c-ember", world(m).game.activeId, "nobody in the garden now: the pet on show stays")
    }

    @Test
    fun somethingBoughtIsShownOnThePetTabOnce() {
        val m = model()
        m.local.apply { Ledger.saveGame(it, Game(baseline = -10, owned = listOf("garden")), m.deviceId, noon / 1000.0) }
        assertFalse(m.showUnseen(), "nothing new yet")
        m.buyItem("planter-tulips")
        assertEquals(AppModel.Unseen("planter-tulips", "garden", isRoom = false), m.unseen, "the Pet tab has a dot")
        assertTrue(m.showUnseen())
        assertEquals("garden", m.viewingScene, "opened on its room")
        assertEquals("planter-tulips", m.arrived?.id, "shown as new")
        assertNull(m.unseen, "the dot goes")
        assertFalse(m.showUnseen(), "once")
        m.buyScene("attic")
        assertEquals(AppModel.Unseen("attic", "attic", isRoom = true), m.unseen)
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
    fun aTaskMovesIntoAMissionAndOutAgainKeepingItsDayAndCategory() {
        val m = model()
        m.local.apply { Ledger.saveGoal(it, Goal("home", "Home")) }
        m.local.apply { Ledger.saveGoal(it, Goal("hall", "Repaint the hall", kind = "project", parentId = "home")) }
        m.local.apply { Ledger.saveTask(it, OneOffTask("t", "Buy paint"), today) }
        m.local.apply { Ledger.saveUndated(it, io.github.dh4618.hatchery.core.UndatedTask("u", "Sand the walls", goalId = "home")) }

        m.setMission("t", "hall")
        m.setMission("u", "hall")
        assertEquals("hall", world(m).log.day(today).oneOff.single().goalId, "on its day, now in the mission")
        assertEquals("hall", world(m).undated.single().goalId, "still waiting, now in the mission")

        m.setMission("t", null)
        m.setMission("u", null)
        assertEquals("home", world(m).log.day(today).oneOff.single().goalId, "out of the mission, in its category")
        assertEquals("home", world(m).undated.single().goalId)
    }

    @Test
    fun openingABlindBoxPutsItsEggOnShowInTheNest() {
        val m = model()
        val game = io.github.dh4618.hatchery.core.Game(
            baseline = -100, owned = listOf("garden"),
            creatures = listOf(io.github.dh4618.hatchery.core.Entry("c", "blip", 99)), homes = mapOf("c" to "garden"),
            eggs = listOf(io.github.dh4618.hatchery.core.Entry("box")), activeId = "c",
        )
        m.local.apply { Ledger.saveGame(it, game, m.deviceId, noon / 1000.0) }
        m.viewingScene = "garden"
        m.open("box")
        val egg = world(m).game.eggs.single()
        assertEquals("box", world(m).game.activeId)
        assertEquals(io.github.dh4618.hatchery.core.Scenes.LIVING_ROOM, m.viewingScene, "where the nest is")
        assertEquals(egg.species, m.unboxed?.species)
        assertEquals(1, m.roomCalls)
        // Opened once only: what is inside doesn't change.
        m.unboxed = null
        m.open("box", pick = 1)
        assertEquals(egg.species, world(m).game.eggs.single().species)
    }

    @Test
    fun anEggHatchesIntoAnyRoomWithSpaceAndIsShownThere() {
        val m = model()
        val hatchAt = io.github.dh4618.hatchery.core.Game.stageAt(io.github.dh4618.hatchery.core.Tier.COMMON, "puddi")[1]
        val game = io.github.dh4618.hatchery.core.Game(
            baseline = -100,
            eggs = listOf(io.github.dh4618.hatchery.core.Entry("e", "puddi", hatchAt - 1)),
            activeId = "e",
        )
        // The only room with space: it hatches there, however scattered the choice.
        val full = (1..io.github.dh4618.hatchery.core.Scenes.CAPACITY).map { io.github.dh4618.hatchery.core.Entry("c$it", "blip", 99) }
        m.local.apply { Ledger.saveGame(it, game.copy(creatures = full, owned = listOf("garden")), m.deviceId, noon / 1000.0) }
        val calls = m.roomCalls
        m.feed()
        assertEquals("garden", world(m).game.homeOf("e"))
        assertEquals("garden", m.viewingScene, "the room it went to is shown")
        assertEquals("e", world(m).game.activeId, "and the new pet is the one on show")
        assertEquals(calls + 1, m.roomCalls, "with the page brought up to it")

        // Every room with space gets its turn.
        val rooms = (1..60).map {
            m.local.apply { r -> Ledger.saveGame(r, game.copy(owned = listOf("garden", "attic")), m.deviceId, noon / 1000.0 + it) }
            m.feed()
            world(m).game.homeOf("e")
        }
        assertEquals(setOf("room", "garden", "attic"), rooms.toSet())

        // Nowhere to live: it stays an egg, nothing is spent, and it says so.
        m.local.apply { Ledger.saveGame(it, game.copy(creatures = full), m.deviceId, noon / 1000.0 + 100) }
        m.feed()
        assertTrue(m.noRoomToHatch)
        assertTrue(world(m).game.eggs.any { it.id == "e" })
        assertEquals(0, world(m).game.spent)
        m.noRoomToHatch = false
        m.local.apply { Ledger.saveGame(it, game.copy(owned = listOf("garden"), eggs = emptyList(), creatures = listOf(io.github.dh4618.hatchery.core.Entry("e", "puddi", 9)), homes = mapOf("e" to "garden")), m.deviceId, noon / 1000.0 + 101) }

        // Putting a pet on show takes the room to where it lives; moving it goes with it.
        m.viewingScene = "room"
        m.select("e")
        assertEquals("garden", m.viewingScene)
        m.moveTo("room")
        assertEquals("room", world(m).game.homeOf("e"))
        assertEquals("room", m.viewingScene)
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
    fun aCategoryIsMadeFromItsFormOrByNameAndIsNeverAMission() {
        val m = model()
        val id = assertNotNull(m.saveCategory(m.newCategory("Garden").copy(icon = "leaf")))
        val made = assertNotNull(m.snapshot.goals.firstOrNull { it.id == id })
        assertEquals("ongoing", made.kind)
        assertEquals(0, made.color, "the first colour, none being used")
        assertEquals("leaf", made.icon)
        assertNull(made.parentId, "a category sits under nothing")
        // Changed from its page: the same category, renamed; its colour stays.
        assertEquals(id, m.saveCategory(io.github.dh4618.hatchery.model.CategoryDraft.of(made).copy(name = "Yard")))
        assertEquals("Yard", m.snapshot.goals.single { it.id == id }.name)
        assertEquals(0, m.snapshot.goals.single { it.id == id }.color)
        // From inside a form, by its name alone, in the next free colour; a blank name makes nothing.
        val music = assertNotNull(m.addCategory("Music"))
        assertEquals(1, m.snapshot.goals.single { it.id == music }.color)
        assertNull(m.addCategory("  "))
        assertEquals(listOf("Yard", "Music"), m.snapshot.goals.map { it.name })
    }

    @Test
    fun oldCategoriesHaveTheirColoursWrittenDownOnce() {
        val m = model()
        m.local.apply { Ledger.saveGoal(it, Goal("a", "Home")) }
        m.local.apply { Ledger.saveGoal(it, Goal("b", "Work", colorSlot = 6)) }
        m.refresh()
        val goals = model().snapshot.goals
        assertEquals(listOf(0, 1), goals.map { it.color }, "each the colour it wore: its place, and its old slot in fives")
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
        m.theme = ThemeId.DARK
        m.language = io.github.dh4618.hatchery.ui.Language.ZH_CN
        val again = model()
        assertEquals(ThemeId.DARK, again.theme)
        assertEquals(io.github.dh4618.hatchery.ui.Language.ZH_CN, again.language)
        assertEquals(m.deviceId, again.deviceId)
    }

    // Four themes became two: what was saved before carries over, Dracula as Dark, the rest as Light.
    @Test
    fun anOldThemeCarriesOver() {
        val prefs = app.getSharedPreferences("hatchery", 0)
        for ((old, now) in listOf("dracula" to ThemeId.DARK, "swiss" to ThemeId.LIGHT, "wa-iro" to ThemeId.LIGHT, "rose-pine-dawn" to ThemeId.LIGHT)) {
            prefs.edit().putString(AppModel.THEME_KEY, old).commit()
            assertEquals(now, model().theme, old)
        }
    }

    // With the time of day: light from 7 until 19, dark otherwise, the hand-picked one kept aside.
    @Test
    fun theTimeOfDayChoosesTheThemeWhenAsked() {
        var now = noon
        val m = AppModel(app, LocalStore(null), accounts = null, clock = { now })
        m.theme = ThemeId.DARK
        m.themeByTime = true
        assertEquals(ThemeId.LIGHT, m.theme, "at noon")
        now = LocalDate.of(2026, 11, 18).atTime(19, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        m.refreshToday()
        assertEquals(ThemeId.DARK, m.theme, "at seven in the evening")
        now = LocalDate.of(2026, 11, 19).atTime(6, 59).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        m.refreshToday()
        assertEquals(ThemeId.DARK, m.theme, "until seven in the morning")
        now = LocalDate.of(2026, 11, 19).atTime(7, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        m.refreshToday()
        assertEquals(ThemeId.LIGHT, m.theme)
        assertTrue(AppModel(app, LocalStore(null), accounts = null, clock = { now }).themeByTime, "it is remembered")
        m.themeByTime = false
        assertEquals(ThemeId.DARK, m.theme, "off again, the one picked by hand")
    }

    // The streak reminder: one alarm, for today at 3pm while a streak is at stake, moved to
    // tomorrow by a tick, and none without the phone's leave.
    @Test
    fun theStreakReminderWaitsForThreeOClock() {
        val store = LocalStore(file)
        val m = AppModel(app, store, accounts = null, clock = { noon })
        val yesterday = Dates.addDays(today, -1)
        assertTrue(m.save(TaskForm.adding(date = yesterday, today = today).copy(name = "Walk")))
        m.toggle(world(m).log.tasksOn(yesterday).single().id, yesterday)
        assertNull(io.github.dh4618.hatchery.model.StreakAlarm.waiting(app), "off until turned on")

        m.setStreakReminder(true, permitted = false)
        assertFalse(m.streakReminder)
        assertTrue(m.notificationsDenied, "refused: off, and the page says so")
        assertNull(io.github.dh4618.hatchery.model.StreakAlarm.waiting(app))

        m.setStreakReminder(true, permitted = true)
        assertTrue(m.streakReminder)
        val three = LocalDate.of(2026, 11, 18).atTime(15, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val (at, _, body) = assertNotNull(io.github.dh4618.hatchery.model.StreakAlarm.waiting(app))
        assertEquals(three, at, "today at three")
        assertTrue("streak ends tonight" in body, body)

        assertTrue(m.save(TaskForm.adding(date = today, today = today).copy(name = "Read")))
        m.toggle(world(m).log.tasksOn(today).single { it.name == "Read" }.id, today)
        val (tomorrow, _, kept) = assertNotNull(io.github.dh4618.hatchery.model.StreakAlarm.waiting(app))
        assertEquals(three + 24 * 3600 * 1000L, tomorrow, "ticked today: tomorrow at three")
        assertTrue("2-day streak" in kept, kept)

        m.setStreakReminder(false)
        assertNull(io.github.dh4618.hatchery.model.StreakAlarm.waiting(app), "off: nothing waiting")
    }

    @Test
    fun petsCanSleepIsOffUntilTurnedOnAndRemembered() {
        val m = model()
        assertFalse(m.petsSleep)
        m.petsSleep = true
        assertTrue(model().petsSleep)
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


    @Test
    fun eachVisitToThePetTabFindsThePetsSomewhereNew() {
        val m = model()
        assertEquals(0u, m.roomVisit, "even layout until the room is looked into")
        m.tab = io.github.dh4618.hatchery.model.AppTab.PET
        val first = m.roomVisit
        assertTrue(first != 0u)
        m.tab = io.github.dh4618.hatchery.model.AppTab.PET
        assertEquals(first, m.roomVisit, "staying on the tab moves nobody")
        val seen = HashSet<UInt>()
        repeat(5) {
            m.tab = io.github.dh4618.hatchery.model.AppTab.DAY
            m.tab = io.github.dh4618.hatchery.model.AppTab.PET
            seen += m.roomVisit
        }
        assertTrue(seen.size > 1, "coming back moves them")
    }

    @Test
    fun theDateFormatIsChosenOnceAndUsedEverywhere() {
        val m = model()
        assertEquals(io.github.dh4618.hatchery.ui.DateStyle.NAMED, m.dateStyle, "31 Jan 2027 to start with")
        assertEquals("31 Jan 2027", m.lang.fullDate("2027-01-31"))
        assertEquals("31 Jan", m.lang.shortDate("2027-01-31"))
        m.dateStyle = io.github.dh4618.hatchery.ui.DateStyle.DAY_FIRST
        assertEquals("31/01/2027", m.lang.fullDate("2027-01-31"))
        assertEquals("31/01", m.lang.shortDate("2027-01-31"))
        assertEquals(io.github.dh4618.hatchery.ui.DateStyle.DAY_FIRST, model().dateStyle, "remembered")
        m.dateStyle = io.github.dh4618.hatchery.ui.DateStyle.MONTH_FIRST
        assertEquals("01/31/2027", m.lang.fullDate("2027-01-31"))
        m.dateStyle = io.github.dh4618.hatchery.ui.DateStyle.YEAR_FIRST
        assertEquals("2027-01-31", m.lang.fullDate("2027-01-31"))
        val zh = io.github.dh4618.hatchery.ui.Lang(io.github.dh4618.hatchery.ui.Language.ZH_CN)
        assertEquals("2027年1月31日", zh.fullDate("2027-01-31"))
        assertEquals("1月31日", zh.shortDate("2027-01-31"))
    }

    @Test
    fun aSleepingPetStaysPutWhenTheRoomIsVisitedAgain() {
        val store = LocalStore(file)
        val m = AppModel(app, store, accounts = null, clock = { noon })
        val game = Game(
            baseline = 0,
            creatures = listOf(io.github.dh4618.hatchery.core.Entry("c-moth", "moonmoth", 9), io.github.dh4618.hatchery.core.Entry("c-dump", "dumpling", 9)),
        )
        store.apply { Ledger.saveGame(it, game, m.deviceId, noon / 1000.0) }
        m.refresh()
        m.petsSleep = true
        m.roomSpots = mapOf("c-moth" to 0.4, "c-dump" to 0.8)
        m.tab = io.github.dh4618.hatchery.model.AppTab.PET
        assertEquals(mapOf("c-moth" to 0.4), m.roomKeep, "the moonmoth sleeps by day and stays; the dumpling is awake and moves")
        m.tab = io.github.dh4618.hatchery.model.AppTab.DAY
        assertEquals(mapOf("c-moth" to 0.4, "c-dump" to 0.8), AppModel(app, LocalStore(file), accounts = null, clock = { noon }).roomSpots, "kept between launches")
        m.petsSleep = false
        m.tab = io.github.dh4618.hatchery.model.AppTab.PET
        assertTrue(m.roomKeep.isEmpty(), "with Pets can sleep off, everyone moves")
    }
}
