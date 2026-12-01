package io.github.dh4618.hatchery

import io.github.dh4618.hatchery.core.Catalogue
import io.github.dh4618.hatchery.ui.ThemeId
import io.github.dh4618.hatchery.ui.artDrawable
import org.junit.Test
import kotlin.test.assertNotNull

class ArtTests {
    // Every picture the app asks for by name has one: the catalogue's pieces and shadows, a wall
    // for every theme, and the heart. The list of pictures is made from the iOS repository's
    // art/, and a name it lacks would show the plain wall instead.
    @Test
    fun everyArtNameHasAPicture() {
        val names = Catalogue.items.flatMap { item -> item.pieces.map { it.art } + listOfNotNull(item.shadow?.art) } +
            ThemeId.entries.map { it.roomTile } + "heart"
        for (name in names) assertNotNull(artDrawable(name), "no picture named $name")
    }
}
