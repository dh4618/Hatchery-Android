package io.github.dh4618.hatchery.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The hatchery's rules, said on purpose — the iOS app's GameTests, line for line. The parity
// tests check the port gives the same answers, and these say what the answers are for.
//
// Boundaries come from Game.stageAt, never from literals: "one below a threshold is still the
// earlier stage" stays true at any pacing, and a tuning change should not fail them.

private val eggAt = Game.stageAt[0]
private val kidAt = Game.stageAt[1]
private val youngAt = Game.stageAt[2]
private val adultAt = Game.stageAt[3]
private val fresh = Game(baseline = 0)

class StarsAndStagesTests {
    @Test
    fun completedTasksAreCountedByValueNotKey() {
        val log = TaskLog(
            mapOf(
                "2026-11-01" to Day(completed = mapOf("a" to true, "b" to true)),
                "2026-11-02" to Day(completed = mapOf("c" to true, "d" to false)), // d was ticked then unticked
                "2026-11-03" to Day(),
            ),
            emptyList(), "2026-11-03",
        )
        assertEquals(3, log.completedTotal)
        assertEquals(0, TaskLog(emptyMap(), emptyList(), "2026-11-03").completedTotal)
    }

    @Test
    fun starsAreEarnedAboveTheBaseline() {
        val g = Game(baseline = 100)
        assertEquals(0, g.stars(100).balance, "history before the baseline is worth nothing")
        assertEquals(1, g.stars(101).balance, "a task after the baseline is one star")
        assertEquals(5, g.copy(spent = 10).stars(115).balance, "spending reduces the balance")
        assertEquals(0, g.copy(spent = 50).stars(101).balance, "the balance never goes negative")
        assertEquals(0, Game().stars(999).balance, "with no baseline yet, a fresh account starts at zero")
    }

    @Test
    fun stagesBeginAtTheirThresholds() {
        assertEquals(Stage.EGG, Game.stage(0))
        assertEquals(Stage.EGG, Game.stage(eggAt))
        assertEquals(Stage.EGG, Game.stage(kidAt - 1), "one below the hatch threshold is still an egg")
        assertEquals(Stage.KID, Game.stage(kidAt))
        assertEquals(Stage.KID, Game.stage(youngAt - 1))
        assertEquals(Stage.YOUNG, Game.stage(youngAt))
        assertEquals(Stage.YOUNG, Game.stage(adultAt - 1))
        assertEquals(Stage.ADULT, Game.stage(adultAt))
        assertEquals(Stage.ADULT, Game.stage(adultAt + 99), "and stays an adult beyond it")
        assertTrue(Game.isFullyGrown(adultAt) && !Game.isFullyGrown(adultAt - 1))
    }

    @Test
    fun eachStepAsksForItsOwnCost() {
        assertEquals(Game.stageSteps[0], Game.nextStage(eggAt)?.need)
        assertEquals(Game.stageSteps[1], Game.nextStage(kidAt)?.need)
        assertEquals(Game.stageSteps[2], Game.nextStage(youngAt)?.need)
        assertEquals(0, Game.nextStage(kidAt)?.done, "a step starts at zero done")
        assertNull(Game.nextStage(adultAt), "an adult has no next stage")
        assertEquals(Game.stageSteps.runningFold(0) { a, b -> a + b }, Game.stageAt)
    }
}

class EggTests {
    @Test
    fun buyingAndOpening() {
        assertNull(fresh.buyingEgg(Game.EGG_PRICE - 1, "e1"), "cannot buy below the price")
        val g = assertNotNull(fresh.buyingEgg(Game.EGG_PRICE, "e1"))
        assertEquals(1, g.eggs.size, "buying works at exactly the price")
        assertEquals(0, g.stars(Game.EGG_PRICE).balance, "buying spends the stars")
        assertNull(g.eggs[0].species, "a bought egg has no species yet")

        val opened = assertNotNull(g.openingEgg("e1", 7))
        assertNotNull(opened.eggs[0].species, "opening reveals a species")
        assertEquals(opened.eggs[0].species, g.openingEgg("e1", 7)?.eggs?.get(0)?.species, "the same roll gives the same species")
        assertNull(opened.openingEgg("e1", 99), "an already-open egg cannot be re-rolled")
        assertNull(g.openingEgg("nope", 1), "opening an unknown egg is refused")
    }

    // The cap is on eggs held, opened or not, and hatching is what frees a space.
    @Test
    fun theShelfHoldsMaxEggs() {
        val rich = Game.MAX_EGGS * Game.EGG_PRICE + 10
        var g = fresh
        for (i in 0 until Game.MAX_EGGS) {
            g = assertNotNull(g.buyingEgg(rich, "e$i"), "buying egg ${i + 1}")
            assertEquals(Game.MAX_EGGS - i - 1, g.eggsLeft)
        }
        assertNull(g.buyingEgg(rich, "over"), "the shelf refuses one too many")
        assertEquals(0, g.eggsLeft)
        assertEquals(rich - Game.MAX_EGGS * Game.EGG_PRICE, g.stars(rich).balance, "a refused purchase costs nothing")

        val openedAll = g.eggs.fold(g) { acc, e -> acc.openingEgg(e.id, 3) ?: acc }
        assertNull(openedAll.buyingEgg(rich, "over"), "an opened egg still takes its space")

        var hatching = assertNotNull(openedAll.selecting(openedAll.eggs[0].id))
        repeat(kidAt) { hatching = hatching.feeding(rich) ?: hatching }
        assertTrue(hatching.eggs.size == Game.MAX_EGGS - 1 && hatching.creatures.size == 1, "hatching moves it off the shelf")
        assertNotNull(hatching.buyingEgg(rich, "next"), "which makes room for another")
        assertEquals(1, hatching.eggsLeft, "and a hatched creature is not counted against the cap")
    }
}

class RaisingTests {
    private fun twoOpened(): Game =
        fresh.buyingEgg(100, "e1")!!.buyingEgg(100, "e2")!!.openingEgg("e1", 0)!!.openingEgg("e2", 1)!!

    @Test
    fun choosingWhichIsOnShow() {
        val g = twoOpened()
        assertNull(g.copy(eggs = listOf(Entry("x"))).selecting("x"), "an unopened egg cannot be chosen")
        assertNull(g.selecting("nope"), "nor can something you do not own")
        val one = assertNotNull(g.selecting("e1"))
        assertEquals("e1", one.activeId)
        // Nothing accrues to the slot, so swapping costs nothing.
        val swapped = assertNotNull(one.selecting("e2"))
        assertEquals("e2", swapped.activeId, "choosing another just moves it")
        assertEquals(one.eggs.first { it.id == "e1" }.progress, swapped.eggs.first { it.id == "e1" }.progress)
        assertEquals("e2", swapped.selecting("e2")?.activeId, "choosing the one on show is allowed")
    }

    @Test
    fun growingIsFedNotEarned() {
        val stock = 100
        var g = fresh.buyingEgg(stock, "e1")!!.openingEgg("e1", 0)!!
        val species = g.eggs[0].species
        assertEquals(0, g.collection[0].progress, "completing tasks does not grow anything")
        assertNull(g.feeding(stock), "feeding with nothing on show is refused")

        g = assertNotNull(g.selecting("e1"))
        assertEquals(0, g.activeEntry?.progress, "putting it on show does not grow it either")
        assertNull(g.copy(spent = stock).feeding(stock), "feeding with no stars left is refused")

        val afterOne = assertNotNull(g.feeding(stock))
        assertEquals(1, afterOne.activeEntry?.progress, "one meal is one step of progress")
        assertEquals(g.stars(stock).balance - Game.FEED_COST, afterOne.stars(stock).balance)
        assertEquals(1, afterOne.eggs.size + afterOne.creatures.size, "feeding touches nothing else")

        fun eat(game: Game, n: Int): Game = (0 until n).fold(game) { x, _ -> x.feeding(stock) ?: x }
        var fed = eat(g, kidAt - 1)
        assertTrue(fed.eggs.size == 1 && fed.creatures.isEmpty(), "one short of the threshold it is still an egg")
        fed = assertNotNull(fed.feeding(stock))
        assertTrue(fed.creatures.size == 1 && fed.eggs.isEmpty(), "the meal that reaches the threshold hatches it")
        assertEquals(species, fed.creatures[0].species, "it keeps its species")
        assertEquals("e1", fed.activeId, "and stays on show")
        assertEquals(kidAt, fed.activeEntry?.progress, "its progress carries across the hatch")

        fed = eat(fed, youngAt - kidAt)
        assertEquals(Stage.YOUNG, fed.activeEntry?.let { Game.stage(it.progress) })
        fed = eat(fed, adultAt - youngAt)
        assertEquals(adultAt, fed.creatures[0].progress, "the last meal makes it an adult")
        assertEquals("e1", fed.activeId, "a grown creature stays on show")
        assertNull(fed.feeding(stock, "e1"), "and cannot be fed")
        assertEquals(stock - Game.EGG_PRICE - adultAt * Game.FEED_COST, fed.stars(stock).balance, "the whole creature cost its stages in stars")
    }

    @Test
    fun swappingAwayKeepsWhatItAte() {
        val stock = 100
        val g = twoOpened().selecting("e1")!!.feeding(stock)!!
        val find = { x: Game, id: String -> x.eggs.firstOrNull { it.id == id } ?: x.creatures.firstOrNull { it.id == id } }
        val away = assertNotNull(g.selecting("e2"))
        assertEquals(1, find(away, "e1")?.progress, "progress survives being swapped away from")
        val back = assertNotNull(away.selecting("e1"))
        assertEquals(1, back.activeEntry?.progress, "coming back resumes from there")
        val fedBack = assertNotNull(back.feeding(stock))
        assertEquals(2, fedBack.activeEntry?.progress, "feeding reaches the one on show")
        assertEquals(0, find(fedBack, "e2")?.progress, "and not the other one")
    }

    @Test
    fun settlingWithNothingToDoChangesNothing() {
        val g = Game(baseline = 0, creatures = listOf(Entry("c1", "fox", kidAt)), activeId = "c1")
        assertEquals(g, g.settled())
    }

    // Saves written while growth came from completing tasks: what the old rules had accrued
    // is banked, once.
    @Test
    fun theOneTimeFoldForOldSaves() {
        val old = Game(baseline = 0, eggs = listOf(Entry("e1", "fox")), activeId = "e1", activeFrom = 10)
        val now = old.migrated(10 + kidAt - 1)
        assertEquals(kidAt - 1, now.eggs.firstOrNull()?.progress, "what the old rules had accrued is banked")
        assertNull(now.activeFrom, "the marker is gone")
        assertEquals(now, now.migrated(9999), "running it again does nothing")
        assertEquals(old.spent, now.spent, "it does not touch stars")

        val ripe = Game(baseline = 0, eggs = listOf(Entry("e1", "frog")), activeId = "e1", activeFrom = 0).migrated(adultAt)
        assertTrue(ripe.creatures.size == 1 && ripe.eggs.isEmpty(), "a fold that crosses the hatch threshold hatches it")
        assertEquals("e1", ripe.activeId)

        val idle = Game(baseline = 0, creatures = listOf(Entry("c1", "cat", kidAt)), activeFrom = 0).migrated(500)
        assertEquals(kidAt, idle.creatures[0].progress, "an old save with nothing on show gains nothing")
        assertEquals(fresh, fresh.migrated(500), "a new save passes through untouched")
    }
}

class AlbumAndRoomTests {
    @Test
    fun theAlbumIsImpliedByProgress() {
        assertTrue(fresh.album.isEmpty())
        assertTrue(Game(baseline = 0, eggs = listOf(Entry("e1"))).album.isEmpty(), "an unopened egg contributes no picture")
        val opened = Game(baseline = 0, eggs = listOf(Entry("e1", "fox"))).album
        assertEquals(listOf(AlbumRow("fox", listOf(Stage.EGG))), opened, "an opened egg contributes only its egg")
        val young = Game(baseline = 0, creatures = listOf(Entry("c1", "frog", youngAt)))
        assertEquals(listOf(Stage.EGG, Stage.KID, Stage.YOUNG), young.album.firstOrNull()?.stages, "a young adult carries every stage it passed")
        assertEquals(4, Game(baseline = 0, creatures = listOf(Entry("c1", "cat", adultAt))).album.firstOrNull()?.stages?.size)
        val twins = Game(baseline = 0, creatures = listOf(Entry("c1", "fox", adultAt), Entry("c2", "fox")))
        assertTrue(twins.album.size == 1 && twins.album[0].stages.size == 4, "two of a species share a row at the furthest reach")
        val mixed = Game(baseline = 0, creatures = listOf(Entry("c1", "inky", kidAt), Entry("c2", "fox")))
        assertEquals(listOf("inky", "fox"), mixed.album.map { it.species }, "sprite-sheet order, not creature order")
        assertTrue(young.hasPicture("frog", Stage.KID) && !young.hasPicture("frog", Stage.ADULT) && !young.hasPicture("cat", Stage.EGG))
    }

    @Test
    fun pinningAndTheFace() {
        val owned = Game(baseline = 0, creatures = listOf(Entry("c1", "frog", adultAt)))
        assertNull(owned.pinning("cat", Stage.ADULT), "you cannot pin a picture you do not own")
        val pinned = assertNotNull(owned.pinning("frog", Stage.KID))
        assertTrue(pinned.isPinned("frog", Stage.KID) && !pinned.isPinned("frog", Stage.ADULT))
        assertNull(pinned.unpinned().icon)
        assertEquals(owned.creatures, pinned.creatures, "pinning does not disturb the creatures")

        assertNull(fresh.face, "nothing pinned means the generic egg")
        val raising = Game(baseline = 0, creatures = listOf(Entry("c1", "fox", kidAt), Entry("c2", "cat", adultAt)), activeId = "c1")
        assertNull(raising.face, "owning creatures alone does not set the icon")
        val chosen = assertNotNull(raising.pinning("cat", Stage.EGG))
        assertEquals(Icon("cat", Stage.EGG), chosen.face, "pinning is the only thing that sets it")
        val grown = chosen.copy(creatures = chosen.creatures.mapIndexed { i, e -> if (i == 0) e.copy(progress = adultAt) else e })
        assertEquals(chosen.face, grown.face, "and it does not drift when the pet grows")
        assertNull(raising.copy(icon = Icon("inky", Stage.ADULT)).face, "a pin naming a picture you do not own gives the generic egg")
    }

    @Test
    fun whoLivesInTheRoom() {
        assertTrue(fresh.residents.isEmpty())
        val g = Game(baseline = 0, eggs = listOf(Entry("e1"), Entry("e2", "frog")), creatures = listOf(Entry("c1", "fox", adultAt)), activeId = "e2")
        val who = g.residents
        assertTrue(who.none { it.id == "e1" }, "an unopened egg is not a resident")
        assertEquals(false, who.firstOrNull { it.id == "e2" }?.walks, "an opened egg is, sitting still")
        assertEquals(true, who.firstOrNull { it.id == "c1" }?.walks, "a hatched creature walks")
        assertTrue(who.first { it.id == "e2" }.isActive && !who.first { it.id == "c1" }.isActive)
        assertEquals(who.map { it.seed }, g.residents.map { it.seed }, "seeds are stable")
        assertEquals(who.size, who.map { it.seed }.toSet().size, "and differ between pets")
    }

    // The name is the payoff for raising a pet, so it waits until one is fully grown.
    @Test
    fun whatYouCanPutANameTo() {
        assertTrue(Game(baseline = 0, eggs = listOf(Entry("e1"))).knownSpecies.isEmpty())
        assertTrue(Game(baseline = 0, eggs = listOf(Entry("e1", "fox"))).knownSpecies.isEmpty(), "an opened egg names nothing")
        val nearly = Game(baseline = 0, eggs = listOf(Entry("e1", "fox", kidAt - 1)), activeId = "e1")
        assertTrue(nearly.feeding(99)!!.knownSpecies.isEmpty(), "nor does hatching")
        val young = Game(baseline = 0, creatures = listOf(Entry("c1", "fox", adultAt - 1)), activeId = "c1")
        assertTrue(young.knownSpecies.isEmpty(), "nor a young adult")
        assertTrue("fox" in young.feeding(99)!!.knownSpecies, "the meal that grows it up names it")
        val both = Game(
            baseline = 0, eggs = listOf(Entry("e1", "frog"), Entry("e2")),
            creatures = listOf(Entry("c1", "fox", adultAt), Entry("c2", "cat", adultAt), Entry("c3", "inky", kidAt)),
        )
        assertEquals(setOf("fox", "cat"), both.knownSpecies, "exactly the grown ones are named")
        assertTrue(both.album.any { it.species == "frog" }, "the album still lists the unhatched egg")
    }
}

class CatalogueTests {
    // Adding furniture needs no code, so nothing compiles a mistake away: these are what
    // catch a bad entry when the room gets more art.
    @Test
    fun everyEntryIsWellFormed() {
        val items = Catalogue.items
        assertEquals(items.size, items.map { it.id }.toSet().size, "ids are unique")
        assertTrue(items.all { it.isAccessory || it.slot in Catalogue.slots })
        assertTrue(Catalogue.slots.all { slot -> Catalogue.itemsIn(slot).count { it.price == 0 } == 1 }, "one free default per slot")
        assertTrue(items.all { it.price >= 0 })
        assertTrue(Catalogue.forSale.all { it.price > 0 } && Catalogue.forSale.isNotEmpty())

        val drawn = items.filter { it.pieces.isNotEmpty() }
        assertTrue(drawn.all { (it.at ?: 0.0) > 0 && (it.at ?: 1.0) < 1 }, "everything drawn has a position")
        val pieces = drawn.flatMap { it.pieces }
        assertTrue(pieces.all { it.w > 0 && it.h > 0 && it.art.isNotEmpty() && it.layer in Layer.all })
        assertTrue(pieces.all { it.y + it.h <= Room.BASE_HEIGHT }, "nothing hangs off the bottom of the room")
        assertTrue(pieces.filter { it.layer == Layer.FLOOR }.all { it.y >= Room.FLOOR_TOP_Y })
        assertTrue(pieces.all { it.layer < Layer.PETS }, "furniture is behind the pets")
        assertTrue(Layer.FURNITURE_BACK < Layer.NESTED && Layer.NESTED < Layer.FURNITURE_FRONT, "a nest holds what sits in it")
        assertTrue(listOf("nest", "carpet").all { Catalogue.defaultItem(it)?.seatY != null })
    }

    @Test
    fun theNestSeatsEveryClutch() {
        val nest = assertNotNull(Catalogue.defaultItem("nest"))
        assertTrue(nest.clutch.size >= Game.MAX_EGGS, "a clutch of every size up to the shelf")
        assertTrue(nest.clutch.withIndex().all { it.value.size == it.index + 1 })
        assertTrue(nest.clutch.all { it.toSet().size == it.size }, "no two eggs share a spot")
        // An egg is 12 base pixels of drawing, so a spot may sit up to 6 off the nest.
        assertTrue(nest.clutch.all { row -> row.all { abs(it.dx) + 6 <= nest.pieces[0].w / 2 } })
        assertTrue(listOf(0, 1, 2, 3, 4, 7).all { Placement.clutchSpots(nest, it).size == it })
        assertTrue(Placement.clutchSpots(Catalogue.defaultItem("carpet"), 3).isEmpty())
    }

    @Test
    fun nothingOverlapsSolidFurnitureInTheNarrowestRoom() {
        val drawn = Catalogue.items.filter { it.pieces.isNotEmpty() }
        val span = { it: Item ->
            val c = it.at!! * Room.BASE_WIDTH
            val half = it.width.toDouble() / 2
            (c - half) to (c + half)
        }
        val clashes = ArrayList<String>()
        drawn.forEachIndexed { i, a ->
            for (b in drawn.drop(i + 1)) {
                if (!(a.solid || b.solid || (a.isAccessory && b.isAccessory))) continue
                val (a0, a1) = span(a)
                val (b0, b1) = span(b)
                if (a0 < b1 && b0 < a1) clashes.add("${a.id}/${b.id}")
            }
        }
        assertTrue(clashes.isEmpty(), "$clashes")
        assertTrue(drawn.all { span(it).first >= 0 && span(it).second <= Room.BASE_WIDTH })
    }

    @Test
    fun owningBuyingAndEquipping() {
        val cushion = assertNotNull(Catalogue.item("cushion"))
        val wall = assertNotNull(Catalogue.defaultItem("wallpaper"))
        assertTrue(fresh.isOwned(wall.id) && !fresh.isOwned(cushion.id) && !fresh.isOwned("no-such-thing"))
        val asItComes = fresh.furnishing
        assertTrue(Catalogue.slots.all { asItComes.slots[it] == Catalogue.defaultItem(it)?.id }, "an untouched save is fully furnished")
        assertTrue(asItComes.accessories.isEmpty())

        assertNull(fresh.buyingItem(cushion.id, cushion.price - 1), "cannot buy below the price")
        val bought = assertNotNull(fresh.buyingItem(cushion.id, cushion.price))
        assertEquals(0, bought.stars(cushion.price).balance)
        assertTrue(bought.furnishing.accessories == listOf(cushion.id) && bought.isOwned(cushion.id))
        assertNull(bought.buyingItem(cushion.id, 999), "buying the same thing twice is refused")
        assertNull(fresh.buyingItem(wall.id, 999), "a free item cannot be bought")
        assertNull(fresh.buyingItem("no-such-thing", 999))
        assertNull(bought.equipping(cushion.id), "an accessory cannot be equipped")
        assertNull(fresh.equipping(wall.id), "the default is already in its slot")

        val both = assertNotNull(fresh.buyingItem(cushion.id, 99)?.buyingEgg(99, "e1"))
        assertEquals(99 - cushion.price - Game.EGG_PRICE, both.stars(99).balance, "one pot of stars")
    }

    // A hand-edited save, or art that has left the app: the room still draws.
    @Test
    fun aStrangeSaveStillFurnishesTheRoom() {
        val json = """{"baseline":0,"spent":3,"owned":["cushion","from-a-later-version",7,null],"room":{"wallpaper":"gone","nest":"cushion","carpet":42}}"""
        val g = Game.read(Json.parse(json))!!
        assertEquals(listOf("cushion", "from-a-later-version"), g.owned, "a dead id survives, a non-string does not")
        val room = g.furnishing
        assertEquals("wall-plaster", room.slots["wallpaper"], "something unknown falls back to the default")
        assertEquals("nest-woven", room.slots["nest"], "something from another slot does too, even when owned")
        assertEquals("carpet-round", room.slots["carpet"], "and so does something that is not a string")
        assertEquals(listOf("cushion"), room.accessories, "a dead id furnishes nothing")
    }
}

class PlacementTests {
    private val nest = Catalogue.defaultItem("nest")!!
    private val carpetAt = Catalogue.defaultItem("carpet")!!.at!!

    private fun resident(id: String, stage: Stage, shown: Boolean = false) =
        Resident(id, "dumpling", stage, stage != Stage.EGG, shown, 0u)

    @Test
    fun theFirstPetToHatchSitsOnTheCarpet() {
        // In the room by how grown they are; on the carpet by when they hatched.
        val room = listOf(resident("b", Stage.ADULT), resident("a", Stage.KID), resident("e", Stage.EGG))
        assertEquals("a", Placement.onCarpet(room, listOf("a", "b")))
        assertNull(Placement.onCarpet(listOf(resident("e", Stage.EGG)), emptyList()))
        assertNull(Placement.onCarpet(emptyList(), listOf("a")), "nobody in the room")
    }

    @Test
    fun choosingAPetMovesNobody() {
        val hatched = listOf("a", "b")
        val choices = listOf(
            listOf(resident("a", Stage.KID, shown = true), resident("b", Stage.ADULT), resident("e", Stage.EGG)),
            listOf(resident("a", Stage.KID), resident("b", Stage.ADULT, shown = true), resident("e", Stage.EGG)),
            listOf(resident("a", Stage.KID), resident("b", Stage.ADULT), resident("e", Stage.EGG, shown = true)),
        )
        assertTrue(choices.all { Placement.onCarpet(it, hatched) == "a" })
    }

    @Test
    fun theCarpetPassesOnOnlyWhenItsPetLeaves() {
        assertEquals("b", Placement.onCarpet(listOf(resident("b", Stage.ADULT), resident("c", Stage.KID)), listOf("a", "b", "c")))
    }

    @Test
    fun thePlayAreaKeepsEveryWalkInsideTheRoom() {
        for (width in listOf(128.0, 134.0, 160.0, 187.0)) {
            val (lo, hi) = Placement.playArea(nest.at, nest.width, width)
            assertTrue(abs(lo * width - (nest.at!! * width + nest.width.toDouble() / 2 + Room.SPRITE.toDouble() / 3)) < 1e-9, "starts just past the nest at $width")
            assertTrue(lo * width - Room.reach >= 0 && hi * width + Room.reach <= width + 1e-9)
        }
    }

    @Test
    fun oneOtherPetGoesAsFarAsTheFloorAllows() {
        val area = Placement.playArea(nest.at, nest.width, 134.0)
        val one = Placement.spreadOut(1, area, carpetAt)[0]
        assertEquals(maxOf(carpetAt - area.lo, area.hi - carpetAt), abs(one - carpetAt))
        assertTrue(abs(one - carpetAt) * 134 >= Room.SPRITE, "the two sprites are wholly apart")
    }

    @Test
    fun nobodyIsNearerAnyoneThanTheyHaveToBe() {
        val area = Placement.playArea(nest.at, nest.width, 134.0)
        for (count in 1..6) {
            val xs = Placement.spreadOut(count, area, carpetAt)
            assertTrue(xs.size == count && xs == xs.sorted() && xs.all { it >= area.lo - 1e-9 && it <= area.hi + 1e-9 })
            val all = (xs + carpetAt).sorted()
            val closest = all.zipWithNext { a, b -> b - a }.min()
            val best = (0..count).maxOf { left ->
                minOf(
                    if (left > 0) (carpetAt - area.lo) / left else Double.POSITIVE_INFINITY,
                    if (count - left > 0) (area.hi - carpetAt) / (count - left) else Double.POSITIVE_INFINITY,
                )
            }
            assertTrue(abs(closest - best) < 1e-9, "count $count")
        }
    }

    @Test
    fun neighboursNeverShareADepth() {
        val area = Placement.playArea(nest.at, nest.width, 134.0)
        val xs = Placement.spreadOut(5, area, carpetAt)
        val byX = xs.zip(Placement.lanes(xs, carpetAt)).sortedBy { it.first }
        val sameSide = { a: Double, b: Double -> (a < carpetAt) == (b < carpetAt) }
        assertTrue(byX.zipWithNext().all { (a, b) -> !sameSide(a.first, b.first) || a.second != b.second })
        val nextToShow = listOfNotNull(byX.lastOrNull { it.first < carpetAt }, byX.firstOrNull { it.first >= carpetAt })
        assertTrue(nextToShow.all { it.second == Placement.Lane.BACK }, "whoever stands next to the one on show stands behind it")
        assertEquals(listOf(0.2, 0.5, 0.8), Placement.spreadOut(3, Span(0.2, 0.8)), "with nobody on show, wall to wall")
        assertEquals(listOf(0.5), Placement.spreadOut(1, Span(0.2, 0.8)))
        assertTrue(Placement.spreadOut(0, area, carpetAt).isEmpty())
    }

    @Test
    fun theLanesAreOnTheFloorAndInsideTheRoom() {
        assertTrue(Room.BACK_LANE + Room.SPRITE > Room.FLOOR_TOP_Y && Room.FRONT_LANE + Room.SPRITE + 1 <= Room.BASE_HEIGHT && Room.BACK_LANE - 2 >= 0)
        val seat = Catalogue.defaultItem("carpet")!!.seatY!!
        assertTrue(Room.BACK_LANE < seat && Room.FRONT_LANE > seat)
    }
}

class ArtTests {
    // Cheap to check, and easy to get wrong when the art is regenerated from the drawings.
    @Test
    fun everySpriteIsWhole() {
        assertEquals(listOf("dumpling", "cloudlet", "pebble", "ember", "sprig", "moonmoth", "puddi", "inky", "starling", "duo", "wobbly", "cap", "lotl", "pip", "toast", "blip", "puff", "lumi", "lune", "eggo", "fox", "frog", "cat"), Sprites.speciesIds)
        assertEquals(Sprites.speciesIds.toSet(), Sprites.creatures.keys, "drawings for every species, and no more")
        val hex = Regex("^#[0-9A-F]{6}$")
        for (species in Sprites.speciesIds) {
            for (stage in Stage.entries) {
                val s = Sprites.sprite(species, stage)
                val label = "$species/$stage"
                val names = if (stage == Stage.EGG) listOf("idle", "wobble") else listOf("idle", "blink", "pet")
                assertTrue(names.all { s.frames(it).isNotEmpty() }, "$label: every animation the app shows")
                val frames = s.animations.values.flatten()
                assertTrue(s.w == 24 && s.h == 24, "$label: one canvas")
                assertTrue(frames.all { f -> f.size == s.h && f.all { it.length == s.w } }, "$label: every frame the same shape")
                // No two frames the same — except a blink, which a pet drawn with eyes too small to
                // shut (the newer pets as kids) may draw just like its open face.
                val distinct = s.animations.filterKeys { it != "blink" }.values.flatten()
                assertEquals(distinct.size, distinct.map { it.joinToString("") }.toSet().size, "$label: no two frames the same")
                val used = frames.flatten().joinToString("").toSet() - '.'
                assertTrue(used.all { ch -> Sprites.ALPHABET.indexOf(ch).let { it >= 0 && it < s.palette.size } }, "$label: every palette index resolves")
                assertTrue(s.palette.all { hex.matches(it) }, "$label: plain hex")
                // Except a pet the art says floats (Cloudlet, Puff…), drawn a pixel or so up on purpose.
                assertTrue(species in Sprites.floating || s.rows.last().any { it != '.' }, "$label: stands on the last row")
                val head = Sprites.headAnchor(s)
                assertTrue(s.rows[head.y].any { it != '.' } && s.rows.take(head.y).all { r -> r.all { it == '.' } }, "$label: the heart is on the top row it draws")
            }
        }
        assertEquals(Sprites.mysteryEgg, Sprites.sprite("nope", Stage.ADULT), "an unknown species is the mystery egg")
        assertFalse(Sprites.star.hasAltFrame)
    }

    // The sixteen pairs that were measured by hand before the anchor was derived.
    @Test
    fun theHeadAnchorReproducesTheHandMeasuredTable() {
        val was = mapOf(
            "fox" to mapOf(Stage.EGG to (8 to 12), Stage.KID to (8 to 11), Stage.YOUNG to (3 to 11), Stage.ADULT to (1 to 11)),
            "frog" to mapOf(Stage.EGG to (8 to 12), Stage.KID to (13 to 11), Stage.YOUNG to (11 to 11), Stage.ADULT to (3 to 12)),
            "cat" to mapOf(Stage.EGG to (8 to 12), Stage.KID to (6 to 11), Stage.YOUNG to (4 to 11), Stage.ADULT to (0 to 12)),
            "inky" to mapOf(Stage.EGG to (8 to 12), Stage.KID to (11 to 12), Stage.YOUNG to (8 to 12), Stage.ADULT to (5 to 12)),
        )
        for ((species, stages) in was) {
            for ((stage, pair) in stages) {
                val a = Sprites.headAnchor(Sprites.sprite(species, stage))
                assertEquals(PixelPoint(pair.second, pair.first), a, "$species/$stage")
            }
        }
    }
}
