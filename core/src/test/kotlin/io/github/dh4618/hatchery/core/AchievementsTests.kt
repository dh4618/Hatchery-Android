package io.github.dh4618.hatchery.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The walk the web and iOS suites take, with a `from` map of the test's own — the same as the
// shipped one today: Ember from a 5-day streak, Moonmoth from 30 days of an every-day task.
class AchievementsTests {
    private val from = mapOf("ember" to "streak-5", "pebble" to "project", "moonmoth" to "daily-30")
    private val t = "2026-12-01"

    private fun run(n: Int, endingDaysAgo: Int = 0, id: String = "x"): Map<DateKey, Day> =
        (0 until n).associate { Dates.addDays(t, -(endingDaysAgo + it)) to Day(completed = mapOf(id to true)) }

    @Test
    fun historyCountsAndEachEggComesOnce() {
        val facts = Achievements.facts(run(12, 40), emptyList(), emptyList(), t)
        assertEquals(listOf("streak-5", "streak-10"), Achievements.earned(facts), "a best run of 12 long ago earns both")
        var g = Game(baseline = 0)
        assertEquals(listOf(Achievements.Gift("streak-5", "ember")), g.giftsWaiting(facts, from))
        g = assertNotNull(g.acceptingGift("streak-5", "gift", facts, from))
        assertTrue(g.eggs == listOf(Entry("gift", "ember", 0)) && g.gifts == listOf("streak-5"))
        assertTrue(g.giftsWaiting(facts, from).isEmpty(), "never again")
    }

    @Test
    fun aFullShelfLeavesItOnTheDoorstep() {
        val facts = Achievements.facts(run(6), emptyList(), emptyList(), t)
        val full = Game(baseline = 0, eggs = listOf("a", "b", "c").map { Entry(it, "dumpling", 0) })
        assertNull(full.acceptingGift("streak-5", "g", facts, from))
        assertEquals(1, full.giftsWaiting(facts, from).size)
        assertNotNull(full.copy(eggs = full.eggs.drop(1)).acceptingGift("streak-5", "g", facts, from))
    }

    @Test
    fun anEveryDayTaskThirtyDaysRunning() {
        val daily = RepeatingTask("d", "Walk", days = listOf(0, 1, 2, 3, 4, 5, 6), createdDate = Dates.addDays(t, -60))
        assertEquals(30, Achievements.facts(run(30, id = "d"), listOf(daily), emptyList(), t).daily)
        assertEquals(0, Achievements.facts(run(40, id = "d"), listOf(daily.copy(days = listOf(1, 2, 3, 4, 5))), emptyList(), t).daily)
    }

    @Test
    fun achievementPetsNeverComeFromTheStore() {
        val store = listOf("dumpling", "cloudlet", "sprig", "puddi", "inky", "starling", "duo", "wobbly", "cap", "lotl", "pip", "toast", "blip", "puff", "lumi", "lune", "eggo")
        assertEquals(store, storePets(from))
        assertEquals(store, Game(baseline = 0).eggPool(emptyMap(), from))
    }

    // Fox, Frog and Tabby Cat are archived: none is found any more, but one you have stays.
    @Test
    fun archivedPetsAreFoundNoMore() {
        assertEquals(listOf("fox", "frog", "cat"), Sprites.archived)
        assertTrue(Sprites.archived.all { Sprites.from[it] == null }, "an archived pet comes from no achievement")
        assertTrue(Sprites.archived.all { s -> Stage.entries.all { Sprites.creatures[s]?.get(it) != null } }, "still drawn")
        assertTrue(storePets().none { it in Sprites.archived })
        assertEquals(Sprites.speciesIds, storePets(emptyMap(), emptyList()))
        val shelf = Game(baseline = 0, eggs = listOf(Entry("e")))
        for (pick in 0 until 40) assertTrue(shelf.openingEgg("e", pick)!!.eggs[0].species !in Sprites.archived, "roll $pick")
        val every = Game(baseline = 0, eggs = listOf(Entry("z")),
            creatures = storePets().mapIndexed { i, s -> Entry("c$i", s) })
        assertTrue(every.openingEgg("z", 7)!!.eggs[0].species !in Sprites.archived, "nor with nothing new left")
        assertEquals(EggBlock.All, every.copy(eggs = emptyList()).eggBlock(), "and none of them is needed to have found every pet")
        assertTrue(Game(baseline = 0).undiscovered().none { it.species in Sprites.archived }, "not greyed out")
        val kept = Game(baseline = 0, creatures = listOf(Entry("f", "fox")), activeId = "f")
        assertTrue(kept.collection(Sprites.tiers).any { it.species == "fox" } && kept.album.any { it.species == "fox" })
        assertEquals(1, kept.feeding(1000, "f")?.creatures?.get(0)?.progress, "and grows")
    }

    @Test
    fun giftsRoundTripAndMerge() {
        val g = Game(baseline = 0, gifts = listOf("streak-5", "from-later"))
        assertEquals(g, Game.read(Json.parse(Json.write(g.toJson()))))
        assertEquals(listOf("streak-5", "x"), Game.read(Json.parse("""{"gifts":["streak-5","streak-5",3,"","x"]}"""))!!.gifts)
        assertEquals(listOf("streak-5", "project"), Game(baseline = 0, gifts = listOf("streak-5")).combining(Game(baseline = 0, gifts = listOf("project", "streak-5"))).gifts)
    }
}
