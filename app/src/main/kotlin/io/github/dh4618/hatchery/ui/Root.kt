package io.github.dh4618.hatchery.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.dh4618.hatchery.model.AppModel
import io.github.dh4618.hatchery.model.LocalWorld
import io.github.dh4618.hatchery.model.World

val LocalModel = staticCompositionLocalOf<AppModel> { error("no app model") }

/** Hands the screens what everything saved adds up to. The world is worked out afresh from
 *  the snapshot whenever it changes, so no screen holds a copy of anything; each reads the
 *  world and changes things through the app model. */
@Composable
fun HatcheryRoot(model: AppModel) {
    val world = World(model.snapshot, model.today)
    CompositionLocalProvider(
        LocalModel provides model,
        LocalWorld provides world,
        LocalPalette provides model.palette,
        LocalLang provides model.lang,
    ) {
        AppShell()
    }
}
