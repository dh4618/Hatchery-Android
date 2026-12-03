package io.github.dh4618.hatchery.core

// When a pet sleeps, as the web app's game.js and the iOS app's Sleep.swift have it.
//
// With "Pets can sleep" on, a pet sleeps through its sleeping hours: a daytime pet from 21:00 to
// 7:00, a nocturnal one (the art says which: Sprites.nocturnal) from 9:00 to 17:00, by the
// phone's clock. Asleep, it shows its blink frame, keeps still, wears a zzz, and a tap does
// nothing. An egg never sleeps: it has no eyes to close.

object Sleep {
    /** [from, until), by the hour, wrapping past midnight. */
    val DAY = 21 to 7
    val NOCTURNAL = 9 to 17

    fun isAsleep(species: String?, stage: Stage, hour: Int, nocturnal: List<String> = Sprites.nocturnal): Boolean {
        if (species == null || stage == Stage.EGG) return false
        val (from, until) = if (species in nocturnal) NOCTURNAL else DAY
        return if (from < until) hour in from until until else hour >= from || hour < until
    }
}
