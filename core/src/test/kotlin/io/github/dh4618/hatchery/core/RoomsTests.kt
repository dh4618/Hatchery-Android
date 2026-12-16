package io.github.dh4618.hatchery.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Rooms (Scenes in Items.kt): the living room and the rooms bought in the store, four hatched
// pets to a room, and an egg that can hatch only into a room with space. The iOS app's
// RoomsTests, line for line.

class RoomsTests {
    private val tiers = mapOf("cloudlet" to "common", "pebble" to "common", "ember" to "common", "sprig" to "common", "puddi" to "common")
    private val hatchAt = Game.stageAt(Tier.COMMON, "puddi")[1]

    /** `n` hatched pets in the living room, and an egg one meal from hatching, on show. */
    private fun hatchery(n: Int, owned: List<String> = emptyList()) = Game(
        baseline = 0,
        creatures = listOf("cloudlet", "pebble", "ember", "sprig").take(n).map { Entry("c-$it", it, hatchAt) },
        eggs = listOf(Entry("e-puddi", "puddi", hatchAt - 1)),
        activeId = "e-puddi",
        owned = owned,
    )

    @Test
    fun everyoneHasTheLivingRoomAndBuysTheRest() {
        val g = hatchery(0)
        assertEquals(listOf(Scenes.LIVING_ROOM), g.scenes.map { it.id })
        assertFalse(g.ownsScene("garden"))
        assertNull(g.buyingScene("garden", 0), "not enough stars")
        assertNull(g.buyingScene(Scenes.LIVING_ROOM, 100), "the living room isn't for sale")
        val bought = assertNotNull(g.buyingScene("garden", 100))
        assertTrue(bought.ownsScene("garden"))
        assertEquals(Scenes.scene("garden")!!.price, bought.spent)
        assertNull(bought.buyingScene("garden", 100), "bought once")
    }

    @Test
    fun anEggHatchesOnlyIntoARoomWithSpace() {
        val room = hatchery(3)
        assertTrue(room.hatchesWhenFed())
        // With space in the living room, a meal with no room named hatches it there.
        val there = assertNotNull(room.feeding(100, tiers = tiers))
        assertEquals(Scenes.LIVING_ROOM, there.homeOf("e-puddi"))
        assertTrue(there.homes.isEmpty())

        // Full, with nowhere else: it can't hatch.
        val full = hatchery(4)
        assertTrue(full.scenesWithSpace.isEmpty())
        assertNull(full.feeding(100, tiers = tiers))
        assertNull(full.feeding(100, tiers = tiers, home = Scenes.LIVING_ROOM))

        // A garden bought, it goes there, or wherever it is sent that has space.
        val garden = full.copy(owned = listOf("garden"))
        val sent = assertNotNull(garden.feeding(100, tiers = tiers, home = "garden"))
        assertEquals("garden", sent.homeOf("e-puddi"))
        assertEquals(listOf("e-puddi"), sent.livingIn("garden").map { it.id })
        assertNull(garden.feeding(100, tiers = tiers, home = "attic"), "not a room you have")

        // A meal that doesn't hatch anything needs no room, even with every room full.
        assertFalse(full.hatchesWhenFed("c-cloudlet"))
        assertNotNull(full.feeding(100, id = "c-cloudlet", tiers = tiers))
    }

    @Test
    fun aPetMovesOnlyToARoomWithSpace() {
        val g = hatchery(4, owned = listOf("garden"))
        assertNull(g.moving("c-cloudlet", "attic"), "not yours")
        assertNull(g.moving("c-cloudlet", Scenes.LIVING_ROOM), "already there")
        assertNull(g.moving("e-puddi", "garden"), "an egg stays in the nest")
        val moved = assertNotNull(g.moving("c-cloudlet", "garden"))
        assertEquals("garden", moved.homeOf("c-cloudlet"))
        assertTrue(moved.hasSpace(Scenes.LIVING_ROOM))
        // Back home, the save forgets it ever left.
        val back = assertNotNull(moved.moving("c-cloudlet", Scenes.LIVING_ROOM))
        assertTrue(back.homes.isEmpty())
    }

    @Test
    fun aPetInARoomYouDontHaveLivesInTheLivingRoom() {
        val g = hatchery(1).copy(homes = mapOf("c-cloudlet" to "attic"))
        assertEquals(Scenes.LIVING_ROOM, g.homeOf("c-cloudlet"))
        assertEquals(Scenes.LIVING_ROOM, g.homeOf("e-puddi"))
    }

    @Test
    fun anOverfullRoomTakesTurnsWithThePetOnShowAlwaysThere() {
        // From before rooms: six in the living room.
        val six = Game(
            baseline = 0,
            creatures = (1..6).map { Entry("c-$it", "cloudlet", hatchAt) },
            activeId = "c-5",
        )
        for (visit in 0u..5u) {
            val out = six.showing(Scenes.LIVING_ROOM, visit)
            assertEquals(Scenes.CAPACITY, out.size)
            assertTrue(out.any { it.id == "c-5" })
        }
        assertTrue((0u..9u).map { six.showing(Scenes.LIVING_ROOM, it).map { e -> e.id }.toSet() }.toSet().size > 1, "they take turns")
    }

    @Test
    fun homesAreSavedAndMergedPerPet() {
        val g = hatchery(2, owned = listOf("garden")).copy(homes = mapOf("c-cloudlet" to "garden"))
        assertEquals(g, Game.read(g.toJson()))
        assertFalse("homes" in hatchery(2).toJson(), "not written until a pet lives elsewhere")

        // Where a pet lives is a choice: the newest copy that says, pet by pet.
        val older = SavedGame(g.copy(homes = mapOf("c-cloudlet" to "garden", "c-pebble" to "garden")), 1.0)
        val newer = SavedGame(g.copy(homes = mapOf("c-cloudlet" to Scenes.LIVING_ROOM)), 5.0)
        val merged = Game.merging(listOf(older, newer))
        assertEquals(Scenes.LIVING_ROOM, merged.homes["c-cloudlet"])
        assertEquals("garden", merged.homes["c-pebble"])
    }

    /** `names` hatched pets, all in the living room, and the first on show. */
    private fun crowded(names: List<String>, owned: List<String> = emptyList()) = Game(
        baseline = 0,
        creatures = names.map { Entry("c-$it", it, hatchAt) },
        activeId = "c-${names.first()}",
        owned = owned,
    )

    @Test
    fun theExtraPetsMoveToARoomWithSpace() {
        val five = listOf("cloudlet", "pebble", "ember", "sprig", "puddi")
        assertNull(crowded(five).rehoming(), "nowhere to go")
        assertNull(crowded(five.take(4), owned = listOf("garden")).rehoming(), "nobody over")

        val (moved, moves) = assertNotNull(crowded(five, owned = listOf("garden")).rehoming())
        // The last to arrive goes.
        assertEquals(listOf(Game.Move("c-puddi", "garden")), moves)
        assertEquals(4, moved.livingIn(Scenes.LIVING_ROOM).size)
        assertEquals(listOf("c-puddi"), moved.livingIn("garden").map { it.id })
        assertNull(moved.rehoming(), "settled")
    }

    @Test
    fun thePetOnShowStaysAndTheRoomsFillInTheStoresOrder() {
        val names = listOf("cloudlet", "pebble", "ember", "sprig", "puddi", "inky", "lune", "toast", "wobbly", "lumi")
        // The last on show: it stays, and the next ones back go.
        val game = crowded(names, owned = listOf("kitchen", "garden")).copy(activeId = "c-lumi")
        val (moved, moves) = assertNotNull(game.rehoming())
        assertEquals(6, moves.size)
        assertEquals(listOf("garden", "garden", "garden", "garden", "kitchen", "kitchen"), moves.map { it.to })
        assertEquals(listOf("c-wobbly", "c-toast", "c-lune", "c-inky", "c-puddi", "c-sprig"), moves.map { it.id })
        assertEquals(Scenes.LIVING_ROOM, moved.homeOf("c-lumi"))
        assertEquals(4, moved.livingIn(Scenes.LIVING_ROOM).size)
    }
}
