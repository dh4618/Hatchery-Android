package io.github.dh4618.hatchery

import io.github.dh4618.hatchery.core.Catalogue
import io.github.dh4618.hatchery.core.Sprites
import io.github.dh4618.hatchery.ui.Strings
import io.github.dh4618.hatchery.ui.ThemeId
import io.github.dh4618.hatchery.ui.artDrawable
import org.junit.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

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

    // Every pet has a name and a line about it, in both languages: the Feeding card shows the
    // line once a pet has hatched.
    @Test
    fun everyPetHasANameAndALineAboutIt() {
        for (species in Sprites.speciesIds) for (key in listOf("species.$species", "about.$species")) {
            assertTrue(key in Strings.en && key in Strings.zhCN, "$key is said in both languages")
        }
    }
}
