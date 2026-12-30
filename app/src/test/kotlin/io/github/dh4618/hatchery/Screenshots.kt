package io.github.dh4618.hatchery

import android.app.Application
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.dh4618.hatchery.core.Dates
import io.github.dh4618.hatchery.core.Ledger
import io.github.dh4618.hatchery.model.AppModel
import io.github.dh4618.hatchery.model.Demo
import io.github.dh4618.hatchery.model.LocalStore
import io.github.dh4618.hatchery.ui.HatcheryRoot
import org.junit.Rule
import org.junit.Test
import androidx.compose.ui.test.performClick
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId

/** The demo week, screen by screen, drawn on the computer rather than a phone: Robolectric
 *  runs the app, Roborazzi takes the picture. `./gradlew :app:recordRoborazziDebug` writes
 *  them to docs/screenshots; the same names as the iOS app's screenshots.
 *
 *  Always the same Wednesday, so the pictures only change when the app does. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class Screenshots {
    @get:Rule
    val compose = createComposeRule()

    private val wednesday = LocalDate.of(2026, 11, 18).atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @OptIn(ExperimentalRoborazziApi::class)
    private fun shoot(name: String, options: Demo.Options, at: Long = wednesday, setup: (AppModel) -> Unit = {}, before: () -> Unit = {}) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val model = AppModel(app, LocalStore(null), accounts = null, clock = { at })
        Demo.prepare(model, options)
        setup(model)
        compose.setContent { HatcheryRoot(model) }
        compose.waitForIdle()
        before()
        compose.waitForIdle()
        captureScreenRoboImage("../docs/screenshots/$name.png")
    }

    @Test fun day() = shoot("day", Demo.Options())
    @Test fun dayDark() = shoot("day-dark", Demo.Options(theme = "dark"))
    @Test fun upNext() = shoot("up-next", Demo.Options()) {
        // Further down today: Up next, its due and missed days as labels.
        compose.onNodeWithText("All plans ›").performScrollTo()
        compose.onRoot().performTouchInput { swipeUp(startY = bottom * 0.8f, endY = bottom * 0.2f) }
    }
    @Test fun dayChinese() = shoot("day-zh", Demo.Options(language = "zh-CN"))
    @Test fun form() = shoot("form", Demo.Options(form = "add"))
    @Test fun formDeadline() = shoot("form-deadline", Demo.Options(form = "add")) {
        // Advanced settings opened, and the deadline's date segment chosen: the calendar opens
        // right under it.
        compose.onNodeWithText("Advanced settings").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Pick a date").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Deadline".uppercase()).performScrollTo()
    }
    @Test fun missions() = shoot("missions", Demo.Options(tab = "missions"))
    @Test fun missionsChinese() = shoot("missions-zh", Demo.Options(tab = "missions", language = "zh-CN"))
    @Test fun mission() = shoot("mission", Demo.Options(mission = "m-hall"))
    @Test fun someday() = shoot("someday", Demo.Options(mission = "someday"))
    @Test fun plan() = shoot("plan", Demo.Options(plan = "u-paint"))
    @Test fun planDay() = shoot("plan-day", Demo.Options(planDay = true))
    @Test fun missionChest() = shoot("mission-chest", Demo.Options(chest = true))
    @Test fun pet() = shoot("pet", Demo.Options(tab = "pet"))
    @Test fun petDark() = shoot("pet-dark", Demo.Options(tab = "pet", theme = "dark"))
    @Test fun petAsleep() = shoot(
        "pet-asleep", Demo.Options(tab = "pet", theme = "dark", petsSleep = true),
        at = LocalDate.of(2026, 11, 18).atTime(23, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
    )
    @Test fun store() = shoot("store", Demo.Options(tab = "store"))
    @Test fun progress() = shoot("progress", Demo.Options(tab = "progress", chestOpened = true))
    @Test fun progressRecord() = shoot("progress-record", Demo.Options(tab = "progress"), setup = { m ->
        // Eight days running earlier on, which the week's ten have just passed.
        for (n in -20..-13) Dates.addDays(m.today, n).let { date -> m.local.apply { Ledger.setDone(it, true, "r-water", date, 0.0, date) } }
        m.refresh()
    })
    @Test fun progressDark() = shoot("progress-dark", Demo.Options(tab = "progress", chestOpened = true, theme = "dark"))
    @Test fun progressMonth() = shoot("progress-month", Demo.Options(tab = "progress", chestOpened = true)) { month("Month") }
    @Test fun progressMonthDark() = shoot("progress-month-dark", Demo.Options(tab = "progress", chestOpened = true, theme = "dark")) {
        month("Month")
        // Its foot: the missions, each as far as it got.
        compose.onNodeWithText("Plant the bulbs").performScrollTo()
    }
    @Test fun progressMonthChinese() = shoot("progress-month-zh", Demo.Options(tab = "progress", chestOpened = true, language = "zh-CN")) { month("本月") }
    private fun month(label: String) = compose.onNodeWithText(label).performClick()
    @Test fun settings() = shoot("settings", Demo.Options(settings = true))
    @Test fun category() = shoot("category", Demo.Options(goal = "g-home"))
    @Test fun categoryForm() = shoot("category-form", Demo.Options(tab = "missions")) {
        compose.onNodeWithText("New category").performScrollTo().performClick()
    }
    @Test fun formCategory() = shoot("form-category", Demo.Options(form = "add")) {
        // The Category field opened: no category, the categories, and New category.
        compose.onNodeWithTag("category-field").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Category".uppercase()).performScrollTo()
    }
    @Test fun formMission() = shoot("form-mission", Demo.Options(), setup = { m ->
        // Added from a mission's page: its mission's category, fixed, and no Repeat.
        m.openAddTask(goalId = m.world().missions.first { it.name == "Repaint the hall" }.id, noDay = true)
    })
    @Test fun changeMission() = shoot("change-mission", Demo.Options(tab = "missions"), setup = { m ->
        // A waiting task's menu, then Change mission: none, or any open mission.
        m.missionRoute = m.world().missions.first { it.name == "Repaint the hall" }.id
    }) {
        compose.onAllNodesWithContentDescription("More")[0].performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Change mission").performClick()
    }
    @Test fun formMissionNote() = shoot("form-mission-note", Demo.Options(), setup = { m ->
        // Its fixed category tapped: it says why it can't change.
        m.openAddTask(goalId = m.world().missions.first { it.name == "Repaint the hall" }.id, noDay = true)
    }) {
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("category-field").performClick()
        compose.mainClock.advanceTimeBy(1000)
    }
    @Test fun undo() = shoot("undo", Demo.Options(), setup = { m ->
        // Just deleted: "Deleted “Call the plumber” · Undo" above the tabs. The clock is held so
        // it stays.
        compose.mainClock.autoAdvance = false
        m.deleteTask(m.world().log.tasksOn(m.today).first { it.name == "Call the plumber" }.id)
    }) {
        compose.mainClock.advanceTimeBy(500)
    }
    @Test fun storeRoomBought() = shoot("store-room-bought", Demo.Options(tab = "store"), setup = { m ->
        // The Garden just bought: the card lit and mid-pulse, sparkles out from "Owned", the
        // stars counting down. The clock is held part of the way through.
        compose.mainClock.autoAdvance = false
        m.buyScene("garden")
    }) {
        compose.mainClock.advanceTimeBy(240)
    }
    @Test fun questBanner() = shoot("quest-banner", Demo.Options(), setup = { m ->
        // The third tick of the day: a banner under the header says the quest is complete and
        // will collect itself. The clock is held before it does.
        compose.mainClock.autoAdvance = false
        m.toggle(m.world().log.tasksOn(m.today).first { it.name == "Morning run" }.id, m.today)
    }) {
        compose.mainClock.advanceTimeBy(500)
    }
    @Test fun storeEggBought() = shoot("store-egg-bought", Demo.Options(tab = "store"), setup = { m ->
        // Just bought: the card says where the egg went. The clock is held so the note stays.
        compose.mainClock.autoAdvance = false
        m.buyEgg()
    }) {
        compose.mainClock.advanceTimeBy(1000)
    }
    // A mission with nothing in it yet: "No tasks yet" in place of 0/0 and an empty bar.
    private fun emptyMission(m: AppModel) {
        val home = m.world().categories.first { it.name == "Home" }.id
        m.saveMission(io.github.dh4618.hatchery.model.MissionDraft(name = "Sort the loft", parentId = home, deadline = io.github.dh4618.hatchery.core.Dates.addDays(m.today, 30)))
    }
    @Test fun missionEmpty() = shoot("mission-empty", Demo.Options(tab = "missions"), setup = ::emptyMission)
    @Test fun missionsEmptyCard() = shoot("missions-empty-card", Demo.Options(tab = "missions"), setup = { m ->
        emptyMission(m)
        m.missionRoute = null
    }) {
        compose.onNodeWithText("Sort the loft").performScrollTo()
    }
    @Test fun formTime() = shoot("form-time", Demo.Options(form = "add")) {
        // Advanced settings opened and a time chosen: the button shows the time, and the time
        // opens under it.
        compose.onNodeWithText("Advanced settings").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Set a time").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Time".uppercase()).performScrollTo()
    }
    // Rooms: two pets moved into a bought garden, the Pet tab showing it.
    private fun garden(m: AppModel) {
        val g = m.world().game
        val moved = g.copy(owned = g.owned + "garden" + "planter-tulips", homes = mapOf("c-cloudlet" to "garden", "c-ember" to "garden"))
        m.local.apply { io.github.dh4618.hatchery.core.Ledger.saveGame(it, moved, "demo", 0.0) }
        m.viewingScene = "garden"
    }
    @Test fun petGarden() = shoot("pet-garden", Demo.Options(tab = "pet"), setup = ::garden)
    @Test fun petGardenNight() = shoot("pet-garden-night", Demo.Options(tab = "pet", theme = "dark"), setup = ::garden)
    @Test fun hatchNoRoom() = shoot("hatch-no-room", Demo.Options(tab = "pet"), setup = { m ->
        garden(m)
        m.noRoomToHatch = true
    })

    /** A blind box opened, `boxed` milliseconds into it, or `torn` after its bag was torn. */
    private fun unbox(name: String, boxed: Long = 5000, torn: Long? = null, theme: String? = null) = shoot(name, Demo.Options(tab = "pet", theme = theme), setup = { m ->
        compose.mainClock.autoAdvance = false
        m.open("e-new", pick = 7)
        m.unboxed = m.unboxed?.let { it.copy(at = it.at - boxed, tornAt = torn?.let { t -> it.at - t }) }
    }) {
        compose.mainClock.advanceTimeBy(100)
    }
    @Test fun petBoxes() = shoot("pet-boxes", Demo.Options(tab = "pet", theme = "dark"), setup = { it.buyEgg() })
    @Test fun petCollection() = shoot("pet-collection", Demo.Options(tab = "pet"), setup = ::garden) {
        // Further down, the room still above it: every pet.
        compose.onAllNodesWithContentDescription("A pet you haven’t met yet")[0].performScrollTo()
        compose.onRoot().performTouchInput { swipeUp(startY = bottom * 0.7f, endY = bottom * 0.5f) }
    }
    @Test fun petHint() = hint("pet-hint", nth = 0)
    @Test fun petHintDark() = hint("pet-hint-dark", theme = "dark", nth = 4)
    /** A pet not yet met, tapped: what it would take, in a bubble over its card. */
    private fun hint(name: String, nth: Int, theme: String = "light") =
        shoot(name, Demo.Options(tab = "pet", theme = theme), setup = ::garden) {
            compose.onAllNodesWithContentDescription("A pet you haven’t met yet")[0].performScrollTo()
            compose.onRoot().performTouchInput { swipeUp(startY = bottom * 0.7f, endY = bottom * 0.55f) }
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            compose.onAllNodesWithContentDescription("A pet you haven’t met yet")[nth].performClick()
            compose.mainClock.advanceTimeBy(500)
        }
    @Test fun album() = shoot("album", Demo.Options(tab = "pet"), setup = { it.showAlbum = true })
    @Test fun albumDark() = shoot("album-dark", Demo.Options(tab = "pet", theme = "dark"), setup = { it.showAlbum = true })
    @Test fun unboxShut() = unbox("unbox-shut", boxed = 0)
    @Test fun unboxBag() = unbox("unbox-bag")
    @Test fun unboxTear() = unbox("unbox-tear", torn = 130)
    @Test fun unboxed() = unbox("unbox", torn = 1200)
    @Test fun unboxedDark() = unbox("unbox-dark", torn = 1200, theme = "dark")
    @Test fun petMoved() = shoot("pet-moved", Demo.Options(tab = "pet"), setup = { m ->
        // Five in the living room, which fits four, and a Garden with space: opening the tab
        // moves the last to arrive there, and says so.
        val g = m.world().game
        val more = listOf(io.github.dh4618.hatchery.core.Entry("c-sprig", "sprig", 99), io.github.dh4618.hatchery.core.Entry("c-pebble", "pebble", 99))
        val crowded = g.copy(owned = g.owned + "garden", creatures = g.creatures + more)
        m.local.apply { io.github.dh4618.hatchery.core.Ledger.saveGame(it, crowded, "demo", 0.0) }
    })
    @Test fun petNewItem() = shoot("pet-new-item", Demo.Options(tab = "pet"), setup = { m ->
        // The tulip planter just bought: the Pet tab opens on the Garden, the planter sparkling.
        garden(m)
        m.viewingScene = io.github.dh4618.hatchery.core.Scenes.LIVING_ROOM
        compose.mainClock.autoAdvance = false
        m.unseen = AppModel.Unseen("planter-tulips", "garden", isRoom = false)
    }) {
        compose.mainClock.advanceTimeBy(400)
    }
    @Test fun petNewRoom() = shoot("pet-new-room", Demo.Options(tab = "pet"), setup = { m ->
        // The Garden just bought: the Pet tab opens on it, "New" by its name.
        garden(m)
        m.viewingScene = io.github.dh4618.hatchery.core.Scenes.LIVING_ROOM
        compose.mainClock.autoAdvance = false
        m.unseen = AppModel.Unseen("garden", "garden", isRoom = true)
    }) {
        compose.mainClock.advanceTimeBy(400)
    }
    @Test fun storeRooms() = shoot("store-rooms", Demo.Options(tab = "store"), setup = ::garden) {
        compose.onNodeWithText("Rooms".uppercase()).performScrollTo()
    }
    @Test fun formAdvanced() = shoot("form-advanced", Demo.Options(form = "add")) {
        compose.onNodeWithText("Advanced settings").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Advanced settings").performScrollTo()
    }

    // A first launch, step by step: the Day page asking for a task, the first blind box's gift,
    // the signpost to it, the box on the Pet tab, the signpost while its egg waits for a star,
    // and an empty Plans tab.
    private fun firstTask(model: AppModel) {
        model.save(io.github.dh4618.hatchery.core.TaskForm.adding(date = model.today, today = model.today).copy(name = "Buy milk"))
    }
    @Test fun firstDay() = shoot("first-day", Demo.Options(fresh = true))
    @Test fun firstGift() = shoot("first-gift", Demo.Options(fresh = true), setup = ::firstTask)
    private fun firstBox(model: AppModel) {
        firstTask(model)
        model.world().gift?.let { model.acceptGift(it.id) }
    }
    private fun firstEgg(model: AppModel) {
        firstBox(model)
        model.open(model.world().game.eggs.first().id, pick = 7)
        model.unboxed = null
    }
    @Test fun firstBox() = shoot("first-box", Demo.Options(fresh = true), setup = ::firstBox)
    @Test fun firstBoxPet() = shoot("first-box-pet", Demo.Options(fresh = true), setup = { m -> firstBox(m); m.tab = io.github.dh4618.hatchery.model.AppTab.PET })
    @Test fun firstEgg() = shoot("first-egg", Demo.Options(fresh = true), setup = ::firstEgg)
    @Test fun firstReady() = shoot("first-ready", Demo.Options(fresh = true), setup = { m ->
        firstEgg(m)
        m.world().log.tasksOn(m.today).firstOrNull()?.let { m.toggle(it.id, m.today) }
        m.world().pending.forEach { m.collect(it, null) }
    })
    @Test fun firstPlans() = shoot("first-plans", Demo.Options(fresh = true, tab = "missions"))
    @Test fun preferences() = shoot("preferences", Demo.Options(goal = io.github.dh4618.hatchery.ui.PREFERENCES_ROUTE))
    @Test fun notifications() = shoot("notifications", Demo.Options(goal = io.github.dh4618.hatchery.ui.NOTIFICATIONS_ROUTE))
    @Test fun yourData() = shoot("your-data", Demo.Options(goal = io.github.dh4618.hatchery.ui.DATA_ROUTE))
    @Test fun account() = shoot("account", Demo.Options(settings = true, signedOut = true)) {
        compose.onNodeWithText("Forgotten your password?").performScrollTo()
    }
}
