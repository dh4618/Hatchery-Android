package io.github.dh4618.hatchery

import android.app.Application
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import io.github.dh4618.hatchery.model.AppModel
import io.github.dh4618.hatchery.model.Demo
import io.github.dh4618.hatchery.model.LocalStore
import io.github.dh4618.hatchery.ui.HatcheryRoot
import io.github.dh4618.hatchery.ui.Unboxing
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Opening a blind box: the bag inside waits to be torn, and the egg to be looked at. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class UnboxTests {
    @get:Rule
    val compose = createComposeRule()

    private var at = 1_795_000_000_000L
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val model = AppModel(app, LocalStore(null), accounts = null, clock = { at })

    private fun open() {
        Demo.prepare(model, Demo.Options(tab = "pet"))
        compose.mainClock.autoAdvance = false
        model.open("e-new", pick = 7)
        compose.setContent { HatcheryRoot(model) }
        pass(0)
    }

    private fun pass(ms: Long) {
        at += ms
        compose.mainClock.advanceTimeBy(100)
    }

    private val bag get() = compose.onNode(hasContentDescription("Tap to tear it open"))
    private val egg get() = compose.onNode(hasContentDescription("egg!", substring = true))

    @Test fun theBagWaitsForATapAndTheEggForAnother() {
        open()
        pass(60_000)
        assertNull(model.unboxed?.tornAt, "it waits as long as you like")
        bag.performClick()
        assertNotNull(model.unboxed?.tornAt)
        pass(100)
        bag.performClick()
        assertNotNull(model.unboxed, "a second tap while it tears closes nothing")
        pass(Unboxing.TEARING)
        egg.performClick()
        assertNull(model.unboxed)
    }

    @Test fun aSwipeTearsItToo() {
        open()
        pass(1000)
        bag.performTouchInput { swipeRight() }
        assertNotNull(model.unboxed?.tornAt)
    }

    @Test fun aTapWhileStillInTheBoxOnlyGoesOnToTheBag() {
        open()
        pass(50)
        bag.performClick()
        assertNull(model.unboxed?.tornAt)
        assertEquals(at - Unboxing.SEALED, model.unboxed?.at)
    }

    @Test fun theFramesInOrder() {
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 5), listOf(0L, 200, 270, 340, 450, 590, 99_000).map { Unboxing.frame(it, null) })
        assertEquals(listOf(6, 7, 8, 9, 10, 11, 12, 11), listOf(0L, 90, 180, 280, 370, 510, 960, 1410).map { Unboxing.frame(99_000, it) })
    }
}
