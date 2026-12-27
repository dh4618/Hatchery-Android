package io.github.dh4618.hatchery

import android.app.Application
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import io.github.dh4618.hatchery.model.AppModel
import io.github.dh4618.hatchery.model.Demo
import io.github.dh4618.hatchery.model.LocalStore
import io.github.dh4618.hatchery.ui.HatcheryRoot
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** The hint of a pet not yet met: a bubble that never needs closing, but closes easily. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h914dp-420dpi")
class HintTests {
    @get:Rule
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val model = AppModel(app, LocalStore(null), accounts = null, clock = { 1_795_000_000_000L })
    private val unmet get() = compose.onAllNodesWithContentDescription("A pet you haven’t met yet")

    @Before fun open() {
        Demo.prepare(model, Demo.Options(tab = "pet"))
        compose.setContent { HatcheryRoot(model) }
        // Clear of the room and of the tabs, with a row above.
        compose.onNodeWithText("Open").performScrollTo()
        compose.onRoot().performTouchInput { swipeUp(startY = bottom * 0.7f, endY = bottom * 0.55f) }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun tap(nth: Int) {
        unmet[nth].performClick()
        pass(300)
    }

    private fun pass(ms: Long) = compose.mainClock.advanceTimeBy(ms)

    /** Which of the pets not yet met have their hint showing. */
    private fun showing(): List<Int> =
        unmet.fetchSemanticsNodes().withIndex().filter { SemanticsProperties.StateDescription in it.value.config }.map { it.index }

    @Test fun itGoesByItself() {
        tap(0)
        assertEquals(listOf(0), showing())
        pass(3000)
        assertEquals(listOf(0), showing())
        pass(1500)
        assertEquals(emptyList(), showing())
    }

    @Test fun anotherPetsTakesItsPlaceAndTheSameOneClosesIt() {
        tap(0)
        tap(1)
        assertEquals(listOf(1), showing())
        tap(1)
        assertEquals(emptyList(), showing())
        tap(1)
        assertEquals(listOf(1), showing())
    }

    @Test fun aTapElsewhereClosesItAndStillDoesItsWork() {
        tap(0)
        val before = model.world().game.activeId
        compose.onNode(hasContentDescription("Dumpling · Common", substring = true)).performClick()
        pass(300)
        assertEquals(emptyList(), showing())
        assertNotEquals(before, model.world().game.activeId)
    }

    @Test fun aTapOnTheBubbleOnlyClosesIt() {
        tap(4)
        val card = unmet[4].fetchSemanticsNode().boundsInRoot
        val before = model.world().game.activeId
        compose.onRoot().performTouchInput { down(card.topCenter.copy(y = card.top - 60f)); up() }
        pass(300)
        assertEquals(emptyList(), showing())
        assertEquals(before, model.world().game.activeId)
    }

    @Test fun scrollingClosesIt() {
        tap(0)
        compose.onRoot().performTouchInput { swipeUp(startY = bottom * 0.7f, endY = bottom * 0.6f) }
        pass(300)
        assertEquals(emptyList(), showing())
    }
}
