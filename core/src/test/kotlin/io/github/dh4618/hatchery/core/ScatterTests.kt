package io.github.dh4618.hatchery.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Pets in new places on each visit to the room (Placement.scattered): the iOS app's
// ScatterTests.swift, case for case.

class ScatterTests {
    private val ids = listOf("c", "a", "d", "b", "e")
    private val area = Span(0.3, 0.9)

    @Test fun visitZeroIsTheEvenLayoutInIdOrder() {
        val placed = Placement.scattered(ids, area, 0u)
        assertEquals(listOf("a", "b", "c", "d", "e"), placed.map { it.first })
        assertEquals(Placement.spreadOut(5, area), placed.map { it.second })
    }

    @Test fun anotherVisitMovesThemButKeepsThemApartAndInside() {
        val even = Placement.spreadOut(5, area)
        val gap = even[1] - even[0]
        val orders = HashSet<List<String>>()
        for (visit in 1u..40u) {
            val placed = Placement.scattered(ids, area, visit)
            assertEquals(ids.toSet(), placed.map { it.first }.toSet())
            assertTrue(placed.all { it.second in area.lo..area.hi })
            val xs = placed.map { it.second }
            for (i in 1 until xs.size) assertTrue(xs[i] - xs[i - 1] >= gap / 2 - 1e-9)
            orders += placed.map { it.first }
        }
        assertTrue(orders.size > 10, "a different order most visits")
    }

    @Test fun theSameVisitIsTheSamePlaces() {
        assertEquals(Placement.scattered(ids, area, 7u), Placement.scattered(ids, area, 7u))
    }

    @Test fun oneAloneWandersAroundTheMiddle() {
        val xs = (1u..20u).map { Placement.scattered(listOf("a"), area, it).single().second }
        assertTrue(xs.all { abs(it - 0.6) <= 0.15 + 1e-9 })
        assertTrue(xs.toSet().size > 5)
    }

    @Test fun aSleepingPetStaysWhereItWasAndTheOthersMoveAroundIt() {
        val first = Placement.scattered(ids, area, 3u)
        val b = first.first { it.first == "b" }
        val even = Placement.spreadOut(5, area)
        val gap = even[1] - even[0]
        var moved = false
        for (visit in 4u..30u) {
            val next = Placement.scattered(ids, area, visit, keep = mapOf("b" to b.second))
            assertEquals(b.second, next.first { it.first == "b" }.second)
            assertEquals(ids.toSet(), next.map { it.first }.toSet())
            val xs = next.map { it.second }
            for (i in 1 until xs.size) assertTrue(xs[i] - xs[i - 1] >= gap / 2 - 1e-9)
            // In the same place in the order too, so it stays in its lane.
            assertEquals(first.indexOfFirst { it.first == "b" }, next.indexOfFirst { it.first == "b" })
            if (next.map { it.first } != first.map { it.first }) moved = true
        }
        assertTrue(moved, "the awake ones still move")
    }
}
