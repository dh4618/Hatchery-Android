package io.github.dh4618.hatchery.core

// Rarity, as the web app's game.js and the iOS app's Rarity.swift have it.
//
// Every pet is Common, Rare or Legendary — set beside its drawings, in the iOS repository's
// art/creatures/animations.json, and generated into `Sprites.tiers`. A pet with none is
// Common. Rarer pets are earned rather than lucky:
//
//   - an egg only ever holds a pet you don't have yet, so there are no repeats;
//   - Rare pets can only come out of an egg once `Game.RARE_AFTER_ADULTS` pets are adults,
//     and Legendary ones once a Rare (or rarer) one is;
//   - within what is unlocked, each pet is weighted on its own — `Tier.weight` — so commons
//     usually come first, and adding pets to a tier never makes each one more likely;
//   - rarer pets take more meals to grow (`Tier.steps`).
//
// `tiers` is species → tier name, the art's unless a test says otherwise.

enum class Tier(val raw: String, val weight: Int, val steps: List<Int>) {
    // TESTING VALUES for the steps, like Game.stageSteps: one meal a stage for every tier.
    // The real pacing: common [5, 10, 15], rare [8, 15, 22], legendary [10, 20, 30].
    COMMON("common", 6, Game.stageSteps),
    RARE("rare", 3, listOf(1, 1, 1)),
    LEGENDARY("legendary", 1, listOf(1, 1, 1));

    /** Where each stage begins for this tier. */
    val stageAt: List<Int> get() = steps.runningFold(0) { a, b -> a + b }

    /** How many sparkles its badge has: one, two or three. */
    val sparkles: Int get() = ordinal + 1

    companion object {
        fun named(raw: String?): Tier? = entries.firstOrNull { it.raw == raw }

        /** A species' tier; Common when it has none, or one this version doesn't know. */
        fun of(species: String?, tiers: Map<String, String>): Tier =
            species?.let { tiers[it] }?.let { named(it) } ?: COMMON

        fun of(species: String?): Tier = of(species, Sprites.tiers)
    }
}

/** What can come out of an egg. */
data class Unlocks(val common: Boolean, val rare: Boolean, val legendary: Boolean, val adults: Int) {
    fun has(tier: Tier): Boolean = when (tier) {
        Tier.COMMON -> common
        Tier.RARE -> rare
        Tier.LEGENDARY -> legendary
    }
}

/** Why no egg can be bought for a new pet, for the store to say what comes next. */
sealed class EggBlock(val reason: String) {
    /** The eggs you have already hold every pet you can find. */
    data object Held : EggBlock("held")
    /** Rare pets wait on `need` more adults. */
    data class Rare(val need: Int) : EggBlock("rare")
    /** Legendary pets wait on a Rare adult. */
    data object Legendary : EggBlock("legendary")
    /** There is nothing left to find. */
    data object All : EggBlock("all")
}

private val Game.hadSpecies: Set<String> get() = (eggs + creatures).mapNotNull { it.species }.toSet()

/** Common always; Rare once `RARE_AFTER_ADULTS` pets are adults; Legendary once a Rare or
 *  rarer one is. Adults stay adults, so nothing locks again. */
fun Game.unlocks(tiers: Map<String, String> = Sprites.tiers): Unlocks {
    val adults = collection(tiers).filter { it.species != null && it.stage == Stage.ADULT }
    return Unlocks(true, adults.size >= Game.RARE_AFTER_ADULTS, adults.any { it.tier != Tier.COMMON }, adults.size)
}

/** The pets an egg could hold: unlocked, and not one you have, counting opened eggs. */
/** Only the store's pets: one that comes from a hidden achievement (Achievements.kt) never
 *  comes out of an egg you buy, and nor does one archived — found no more, though one already
 *  had stays. */
fun storePets(from: Map<String, String> = Sprites.from, archived: List<String> = Sprites.archived): List<String> =
    Sprites.speciesIds.filter { from[it] == null && it !in archived }

fun Game.eggPool(tiers: Map<String, String> = Sprites.tiers, from: Map<String, String> = Sprites.from): List<String> {
    val had = hadSpecies
    val open = unlocks(tiers)
    return storePets(from).filter { it !in had && open.has(Tier.of(it, tiers)) }
}

/** How many more eggs there are new pets for: the pool, less the unopened eggs already
 *  waiting for one. An egg is only sold while this is above zero. */
fun Game.eggsWaiting(tiers: Map<String, String> = Sprites.tiers, from: Map<String, String> = Sprites.from): Int =
    eggPool(tiers, from).size - eggs.count { it.species == null }

/** Null when an egg can be bought for a new pet; otherwise why not. */
fun Game.eggBlock(tiers: Map<String, String> = Sprites.tiers, from: Map<String, String> = Sprites.from): EggBlock? {
    if (eggsWaiting(tiers, from) > 0) return null
    if (eggPool(tiers, from).isNotEmpty()) return EggBlock.Held
    val had = hadSpecies
    val missing = storePets(from).filter { it !in had }.map { Tier.of(it, tiers) }
    val open = unlocks(tiers)
    if (!open.rare && Tier.RARE in missing) return EggBlock.Rare(Game.RARE_AFTER_ADULTS - open.adults)
    if (!open.legendary && Tier.LEGENDARY in missing) return EggBlock.Legendary
    return EggBlock.All
}

/** Which pet a roll opens: from the pool, each weighted by its tier. An egg bought before
 *  rarity — more eggs waiting than new pets — still opens: into any pet you don't have, or,
 *  with nothing new left at all, any pet. */
internal fun Game.rolled(pick: Int, tiers: Map<String, String>, from: Map<String, String>): String {
    val had = hadSpecies
    val store = storePets(from).ifEmpty { Sprites.speciesIds }
    val pool = eggPool(tiers, from).ifEmpty { store.filter { it !in had } }.ifEmpty { store }
    val weights = pool.map { Tier.of(it, tiers).weight }
    var r = Math.abs(pick.toLong()) % weights.sum()
    var i = 0
    while (r >= weights[i]) { r -= weights[i]; i += 1 }
    return pool[i]
}
