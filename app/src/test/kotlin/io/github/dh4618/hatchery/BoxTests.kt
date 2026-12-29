package io.github.dh4618.hatchery

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import io.github.dh4618.hatchery.core.TaskForm
import io.github.dh4618.hatchery.core.Tier
import io.github.dh4618.hatchery.core.starterEgg
import io.github.dh4618.hatchery.model.AppModel
import io.github.dh4618.hatchery.model.AppTab
import io.github.dh4618.hatchery.model.Demo
import io.github.dh4618.hatchery.model.LocalStore
import io.github.dh4618.hatchery.ui.HatcheryRoot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Blind boxes on the Pet tab: a card of their own until they are opened, from the very first. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], qualifiers = "w411dp-h914dp-420dpi")
class BoxTests {
    @get:Rule
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val model = AppModel(app, LocalStore(null), accounts = null, clock = { 1_795_000_000_000L + compose.mainClock.currentTime })

    private fun show(options: Demo.Options) {
        Demo.prepare(model, options)
        compose.setContent { HatcheryRoot(model) }
        compose.waitForIdle()
    }

    private val open get() = compose.onAllNodesWithText("Open")

    @Test fun aBoxBoughtIsOnTheCardAndTheFirstBoughtOpensFirst() {
        show(Demo.Options(tab = "store"))
        model.buyEgg()
        assertTrue(model.newBox, "a dot on the Pet tab")
        model.tab = AppTab.PET
        compose.onNodeWithText("2 egg boxes").assertExists()
        assertFalse(model.newBox, "seen")
        open.assertCountEquals(1)
        open[0].performClick()
        assertEquals("e-new", model.unboxed?.id)
        model.unboxed = null
        compose.onNodeWithText("New egg box").assertExists()
        open[0].performClick()
        model.unboxed = null
        compose.waitForIdle()
        open.assertCountEquals(0)
    }

    @Test fun aNewAccountGoesFromFirstTaskToFirstPet() {
        show(Demo.Options(fresh = true))
        compose.onNodeWithText("Add a task to get your first egg box").assertExists()
        model.save(TaskForm.adding(date = model.today, today = model.today).copy(name = "Buy milk"))
        compose.onNodeWithText("Your first egg box").assertExists()
        compose.onNodeWithText("Got it").performClick()
        // The box is on its way to the Pet tab. It lands by the phone's clock, which may stand
        // still in a test, and nothing would be idle until it did.
        model.flights.clear()
        compose.onNodeWithText("Open your egg box").performClick()
        assertEquals(AppTab.PET, model.tab)
        open[0].performClick()
        val egg = model.world().game.eggs.single()
        assertEquals(Tier.COMMON, Tier.of(egg.species))
        assertEquals(egg.id, model.world().game.activeId, "on show, ready to be fed")
        model.unboxed = null
        model.tab = AppTab.DAY
        compose.onNodeWithText("Tick a task to earn a ★").assertExists()
        assertFalse(model.world().starterReady)
        model.toggle(model.world().log.tasksOn(model.today).first().id, model.today)
        model.world().pending.forEach { model.collect(it, null) }
        compose.waitForIdle()
        assertTrue(model.world().starterReady)
        compose.onNodeWithText("Your egg is ready to hatch").performClick()
        model.feed()
        assertEquals(egg.id, model.world().game.creatures.single().id)
        assertNull(model.world().game.starterEgg)
    }
}
