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

    // Every pet has a line about it in both languages (the Feeding card shows it once a pet
    // has hatched), and a name in English only: a pet's name is its name in every language.
    @Test
    fun everyPetHasANameAndALineAboutIt() {
        for (species in Sprites.speciesIds) {
            assertTrue("about.$species" in Strings.en && "about.$species" in Strings.zhCN, "about.$species is said in both languages")
            assertTrue("species.$species" in Strings.en, "species.$species has an English name")
            assertTrue("species.$species" !in Strings.zhCN, "species.$species is not translated")
        }
    }
}
