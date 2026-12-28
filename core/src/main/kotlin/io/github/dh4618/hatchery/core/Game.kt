package io.github.dh4618.hatchery.core

// The hatchery's rules. No views, no storage, no randomness it doesn't own.
//
// The game reads the task log and never writes to it. Completing a task is the only thing
// that earns anything, and nothing here can tick a task on your behalf.
//
// Each action returns the new game, or null when it is not allowed — and the button is off
// for exactly the reasons it refuses.

enum class Stage(val raw: String) {
    EGG("egg"), KID("kid"), YOUNG("young"), ADULT("adult");

    companion object {
        fun of(raw: Any?): Stage? = entries.firstOrNull { it.raw == raw }
    }
}

/** An egg or a creature: the same thing at different stages. `species` is null until the egg
 *  is opened. */
data class Entry(val id: String, val species: String? = null, val progress: Int = 0) {
    fun toJson(): JsonObject = mapOf("id" to id, "species" to species, "progress" to progress)

    companion object {
        fun read(v: Any?): Entry? {
            val o = asObject(v) ?: return null
            return Entry(o.string("id") ?: "", o.nonEmptyString("species"), o.int("progress") ?: 0)
        }
    }
}

/** The picture pinned as the app's icon. */
data class Icon(val species: String, val stage: Stage) {
    fun toJson(): JsonObject = mapOf("species" to species, "stage" to stage.raw)

    companion object {
        fun read(v: Any?): Icon? {
            val o = asObject(v) ?: return null
            val species = o.string("species") ?: return null
            val stage = Stage.of(o["stage"]) ?: return null
            return Icon(species, stage)
        }
    }
}

data class NextStage(
    val into: Stage,
    val from: Int,
    val to: Int,
    /** How far through this step, and how long the step is. */
    val done: Int,
    val need: Int,
)

/** What furnishes the room: the item in each slot, and every accessory owned. */
data class Furnishing(
    val slots: Map<String, String>,
    /** In catalogue order, not the order bought, so depth does not reshuffle. */
    val accessories: List<String>,
)

/** One row of the collection: what you own, with its stage worked out. */
data class Owned(
    val id: String,
    val species: String?,
    val progress: Int,
    val isCreature: Boolean,
    val stage: Stage,
    /** Null for an unopened egg: nobody knows yet. */
    val tier: Tier? = null,
)

/** One species in the album, with every stage you have collected a picture of. */
data class AlbumRow(val species: String, val stages: List<Stage>, val tier: Tier = Tier.COMMON)

/** Someone in the room. Opened eggs sit in the nest; hatched creatures walk. */
data class Resident(
    val id: String,
    val species: String,
    val stage: Stage,
    val walks: Boolean,
    val isActive: Boolean,
    /** From the id, so a resident keeps its spot and its gait between redraws. */
    val seed: UInt,
)

data class Stars(val earned: Int, val spent: Int, val balance: Int)

data class Game(
    /** The completed-task count when the hatchery first ran. Stars are earned above it, which
     *  is how "start from zero now" works with no backfill. */
    val baseline: Int? = null,
    val spent: Int = 0,
    val eggs: List<Entry> = emptyList(),
    val creatures: List<Entry> = emptyList(),
    /** The one on show, and the one food goes to. */
    val activeId: String? = null,
    val icon: Icon? = null,
    /** Bought items. Free ones are everyone's and never listed. */
    val owned: List<String> = emptyList(),
    /** The item in each slot, when it is not the default. */
    val room: Map<String, String> = emptyMap(),
    /** Only in saves written while growth still came from completing tasks; its presence is
     *  how `migrated` tells an old save from a new one. */
    val activeFrom: Int? = null,
    /** The daily limit's ledger (DailyStars.kt): stars owed, by the day they start being taken
     *  off the limit, and how many stars those debts stood in for. Written only once there is
     *  something in them, so a save that never owed a star is written as before. */
    val debts: Map<DateKey, Int> = emptyMap(),
    val forgiven: Int = 0,
    /** The daily quest (Quest.kt): the day it began for this save, the rewards collected by
     *  day (milestones, in order), and the days whose all-done bonus was collected. Each
     *  written only once there is something in it. */
    val questFrom: DateKey? = null,
    val claims: Map<DateKey, List<Int>> = emptyMap(),
    val bonus: List<DateKey> = emptyList(),
    /** The hidden achievements whose egg has arrived (Achievements.kt). Any string is kept: an
     *  achievement from a later version is still one already paid. */
    val gifts: List<String> = emptyList(),
    /** The day this account's achievable goals became missions (Missions.kt): set by the
     *  one-off conversion, so it runs once per account, whichever phone gets there first. */
    val missionsFrom: DateKey? = null,
    /** The mission chests collected (MissionExtras.kt): what each mission's paid, by its id.
     *  Kept as paid, so deleting a mission's tasks afterwards doesn't change it. */
    val missionChests: Map<String, Int> = emptyMap(),
    /** Which room each hatched pet lives in, by its id (Scenes in Items.kt). A pet not listed
     *  lives in the living room. Written only once a pet lives elsewhere. */
    val homes: Map<String, String> = emptyMap(),
) {
    /** Written in the shape it is read in, so a save round-trips exactly. */
    fun toJson(): JsonObject = buildMap {
        put("baseline", baseline)
        put("spent", spent)
        put("eggs", eggs.map { it.toJson() })
        put("creatures", creatures.map { it.toJson() })
        put("activeId", activeId)
        put("icon", icon?.toJson())
        put("owned", owned)
        put("room", room)
        activeFrom?.let { put("activeFrom", it) }
        if (debts.isNotEmpty()) put("debts", debts)
        if (forgiven > 0) put("forgiven", forgiven)
        questFrom?.let { put("questFrom", it) }
        if (claims.isNotEmpty()) put("claims", claims)
        if (bonus.isNotEmpty()) put("bonus", bonus)
        if (gifts.isNotEmpty()) put("gifts", gifts)
        missionsFrom?.let { put("missionsFrom", it) }
        if (missionChests.isNotEmpty()) put("missionChests", missionChests)
        if (homes.isNotEmpty()) put("homes", homes)
    }

    // ---- stars ----

    /** Derived, never banked: anything recomputable from the log is not state. `total` is what
     *  ticks from before the quest earned (`DailyStars.counted`), above the baseline; the
     *  quest's collected rewards are added to it (`questStars`). `forgiven` is what was let off
     *  when an untick had no star to take back (`settlingDebt`). */
    fun stars(total: Int): Stars {
        val earned = maxOf(0, total - (baseline ?: total)) + questStars
        return Stars(earned, spent, maxOf(0, earned - spent + forgiven))
    }

    val activeEntry: Entry?
        get() {
            val id = activeId ?: return null
            return creatures.firstOrNull { it.id == id } ?: eggs.firstOrNull { it.id == id }
        }

    /** How many spaces are left on the egg shelf. */
    val eggsLeft: Int get() = maxOf(0, MAX_EGGS - eggs.size)

    // ---- actions ----

    /** Only while there is a new pet for the egg to hold (Rarity.kt). */
    fun buyingEgg(total: Int, id: String, tiers: Map<String, String> = Sprites.tiers, from: Map<String, String> = Sprites.from): Game? {
        if (eggs.size >= MAX_EGGS || eggsWaiting(tiers, from) <= 0 || stars(total).balance < EGG_PRICE) return null
        return copy(spent = spent + EGG_PRICE, eggs = eggs + Entry(id))
    }

    /** Rolled once and written down: `pick` is the roll, and the species is stored, never
     *  re-derived. A pet you don't have, weighted by tier (Rarity.kt). */
    fun openingEgg(id: String, pick: Int, tiers: Map<String, String> = Sprites.tiers, from: Map<String, String> = Sprites.from): Game? {
        val i = eggs.indexOfFirst { it.id == id }
        if (i < 0 || eggs[i].species != null) return null
        val species = rolled(pick, tiers, from)
        // The starter's box, a new hatchery's first, holds an egg one star from hatching.
        val first = STARTER_GIFT in gifts && creatures.isEmpty() && eggs.all { it.species == null }
        val progress = if (first) stageAt(Tier.of(species, tiers), species)[1] - 1 else eggs[i].progress
        return copy(eggs = eggs.mapIndexed { j, e -> if (j == i) e.copy(species = species, progress = progress) else e })
    }

    /** Put one on show. Anything you own that has a species can be; an unopened egg cannot,
     *  because there is nothing to show yet. */
    fun selecting(id: String): Game? {
        val target = eggs.firstOrNull { it.id == id } ?: creatures.firstOrNull { it.id == id }
        if (target?.species == null) return null
        return copy(activeId = id)
    }

    /** Feed the one on show (or `id`): one star, one step of growth. The only way anything
     *  grows. */
    fun feeding(total: Int, id: String? = null, tiers: Map<String, String> = Sprites.tiers, home: String? = null): Game? {
        val target = id?.takeIf { it.isNotEmpty() } ?: activeId ?: return null
        val entry = creatures.firstOrNull { it.id == target } ?: eggs.firstOrNull { it.id == target }
        if (entry?.species == null || isFullyGrown(entry.progress, Tier.of(entry.species, tiers), entry.species) ||
            stars(total).balance < FEED_COST) return null
        // An egg this meal hatches needs a room with space to live in: the one asked for, or
        // the first with space. With none, it can't hatch until a room is bought or freed.
        val hatching = hatchesWhenFed(target, tiers)
        val livesIn = if (hatching) (home?.takeIf { hasSpace(it) } ?: if (home == null) scenesWithSpace.firstOrNull()?.id else null) ?: return null
            else null
        val grow = { e: Entry -> if (e.id == target) e.copy(progress = e.progress + 1) else e }
        val fed = copy(spent = spent + FEED_COST, eggs = eggs.map(grow), creatures = creatures.map(grow)).settled(tiers)
        return if (livesIn == null || livesIn == Scenes.LIVING_ROOM) fed else fed.copy(homes = fed.homes + (target to livesIn))
    }

    /** Whether one more meal hatches it: an opened egg one step short of its first stage. */
    fun hatchesWhenFed(id: String? = null, tiers: Map<String, String> = Sprites.tiers): Boolean {
        val target = id ?: activeId ?: return false
        val egg = eggs.firstOrNull { it.id == target } ?: return false
        val species = egg.species ?: return false
        return egg.progress + 1 >= stageAt(Tier.of(species, tiers), species)[1]
    }

    // ---- rooms ----

    /** The living room is everyone's; the others are bought (Scenes in Items.kt). */
    fun ownsScene(id: String): Boolean = id == Scenes.LIVING_ROOM || (Scenes.scene(id) != null && id in owned)

    /** The rooms you have, in the store's order. */
    val scenes: List<RoomScene> get() = Scenes.all.filter { ownsScene(it.id) }

    /** Where a pet lives: the room it was sent to, or the living room — always for an egg, in
     *  the nest, and for a pet whose room is not yours. */
    fun homeOf(id: String): String =
        homes[id]?.takeIf { ownsScene(it) && creatures.any { c -> c.id == id } } ?: Scenes.LIVING_ROOM

    /** The hatched pets living in a room. */
    fun livingIn(scene: String): List<Entry> = creatures.filter { homeOf(it.id) == scene }

    fun hasSpace(scene: String): Boolean = ownsScene(scene) && livingIn(scene).size < Scenes.CAPACITY

    val scenesWithSpace: List<RoomScene> get() = scenes.filter { hasSpace(it.id) }

    /** Who is out on the floor on one visit. A room never takes more than it has space for,
     *  but a hatchery from before rooms, or two joined, can have more in the living room: then
     *  they take turns, the pet on show always among them. The rest are waiting for a room. */
    fun showing(scene: String, visit: UInt): List<Entry> {
        val all = livingIn(scene)
        if (all.size <= Scenes.CAPACITY) return all
        val shown = all.filter { it.id == activeId }
        val others = all.filter { it.id != activeId }.sortedWith(compareBy<Entry> { Seeds.fromId("${it.id}#$visit") }.thenBy { it.id })
        return shown + others.take(Scenes.CAPACITY - shown.size)
    }

    /** Buy a room. Null when it does not exist, is free, is already yours, or costs more than
     *  you have. */
    fun buyingScene(id: String, total: Int): Game? {
        val scene = Scenes.scene(id) ?: return null
        if (scene.price <= 0 || id in owned || stars(total).balance < scene.price) return null
        return copy(spent = spent + scene.price, owned = owned + id)
    }

    /** Send a hatched pet to live in another room with space. */
    fun moving(id: String, to: String): Game? {
        if (creatures.none { it.id == id } || homeOf(id) == to || !hasSpace(to)) return null
        return copy(homes = if (to == Scenes.LIVING_ROOM) homes - id else homes + (id to to))
    }

    /** A pet moved to another room by `rehoming`. */
    data class Move(val id: String, val to: String)

    /** Pets beyond a room's space moved to rooms with space, in the store's order. The pet on
     *  show stays where it is, and the last to arrive go first. A hatchery from before rooms,
     *  or two joined, can have more than fit in the living room; once another room has space,
     *  they move there. Null when nobody needs to move or there is nowhere to go. */
    fun rehoming(): Pair<Game, List<Move>>? {
        var game = this
        val moves = ArrayList<Move>()
        for (scene in scenes) {
            val living = game.livingIn(scene.id)
            val extra = living.size - Scenes.CAPACITY
            if (extra <= 0) continue
            for (who in living.filter { it.id != activeId }.reversed().take(extra)) {
                val to = game.scenesWithSpace.firstOrNull { it.id != scene.id } ?: break
                game = game.moving(who.id, to.id) ?: break
                moves += Move(who.id, to.id)
            }
        }
        return if (moves.isEmpty()) null else game to moves
    }

    /** An egg that reaches its first threshold — its tier's — becomes a creature, keeping its
     *  id and so its place on show. Unchanged when there is nothing to do. */
    fun settled(tiers: Map<String, String> = Sprites.tiers): Game {
        val hatches = { e: Entry -> e.species != null && e.progress >= stageAt(Tier.of(e.species, tiers), e.species)[1] }
        val hatched = eggs.filter(hatches)
        if (hatched.isEmpty()) return this
        return copy(eggs = eggs.filterNot(hatches), creatures = creatures + hatched)
    }

    /** One-time, for saves written while growth came from completing tasks: what the old
     *  rules had accrued is banked as progress. Unchanged for every other save. */
    fun migrated(total: Int): Game {
        val from = activeFrom ?: return this
        val gained = if (activeId != null) maxOf(0, total - from) else 0
        val grow = { e: Entry -> if (e.id == activeId) e.copy(progress = e.progress + gained) else e }
        return copy(eggs = eggs.map(grow), creatures = creatures.map(grow), activeFrom = null).settled()
    }

    // ---- what you own ----

    /** Everything, most advanced first; ties keep creatures before eggs, each in the order
     *  you got them. */
    val collection: List<Owned> get() = collection(Sprites.tiers)

    fun collection(tiers: Map<String, String>): List<Owned> {
        val rows = creatures.map { Owned(it.id, it.species, it.progress, true, Stage.EGG) } +
            eggs.map { Owned(it.id, it.species, it.progress, false, Stage.EGG) }
        return rows
            .map {
                val tier = if (it.species != null) Tier.of(it.species, tiers) else null
                it.copy(tier = tier, stage = if (tier != null) stage(it.progress, tier, it.species) else Stage.EGG)
            }
            .stableSorted { a, b -> a.progress > b.progress }
    }

    /** Which species you can put a name to: one of them is fully grown. The name is the payoff
     *  for raising it, so until then — egg, kid, young adult — the app shows ???. */
    val knownSpecies: Set<String>
        get() = collection.mapNotNull { if (it.stage == Stage.ADULT) it.species else null }.toSet()

    /** Every picture collected, by species in sprite order, stages in growth order. Progress
     *  only goes up, so the stages a creature has been through are implied by where it is. */
    val album: List<AlbumRow>
        get() {
            val reached = HashMap<String, Int>()
            for (row in collection) {
                val species = row.species ?: continue
                reached[species] = maxOf(reached[species] ?: 0, row.stage.ordinal)
            }
            return Sprites.speciesIds.mapNotNull { species ->
                reached[species]?.let { AlbumRow(species, Stage.entries.subList(0, it + 1).toList(), Tier.of(species)) }
            }
        }

    fun hasPicture(species: String, stage: Stage): Boolean =
        album.any { it.species == species && stage in it.stages }

    fun pinning(species: String, stage: Stage): Game? =
        if (hasPicture(species, stage)) copy(icon = Icon(species, stage)) else null

    fun unpinned(): Game = copy(icon = null)

    fun isPinned(species: String, stage: Stage): Boolean = icon?.species == species && icon.stage == stage

    /** What the app draws as its face: the pinned picture, or null for the generic egg.
     *  Checked against the album rather than trusted. */
    val face: Icon?
        get() {
            val icon = icon ?: return null
            return if (hasPicture(icon.species, icon.stage)) icon else null
        }

    // ---- the room ----

    /** Free items need no buying; everything else is in `owned` or it is not yours. */
    fun isOwned(itemId: String): Boolean {
        val item = Catalogue.item(itemId) ?: return false
        return item.price == 0 || itemId in owned
    }

    /** One item per slot, plus every accessory owned. A slot never chosen — or naming
     *  something not owned, from another slot, or no longer in the catalogue — falls back to
     *  its free default, so the room always draws. */
    val furnishing: Furnishing
        get() {
            val slots = LinkedHashMap<String, String>()
            for (slot in Catalogue.slots) {
                val chosen = Catalogue.item(room[slot])
                if (chosen != null && chosen.slot == slot && isOwned(chosen.id)) {
                    slots[slot] = chosen.id
                } else {
                    Catalogue.defaultItem(slot)?.let { slots[slot] = it.id }
                }
            }
            return Furnishing(slots, Catalogue.accessories.filter { it.id in owned }.map { it.id })
        }

    /** Buy a piece of furniture; a slot item goes into its slot by the same act. Null when it
     *  does not exist, is free, is already yours, or is more than you have. */
    fun buyingItem(itemId: String, total: Int): Game? {
        val item = Catalogue.item(itemId) ?: return null
        if (item.price <= 0 || itemId in owned || stars(total).balance < item.price) return null
        return copy(
            spent = spent + item.price,
            owned = owned + itemId,
            room = if (item.isAccessory) room else room + (item.slot to itemId),
        )
    }

    /** Put an owned item in its slot. Null for an accessory, something not owned, or what is
     *  already there. */
    fun equipping(itemId: String): Game? {
        val item = Catalogue.item(itemId) ?: return null
        if (item.isAccessory || !isOwned(itemId) || furnishing.slots[item.slot] == itemId) return null
        return copy(room = room + (item.slot to itemId))
    }

    /** Who is in the room: everything opened, eggs in the nest and creatures walking.
     *  Unopened eggs stay out — you don't know what is in them yet. */
    val residents: List<Resident>
        get() = collection.mapNotNull { row ->
            val species = row.species ?: return@mapNotNull null
            Resident(row.id, species, row.stage, row.isCreature, activeId == row.id, Seeds.fromId(row.id))
        }

    companion object {
        // TESTING VALUE. The real price is 10 stars, so the first egg is something you work
        // towards. Turned down so the whole loop can be walked in a handful of taps.
        const val EGG_PRICE = 1
        /** How many eggs you can hold at once, opened or not. Hatching frees a space. */
        const val MAX_EGGS = 3
        // TESTING VALUE. The real pacing is [5, 10, 15]: to hatch, to young adult, to adult.
        val stageSteps = listOf(1, 1, 1)
        /** Where each stage begins: a running total of the steps. */
        val stageAt: List<Int> = stageSteps.runningFold(0) { a, b -> a + b }
        /** What one meal costs. A star buys a step of growth. */
        const val FEED_COST = 1
        /** How many stars a day can earn, at most (DailyStars.kt). */
        const val DAILY_STARS = 5
        /** How many adults it takes before a Rare pet can come out of an egg (Rarity.kt). */
        const val RARE_AFTER_ADULTS = 2

        /** The first pet of every new account, from before its egg came in a blind box: still
         *  hatches on a single star whatever its tier's pacing. */
        const val STARTER = "dumpling"
        /** The starter egg, as written down in `gifts` so it is given only once: every new
         *  account's first blind box, for the first task added (Achievements.kt). Rare pets
         *  being locked until others are adults, it always holds a Common one; and it hatches
         *  on a single star (`openingEgg`), so the first thing a new account learns, a box, an
         *  egg and a task's star hatching it, happens at once. */
        const val STARTER_GIFT = "starter"

        // By tier: a Rare pet takes more meals to reach each stage.

        /** Where each stage begins for a pet of this tier: the tier's own steps, except the
         *  starter's egg, which always hatches on its first meal. */
        fun stageAt(tier: Tier, species: String? = null): List<Int> =
            (if (species == STARTER) listOf(1) + tier.steps.drop(1) else tier.steps).runningFold(0) { a, b -> a + b }

        fun stage(progress: Int, tier: Tier = Tier.COMMON, species: String? = null): Stage {
            val stageAt = stageAt(tier, species)
            var i = 0
            while (i + 1 < stageAt.size && progress >= stageAt[i + 1]) i += 1
            return Stage.entries[i]
        }

        fun isFullyGrown(progress: Int, tier: Tier = Tier.COMMON, species: String? = null): Boolean =
            progress >= stageAt(tier, species).last()

        /** What the next stage costs and how far along this one is; null once grown. */
        fun nextStage(progress: Int, tier: Tier = Tier.COMMON, species: String? = null): NextStage? {
            val stageAt = stageAt(tier, species)
            for (i in 0 until stageAt.size - 1) {
                if (progress < stageAt[i + 1]) {
                    return NextStage(Stage.entries[i + 1], stageAt[i], stageAt[i + 1], progress - stageAt[i], stageAt[i + 1] - stageAt[i])
                }
            }
            return null
        }

        /** Reading a save is normalising it: a field of the wrong shape takes its default, an
         *  id in `owned` that is not in the catalogue is kept (art can leave a release and come
         *  back), and a slot naming something that is not a string is dropped. */
        fun read(v: Any?): Game? {
            val o = asObject(v) ?: return null
            return Game(
                baseline = o.int("baseline"),
                spent = o.int("spent") ?: 0,
                eggs = o.lossy("eggs", Entry::read) ?: emptyList(),
                creatures = o.lossy("creatures", Entry::read) ?: emptyList(),
                activeId = o.nonEmptyString("activeId"),
                icon = Icon.read(o["icon"]),
                owned = o.lossy("owned") { it as? String } ?: emptyList(),
                room = asObject(o["room"])?.let { r -> r.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap() } ?: emptyMap(),
                activeFrom = o.int("activeFrom"),
                debts = asObject(o["debts"])
                    ?.mapNotNull { (d, n) -> wholeNumber(n)?.takeIf { it > 0 && DATE_KEY.matches(d) }?.let { d to it } }
                    ?.toMap() ?: emptyMap(),
                forgiven = maxOf(0, o.int("forgiven") ?: 0),
                questFrom = o.nonEmptyString("questFrom")?.takeIf { DATE_KEY.matches(it) },
                claims = asObject(o["claims"])?.mapNotNull { (d, v) ->
                    val ats = (v as? List<*>).orEmpty().mapNotNull { wholeNumber(it) }
                    val kept = Quest.milestones.map { it.at }.filter { it in ats }
                    if (DATE_KEY.matches(d) && kept.isNotEmpty()) d to kept else null
                }?.toMap() ?: emptyMap(),
                gifts = (o["gifts"] as? List<*>).orEmpty().mapNotNull { (it as? String)?.takeIf { g -> g.isNotEmpty() } }.distinct(),
                bonus = (o["bonus"] as? List<*>).orEmpty().mapNotNull { (it as? String)?.takeIf { d -> DATE_KEY.matches(d) } }
                    .distinct().sorted(),
                missionsFrom = o.nonEmptyString("missionsFrom")?.takeIf { DATE_KEY.matches(it) },
                missionChests = asObject(o["missionChests"])
                    ?.mapNotNull { (id, n) -> wholeNumber(n)?.takeIf { id.isNotEmpty() && it in 1..Missions.CHEST_MAX }?.let { id to it } }
                    ?.toMap() ?: emptyMap(),
                homes = asObject(o["homes"])
                    ?.mapNotNull { (id, v) -> (v as? String)?.takeIf { id.isNotEmpty() && it.isNotEmpty() }?.let { id to it } }
                    ?.toMap() ?: emptyMap(),
            )
        }
    }
}
