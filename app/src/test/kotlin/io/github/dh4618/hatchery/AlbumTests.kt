package io.github.dh4618.hatchery

import android.app.Application
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import io.github.dh4618.hatchery.core.Stage
import io.github.dh4618.hatchery.model.AppModel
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

/** The album, a page of its own: two ways in, and where the app's face is chosen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], qualifiers = "w411dp-h914dp-420dpi")
class AlbumTests {
    @get:Rule
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val model = AppModel(app, LocalStore(null), accounts = null, clock = { 1_795_000_000_000L + compose.mainClock.currentTime })

    private fun show(tab: String) {
        Demo.prepare(model, Demo.Options(tab = tab))
        compose.setContent { HatcheryRoot(model) }
        compose.waitForIdle()
    }

    @Test fun theCollectionsHeadingOpensIt() {
        show("pet")
        compose.onNodeWithContentDescription("Album").performScrollTo().performClick()
        assertTrue(model.showAlbum)
        compose.onNodeWithText("Done").performClick()
        assertFalse(model.showAlbum)
    }

    @Test fun theFaceOpensItFromAnyTabAndIsChosenThere() {
        show("day")
        compose.onNodeWithContentDescription("Your creature: open the album").performClick()
        assertTrue(model.showAlbum)
        val kid = compose.onNode(hasContentDescription("Dumpling · Kid"))
        kid.performClick()
        assertEquals("dumpling" to Stage.KID, model.world().game.icon?.let { it.species to it.stage })
        kid.assertIsSelected()
        kid.performClick()
        assertNull(model.world().game.icon, "the same one again: back to the plain egg")
    }
}
