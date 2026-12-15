package io.github.dh4618.hatchery.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Pets walking about a room with no nest (Roaming): the iOS app's RoamingTests.swift, case
// for case.

class RoamingTests {
    private val area = Placement.playArea(null, 0, 160.0)
    private val ids = listOf("c-cloudlet", "c-ember", "c-moss", "c-inky")

    @Test fun staysOnTheFloorAndInsideTheRoom() {
        for (id in ids) {
            var t = 0.0
            while (t < 600) {
                val at = Roaming.at(id, t, area, 160.0)
                assertTrue(at.x >= area.lo - 0.5 / 160 && at.x <= area.hi + 0.5 / 160, "$id at $t: ${at.x}")
                assertTrue(at.top in Roaming.BACK..Roaming.FRONT, "$id at $t: ${at.top}")
                t += 0.25
            }
        }
    }

    @Test fun getsAboutTheWholeFloor() {
        for (id in ids) {
            val spots = (0L until 60L).map { Roaming.spot(id, it, area) }
            val xs = spots.map { it.x }
            assertTrue(xs.min() < area.lo + 0.2 * (area.hi - area.lo), id)
            assertTrue(xs.max() > area.hi - 0.2 * (area.hi - area.lo), id)
            assertTrue(spots.any { it.top == Roaming.BACK } && spots.any { it.top == Roaming.FRONT }, id)
        }
    }

    @Test fun walksAPixelAtATimeWithNoJumps() {
        for (id in ids) {
            var last = Roaming.at(id, 0.0, area, 160.0)
            var t = 0.05
            while (t < 300) {
                val at = Roaming.at(id, t, area, 160.0)
                // A twentieth of a second at the fastest pace is well under two pixels.
                assertTrue(abs(at.x - last.x) * 160 <= 2.0 + 1e-9, "$id at $t")
                assertTrue(abs(at.top - last.top) <= 1, "$id at $t")
                assertEquals(at.x * 160, Math.rint(at.x * 160), 1e-9)
                last = at
                t += 0.05
            }
        }
    }

    @Test fun standsAWhileBetweenWalks() {
        val id = ids[0]
        var still = 0
        var moving = 0
        var last = Roaming.at(id, 0.0, area, 160.0)
        var t = 0.5
        while (t < 1200) {
            val at = Roaming.at(id, t, area, 160.0)
            if (at == last) still++ else moving++
            last = at
            t += 0.5
        }
        assertTrue(still > 0 && moving > 0)
        assertTrue(still >= (still + moving) / 4, "still $still moving $moving")
    }

    // Pinned, so the iPhone and Android apps put the same pet in the same place: the time,
    // then where it is across a room 160 wide, and how far back.
    @Test fun matchesTheIPhoneApp() {
        val pinned = listOf(Triple(0.0, 113, 35), Triple(1000.0, 98, 41), Triple(1003.0, 100, 41), Triple(1234.5, 134, 34))
        for ((t, x, top) in pinned) {
            val at = Roaming.at("c-cloudlet", t, area, 160.0)
            assertEquals(x to top, Math.rint(at.x * 160).toInt() to at.top, "at $t")
        }
    }
}
