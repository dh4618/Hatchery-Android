package io.github.dh4618.hatchery

import android.app.Application
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import io.github.dh4618.hatchery.core.Dates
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

/** The Progress tab: the ring, the week's circles and the month's list. What they count is
 *  the core's (RecapTests). The demo's today is a Wednesday. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], qualifiers = "w411dp-h914dp-420dpi")
class ProgressTests {
    @get:Rule
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val model = AppModel(app, LocalStore(null), accounts = null, clock = { 1_795_000_000_000L + compose.mainClock.currentTime })

    private fun show(options: Demo.Options) {
        Demo.prepare(model, options)
        compose.setContent { HatcheryRoot(model) }
        compose.waitForIdle()
    }

    private fun shows(text: String) = compose.onNodeWithText(text).assertExists()

    @Test fun aFinishedMissionIsCelebratedInItsWeekOnly() {
        show(Demo.Options(tab = "progress", chestOpened = true))
        shows("8 tasks done")
        shows("Plant the bulbs is finished")
        shows("4 tasks · 18 Nov")
        shows("10 day streak")
        compose.onNodeWithContentDescription("Earlier").performClick()
        compose.onNodeWithText("Plant the bulbs is finished").assertDoesNotExist()
        compose.onNodeWithText("10 day streak").assertDoesNotExist()
    }

    @Test fun theMonthSaysHowMuchInsteadOfWhichDay() {
        show(Demo.Options(tab = "progress", chestOpened = true))
        compose.onNode(hasContentDescription("Stretch, 2 of 3 done")).assertExists()
        shows("Still open today")
        // Round the pet, a day each: Monday all done, today with two still open.
        compose.onNode(hasContentDescription("Mon: 4 of 4 done")).assertExists()
        compose.onNode(hasContentDescription("Wed: 2 of 4 done")).assertExists()
        compose.onNodeWithText("Month").performClick()
        compose.onNode(hasContentDescription("Stretch, 2 of 3 done")).assertDoesNotExist()
        compose.onNodeWithText("Still open today").assertDoesNotExist()
        shows("10 of 27 repeats")
        // Missions, as far as each got: the finished one, and those still open.
        compose.onNodeWithText("Repaint the hall", substring = true).performScrollTo()
        shows("Read Middlemarch")
    }

    @Test fun aNewHatcheryIsAskedToStartAndTakenToToday() {
        show(Demo.Options(tab = "progress", fresh = true))
        shows("Nothing finished yet")
        shows("No streak yet")
        compose.onNodeWithText("See what's left today").assertDoesNotExist()
    }

    @Test fun aSlowWeekLeadsToWhatIsLeftToday() {
        show(Demo.Options(tab = "progress"))
        // The week's repeats unticked: only today's things are left to offer.
        for (n in -2..0) for (id in listOf("r-water", "r-stretch", "r-run")) {
            val date = Dates.addDays(model.today, n)
            if (model.world().log.isDone(date, id)) model.toggle(id, date)
        }
        compose.waitForIdle()
        model.selectedDate = Dates.addDays(model.today, -1)
        compose.onNodeWithText("See what's left today").performScrollTo().performClick()
        assertEquals(AppTab.DAY, model.tab)
        assertEquals(model.today, model.selectedDate)
    }
}
