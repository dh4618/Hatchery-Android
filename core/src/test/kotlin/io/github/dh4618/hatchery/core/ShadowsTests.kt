package io.github.dh4618.hatchery.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Shadows on the room's floor (Shadows.kt): the iOS app's ShadowsTests.swift, case for case.

class ShadowsTests {
    @Test fun aPetsShadowIsMostOfItsWidthAtItsFeet() {
        assertEquals(FloorShadow(17, 0, 1.0), Shadows.pet(20, false))
        assertEquals(listOf(13, 17, 13), Shadows.pet(20, false).rows)
    }

    @Test fun aFloatersIsNarrowerFainterAndLower() {
        val s = Shadows.pet(22, true)
        assertTrue(s.width == 13 && s.drop == 3 && s.strength < 1)
    }

    @Test fun aSmallPetStillGetsAnOval() {
        assertEquals(Shadows.MIN_WIDTH, Shadows.pet(8, false).width)
        assertEquals(Shadows.MIN_WIDTH, Shadows.pet(8, true).width)
    }

    @Test fun furnitureOnTheFloorHasOneAndTheRugDoesNot() {
        val nest = Catalogue.item("nest-woven")!!
        val (shadow, feet) = assertNotNull(Shadows.item(nest))
        assertTrue(shadow.width == nest.width - 4 && feet == 51 + 15 - 1)
        assertNotNull(Shadows.item(Catalogue.item("cushion")!!))
        assertNull(Shadows.item(Catalogue.item("carpet-round")!!))
        assertNull(Shadows.item(Catalogue.item("wall-plaster")!!))
    }
}
