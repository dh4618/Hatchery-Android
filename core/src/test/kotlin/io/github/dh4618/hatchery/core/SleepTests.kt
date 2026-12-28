package io.github.dh4618.hatchery.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SleepTests {
    @Test
    fun daytimePetsSleepAtNight() {
        for (h in listOf(21, 0, 6)) assertTrue(Sleep.isAsleep("dumpling", Stage.KID, h), "$h")
        for (h in listOf(7, 12, 20)) assertFalse(Sleep.isAsleep("dumpling", Stage.KID, h), "$h")
    }

    @Test
    fun nocturnalPetsSleepByDay() {
        assertEquals(listOf("moonmoth", "starling", "wobbly", "lotl", "lumi", "lune", "ringo", "mocha"), Sprites.nocturnal)
        for (h in listOf(9, 16)) assertTrue(Sleep.isAsleep("moonmoth", Stage.ADULT, h), "$h")
        for (h in listOf(8, 17, 23)) assertFalse(Sleep.isAsleep("moonmoth", Stage.ADULT, h), "$h")
    }

    @Test
    fun eggsNeverSleep() {
        assertFalse(Sleep.isAsleep("dumpling", Stage.EGG, 23))
        assertFalse(Sleep.isAsleep(null, Stage.ADULT, 23))
    }
}
