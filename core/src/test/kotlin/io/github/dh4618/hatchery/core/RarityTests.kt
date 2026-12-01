package io.github.dh4618.hatchery.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The walk the web suite takes: two commons, a rare and a legendary, found in that order.
// The shipped art has every pet Common for now, so the tiers here are the test's own.
class RarityTests {
    private val tiers = mapOf("fox" to "common", "frog" to "common", "cat" to "rare", "inky" to "legendary")

    private fun raised(start: Game, id: String): Game {
        var g = start.selecting(id)!!
        while (true) g = g.feeding(1000, id, tiers) ?: return g
    }

    @Test
    fun everyShippedPetHasATier() {
        for (species in Sprites.speciesIds) assertNotNull(Tier.named(Sprites.tiers[species]), species)
        assertEquals(Tier.COMMON, Tier.of("fox", emptyMap()))
        assertEquals(Tier.COMMON, Tier.of("fox", mapOf("fox" to "mythic")))
        assertEquals(listOf(1, 2, 3), Tier.entries.map { it.sparkles })
    }

    @Test
    fun rarerPetsAreEarned() {
        var g = Game(baseline = 0)
        assertEquals(listOf("fox", "frog"), g.eggPool(tiers))
        g = g.buyingEgg(1000, "e1", tiers)!!.buyingEgg(1000, "e2", tiers)!!
        assertNull(g.buyingEgg(1000, "e3", tiers), "no new pet for a third")
        assertEquals(EggBlock.Held, g.eggBlock(tiers))
        g = g.openingEgg("e1", 0, tiers)!!.openingEgg("e2", 0, tiers)!!
        assertEquals(listOf("fox", "frog"), g.eggs.map { it.species }, "no repeats")
        assertEquals(EggBlock.Rare(2), g.eggBlock(tiers))
        g = raised(g, "e1")
        assertEquals(EggBlock.Rare(1), g.eggBlock(tiers))
        g = raised(g, "e2")
        assertEquals(listOf("cat"), g.eggPool(tiers))
        g = g.buyingEgg(1000, "e3", tiers)!!.openingEgg("e3", 99, tiers)!!
        assertEquals(EggBlock.Legendary, g.eggBlock(tiers))
        g = raised(g, "e3")
        assertEquals(listOf("inky"), g.eggPool(tiers))
        g = g.buyingEgg(1000, "e4", tiers)!!.openingEgg("e4", 7, tiers)!!
        assertEquals(EggBlock.All, g.eggBlock(tiers))
        assertEquals(Tier.LEGENDARY, g.collection(tiers).first { it.id == "e4" }.tier)
    }

    @Test
    fun eachPetIsWeightedOnItsOwn() {
        val g = Game(baseline = 0, eggs = listOf(Entry("e")),
            creatures = listOf(Entry("a", "inky", 99), Entry("b", "inky", 99)))
        val roll = { p: Int -> g.openingEgg("e", p, tiers)!!.eggs[0].species }
        // fox 0–5, frog 6–11, cat 12–14, then round again.
        assertTrue(roll(0) == "fox" && roll(5) == "fox" && roll(6) == "frog" && roll(11) == "frog")
        assertTrue(roll(12) == "cat" && roll(14) == "cat" && roll(15) == "fox" && roll(-7) == "frog")
    }
}
