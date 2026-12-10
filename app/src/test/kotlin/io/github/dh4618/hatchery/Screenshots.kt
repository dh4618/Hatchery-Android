package io.github.dh4618.hatchery

import android.app.Application
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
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
    private fun shoot(name: String, options: Demo.Options, at: Long = wednesday, before: () -> Unit = {}) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val model = AppModel(app, LocalStore(null), accounts = null, clock = { at })
        Demo.prepare(model, options)
        compose.setContent { HatcheryRoot(model) }
        compose.waitForIdle()
        before()
        compose.waitForIdle()
        captureScreenRoboImage("../docs/screenshots/$name.png")
    }

    @Test fun day() = shoot("day", Demo.Options())
    @Test fun dayDark() = shoot("day-dark", Demo.Options(theme = "dark"))
    @Test fun dayChinese() = shoot("day-zh", Demo.Options(language = "zh-CN"))
    @Test fun form() = shoot("form", Demo.Options(form = "add"))
    @Test fun formDeadline() = shoot("form-deadline", Demo.Options(form = "add")) {
        // The deadline's date segment, chosen: the calendar opens right under it.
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
    @Test fun progress() = shoot("progress", Demo.Options(tab = "progress"))
    @Test fun settings() = shoot("settings", Demo.Options(settings = true))
    @Test fun category() = shoot("category", Demo.Options(goal = "g-home"))
    @Test fun categoryForm() = shoot("category-form", Demo.Options(tab = "missions")) {
        compose.onNodeWithText("New category").performScrollTo().performClick()
    }
    @Test fun formNewCategory() = shoot("form-new-category", Demo.Options(form = "add")) {
        // The task form's "+ New" category: a name and Add, right under the categories.
        compose.onNodeWithText("New").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Category".uppercase()).performScrollTo()
    }
    @Test fun preferences() = shoot("preferences", Demo.Options(goal = io.github.dh4618.hatchery.ui.PREFERENCES_ROUTE))
    @Test fun notifications() = shoot("notifications", Demo.Options(goal = io.github.dh4618.hatchery.ui.NOTIFICATIONS_ROUTE))
    @Test fun yourData() = shoot("your-data", Demo.Options(goal = io.github.dh4618.hatchery.ui.DATA_ROUTE))
    @Test fun account() = shoot("account", Demo.Options(settings = true, signedOut = true)) {
        compose.onNodeWithText("Forgotten your password?").performScrollTo()
    }
}
