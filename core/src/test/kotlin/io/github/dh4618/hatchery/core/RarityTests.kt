package io.github.dh4618.hatchery.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The walk the web suite takes: two commons, a rare and a legendary, found in that order.
// The tiers here are the test's own, so the shipped ones can change; `from` leaves the store
// just those four, by giving every other store pet an achievement to come from.
class RarityTests {
    private val tiers = mapOf("dumpling" to "common", "pebble" to "common", "cloudlet" to "rare", "inky" to "legendary")
    private val from = mapOf(
        "ember" to "streak-5", "moonmoth" to "daily-30", "sprig" to "streak-10", "puddi" to "project",
        "starling" to "project", "duo" to "project", "wobbly" to "project", "cap" to "project", "lotl" to "project",
        "pip" to "project", "toast" to "project", "blip" to "project", "puff" to "project", "lumi" to "project",
        "lune" to "project", "eggo" to "project", "ringo" to "project", "mocha" to "project", "rasher" to "project",
    )

    private fun raised(start: Game, id: String): Game {
        var g = start.selecting(id)!!
        while (true) g = g.feeding(1000, id, tiers) ?: return g
    }

    @Test
    fun everyShippedPetHasATier() {
        for (species in Sprites.speciesIds) assertNotNull(Tier.named(Sprites.tiers[species]), species)
        assertEquals(Tier.COMMON, Tier.of("dumpling", emptyMap()))
        assertEquals(Tier.COMMON, Tier.of("dumpling", mapOf("dumpling" to "mythic")))
        assertEquals(listOf(1, 2, 3), Tier.entries.map { it.sparkles })
    }

    @Test
    fun rarerPetsAreEarned() {
        var g = Game(baseline = 0)
        assertEquals(listOf("dumpling", "pebble"), g.eggPool(tiers, from))
        g = g.buyingEgg(1000, "e1", tiers, from)!!.buyingEgg(1000, "e2", tiers, from)!!
        assertNull(g.buyingEgg(1000, "e3", tiers, from), "no new pet for a third")
        assertEquals(EggBlock.Held, g.eggBlock(tiers, from))
        g = g.openingEgg("e1", 0, tiers, from)!!.openingEgg("e2", 0, tiers, from)!!
        assertEquals(listOf("dumpling", "pebble"), g.eggs.map { it.species }, "no repeats")
        assertEquals(EggBlock.Rare(2), g.eggBlock(tiers, from))
        g = raised(g, "e1")
        assertEquals(EggBlock.Rare(1), g.eggBlock(tiers, from))
        g = raised(g, "e2")
        assertEquals(listOf("cloudlet"), g.eggPool(tiers, from))
        g = g.buyingEgg(1000, "e3", tiers, from)!!.openingEgg("e3", 99, tiers, from)!!
        assertEquals(EggBlock.Legendary, g.eggBlock(tiers, from))
        g = raised(g, "e3")
        assertEquals(listOf("inky"), g.eggPool(tiers, from))
        g = g.buyingEgg(1000, "e4", tiers, from)!!.openingEgg("e4", 7, tiers, from)!!
        assertEquals(EggBlock.All, g.eggBlock(tiers, from))
        assertEquals(Tier.LEGENDARY, g.collection(tiers).first { it.id == "e4" }.tier)
    }

    @Test
    fun eachPetIsWeightedOnItsOwn() {
        val g = Game(baseline = 0, eggs = listOf(Entry("e")),
            creatures = listOf(Entry("a", "inky", 99), Entry("b", "inky", 99)))
        val roll = { p: Int -> g.openingEgg("e", p, tiers, from)!!.eggs[0].species }
        // dumpling 0–5, cloudlet 6–8, pebble 9–14, then round again.
        assertTrue(roll(0) == "dumpling" && roll(5) == "dumpling" && roll(6) == "cloudlet" && roll(8) == "cloudlet")
        assertTrue(roll(9) == "pebble" && roll(14) == "pebble" && roll(15) == "dumpling" && roll(-7) == "cloudlet")
    }
}
