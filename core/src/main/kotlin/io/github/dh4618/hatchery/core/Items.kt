package io.github.dh4618.hatchery.core

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sqrt

// What can be in the room, what each thing costs, and where each thing goes.
//
// The catalogue and nothing else: no art, no views, no save. Adding to the room should be a
// data change — an entry here, an image in the drawables, a name in the strings.

object Room {
    /** The canvas the room art was drawn on, in base pixels. */
    const val BASE_WIDTH = 128
    const val BASE_HEIGHT = 72
    const val TILE_WIDTH = 32
    const val FLOOR_TOP_Y = 46
    /** How big a creature is, and so the unit the floor is measured in. */
    const val SPRITE = 24
    /** The two depths pets stand at: the top of the sprite's box. */
    const val BACK_LANE = 33
    const val FRONT_LANE = 44

    /** How far a pet's walk sways it sideways, as a percent of its own width. */
    const val WALK_SWAY_MIN = 8
    const val WALK_SWAY_MAX = 16
    /** How far from its spot a pet can be drawn: half itself plus its widest sway. */
    val reach: Double = SPRITE.toDouble() / 2 + ceil(SPRITE * WALK_SWAY_MAX / 100.0)
}

/** Back to front. One table, because "what is in front of what" is a fact about the room
 *  rather than about whichever view draws a piece. */
object Layer {
    /** A rug, a cushion: flat on the floor, everything walks over it. */
    const val FLOOR = 1
    /** The outside of a thing you can sit in... */
    const val FURNITURE_BACK = 2
    /** ...whatever is sitting in it, plus one per egg... */
    const val NESTED = 3
    /** ...and its near rim, drawn over everything it holds. */
    const val FURNITURE_FRONT = 7
    /** Pets, plus how far down the room each stands. */
    const val PETS = 8

    val all = listOf(FLOOR, FURNITURE_BACK, NESTED, FURNITURE_FRONT, PETS)
}

data class ItemPiece(
    /** The image's name. */
    val art: String,
    val w: Int,
    val h: Int,
    val y: Int,
    val layer: Int,
    /** Drawn only while something sits in the item: an empty nest shows its back half. */
    val overNested: Boolean = false,
)

data class ItemShadow(val art: String, val w: Int, val h: Int, val y: Int)

/** Where an egg sits in a nest: base pixels from the nest's centre and its seat line. */
data class ClutchSpot(val dx: Int, val dy: Int)

data class Item(
    val id: String,
    /** "wallpaper", "nest", "carpet" — or "accessory", which is not a slot: you own any number
     *  of them, each in its own fixed spot. */
    val slot: String,
    /** 0 means it is the slot's default and nobody buys it. */
    val price: Int,
    /** Where its centre sits, as a share of the room's width. */
    val at: Double? = null,
    val pieces: List<ItemPiece> = emptyList(),
    /** Where a pet stands when it is using the thing. */
    val seatY: Int? = null,
    /** Where eggs sit, for each number of them, back to front. */
    val clutch: List<List<ClutchSpot>> = emptyList(),
    /** You cannot stand in it, so pets keep off it. */
    val solid: Boolean = false,
    /** Takes the colour theme: a plain wall has a tile per theme. */
    val themed: Boolean = false,
    val shadow: ItemShadow? = null,
    /** The room it belongs in, and the only one it shows in. */
    val scene: String = Scenes.LIVING_ROOM,
) {
    val isAccessory: Boolean get() = slot == "accessory"
    /** The widest piece, which is how much floor it covers. */
    val width: Int get() = pieces.maxOfOrNull { it.w } ?: 0
}

/** A place pets live. The living room has the nest, and its wall and floor come from the
 *  wallpaper slot; every other room is bought in the store and has its own fixed scene, a
 *  128-wide wall over a floor, each drawn again for night. */
data class RoomScene(
    val id: String,
    /** 0 for the living room, which everyone has. */
    val price: Int,
    /** The wall and floor pictures' names, without "_night"; null for the living room. */
    val wall: String? = null,
    val floor: String? = null,
) {
    val isLivingRoom: Boolean get() = id == Scenes.LIVING_ROOM
    fun wallArt(night: Boolean): String? = wall?.let { if (night) "${it}_night" else it }
    fun floorArt(night: Boolean): String? = floor?.let { if (night) "${it}_night" else it }
}

object Scenes {
    const val LIVING_ROOM = "room"
    /** How many hatched pets a room has space for. Eggs sit in the living room's nest and
     *  take none. */
    const val CAPACITY = 4
    /** The scene art's size, in base pixels: the wall's height is the floor's top. */
    const val WALL_HEIGHT = 46
    const val FLOOR_HEIGHT = 26

    // TESTING VALUES, like the egg's price: a room should be something you save up for.
    val all: List<RoomScene> = listOf(
        RoomScene(LIVING_ROOM, 0),
        RoomScene("garden", 3, "garden_wall", "garden_floor"),
        RoomScene("attic", 3, "attic_wall", "attic_floor"),
        RoomScene("kitchen", 3, "kitchen_wall", "kitchen_floor"),
    )

    fun scene(id: String?): RoomScene? = all.firstOrNull { it.id == id }
}

object Catalogue {
    val slots = listOf("wallpaper", "nest", "carpet")

    val items: List<Item> = listOf(
        Item(id = "wall-plaster", slot = "wallpaper", price = 0, themed = true),
        Item(
            id = "nest-woven", slot = "nest", price = 0, at = 0.25,
            pieces = listOf(
                ItemPiece("nest_back", 38, 15, 51, Layer.FURNITURE_BACK),
                ItemPiece("nest_front", 38, 15, 51, Layer.FURNITURE_FRONT, overNested = true),
            ),
            seatY = 37,
            // The opening in the near rim is 22 base pixels across and an egg is 12, so two
            // just fit and three overlap. Back to front, the order they are drawn in.
            clutch = listOf(
                listOf(ClutchSpot(0, 0)),
                listOf(ClutchSpot(-6, 1), ClutchSpot(6, 1)),
                listOf(ClutchSpot(-7, 0), ClutchSpot(7, 0), ClutchSpot(0, 3)),
            ),
            solid = true,
        ),
        Item(
            id = "carpet-round", slot = "carpet", price = 0, at = 0.70,
            pieces = listOf(ItemPiece("carpet", 48, 14, 55, Layer.FLOOR)),
            seatY = 41,
            shadow = ItemShadow("shadow", 14, 3, 63),
        ),
        // TESTING VALUE, like EGG_PRICE and STAGE_STEPS in Game. What furniture should cost
        // is a decision for when there is a catalogue of it.
        Item(
            id = "cushion", slot = "accessory", price = 3, at = 0.52,
            pieces = listOf(ItemPiece("cushion", 16, 9, 46, Layer.FLOOR)),
        ),
        // One for each room you can buy, in its own room only. TESTING VALUES, like the cushion's.
        Item(
            id = "planter-tulips", slot = "accessory", price = 3, at = 0.925, scene = "garden",
            pieces = listOf(ItemPiece("planter_tulips", 18, 16, 36, Layer.FURNITURE_BACK)),
        ),
        Item(
            id = "rocking-horse", slot = "accessory", price = 3, at = 0.46, scene = "attic",
            pieces = listOf(ItemPiece("rocking_horse", 20, 22, 30, Layer.FURNITURE_BACK)),
        ),
        Item(
            id = "kitchen-shelf", slot = "accessory", price = 3, at = 0.83, scene = "kitchen",
            pieces = listOf(ItemPiece("kitchen_shelf", 24, 24, 12, Layer.FURNITURE_BACK)),
        ),
    )

    fun item(id: String?): Item? = items.firstOrNull { it.id == id }
    fun itemsIn(slot: String): List<Item> = items.filter { it.slot == slot }
    fun defaultItem(slot: String): Item? = itemsIn(slot).firstOrNull { it.price == 0 }
    val accessories: List<Item> get() = itemsIn("accessory")
    /** What the store has rows for: everything with a price. The egg is not in here. */
    val forSale: List<Item> get() = items.filter { it.price > 0 }
}

// ---- where a pet stands ----
//
// Every hatched pet has the run of the play area — the floor that is not the nest's end of the
// room, the carpet included — spread as far from each other as that floor allows. No pet is
// tied to a piece of furniture, so choosing one moves nobody. Everything takes the room's real
// width in base pixels.
//
// `fixed` below is a spot already taken, which the others spread around. The apps pass none now
// that nobody sits on the carpet; the rule stays as the web prototype has it, which the parity
// cases hold it to.

data class Span(val lo: Double, val hi: Double)

object Placement {
    enum class Lane(val raw: String) { BACK("back"), FRONT("front") }

    /** The play area, as shares of the room's width: from just past the nest to the far
     *  wall, never so near a wall that a pet's walk takes it through it. */
    fun playArea(nestAt: Double?, nestWidth: Int, roomWidth: Double = Room.BASE_WIDTH.toDouble()): Span {
        val wall = Room.reach / roomWidth
        val fromNest = nestAt?.let { it + (nestWidth.toDouble() / 2 + Room.SPRITE.toDouble() / 3) / roomWidth } ?: 0.0
        return Span(maxOf(wall, fromNest), 1 - wall)
    }

    /** Who stands where on one visit to the room. Visit 0 is the even layout in id order; any
     *  other shuffles the order and moves each pet up to a quarter of the spacing off its even
     *  place, so every look into the room finds them moved, and no two ever meet.
     *
     *  `keep`: pets that stay exactly where they were (asleep, they haven't moved), each at its
     *  remembered spot. Each takes the even place nearest it, and the others share out the places
     *  left. Returned in place order, left to right. */
    fun scattered(ids: List<String>, area: Span, visit: UInt, keep: Map<String, Double> = emptyMap()): List<Pair<String, Double>> {
        val sorted = ids.sorted()
        val xs = spreadOut(sorted.size, area)
        val gap = if (xs.size > 1) xs[1] - xs[0] else area.hi - area.lo
        val free = xs.indices.toMutableList()
        val placed = ArrayList<Triple<Int, String, Double>>()
        for (id in sorted) {
            val x = keep[id] ?: continue
            val nearest = free.minByOrNull { kotlin.math.abs(xs[it] - x) } ?: continue
            free.remove(nearest)
            placed += Triple(nearest, id, x.coerceIn(area.lo, area.hi))
        }
        fun seed(id: String) = Seeds.fromId("$id#$visit")
        val moving = sorted.filter { it !in keep }
        val order = if (visit == 0u) moving else moving.sortedWith(compareBy<String> { seed(it) }.thenBy { it })
        order.forEachIndexed { k, id ->
            val slot = free[k]
            if (visit == 0u) {
                placed += Triple(slot, id, xs[slot])
            } else {
                val r = (Seeds.at(seed(id), 1) % 1001u).toDouble() / 1000 - 0.5
                placed += Triple(slot, id, (xs[slot] + r * gap / 2).coerceIn(area.lo, area.hi))
            }
        }
        return placed.sortedBy { it.first }.map { it.second to it.third }
    }

    /** Where `count` pets stand in [lo, hi], ascending: as far apart as it allows. With
     *  a spot taken at `fixed`, every split of the others between its two sides is tried,
     *  and the one whose closest pair is furthest apart wins. */
    fun spreadOut(count: Int, area: Span, fixed: Double? = null): List<Double> {
        val (lo, hi) = area
        if (count <= 0) return emptyList()
        if (fixed == null || fixed < lo || fixed > hi) {
            if (count == 1) return listOf((lo + hi) / 2)
            return (0 until count).map { lo + (it * (hi - lo)) / (count - 1) }
        }
        var bestGap = Double.NaN
        var bestLeft = 0
        var bestRight = 0
        var bestDl = 0.0
        var bestDr = 0.0
        for (left in 0..count) {
            val right = count - left
            val dl = if (left > 0) (fixed - lo) / left else Double.POSITIVE_INFINITY
            val dr = if (right > 0) (hi - fixed) / right else Double.POSITIVE_INFINITY
            val gap = minOf(dl, dr)
            if (bestGap.isNaN() || gap > bestGap) {
                bestGap = gap; bestLeft = left; bestRight = right; bestDl = dl; bestDr = dr
            }
        }
        val xs = ArrayList<Double>()
        for (j in 0 until bestLeft) xs.add(lo + j * bestDl)
        for (j in 1..bestRight) xs.add(fixed + j * bestDr)
        return xs
    }

    /** Which depth each pet stands at, alternating outward from `fixed` if there is one, nearest
     *  first and starting at the back — so neighbours never share a depth. */
    fun lanes(xs: List<Double>, fixed: Double? = null): List<Lane> {
        val lane = MutableList(xs.size) { Lane.BACK }
        fun alternate(side: List<Int>) {
            side.forEachIndexed { k, i -> lane[i] = if (k % 2 == 1) Lane.FRONT else Lane.BACK }
        }
        val ids = xs.indices.toList()
        if (fixed != null) {
            alternate(ids.filter { xs[it] < fixed }.stableSorted { a, b -> xs[a] > xs[b] })
            alternate(ids.filter { xs[it] >= fixed }.stableSorted { a, b -> xs[a] < xs[b] })
        } else {
            alternate(ids.stableSorted { a, b -> xs[a] < xs[b] })
        }
        return lane
    }

    /** Where the eggs sit in a nest, for however many there are. Past what the nest was drawn
     *  for, the last arrangement is reused and the extras share its final spot. */
    fun clutchSpots(item: Item?, n: Int): List<ClutchSpot> {
        val rows = item?.clutch
        if (rows.isNullOrEmpty() || n <= 0) return emptyList()
        val row = rows[minOf(n, rows.size) - 1]
        return (0 until n).map { row[minOf(it, row.size - 1)] }
    }
}

/** How pets get about a room with no nest in it (the garden, the attic, the kitchen): the
 *  whole floor is theirs, so each one stands a while, then walks to a new spot anywhere on it,
 *  across and front to back, and stands there. Worked out from the clock alone, so every
 *  look at the room agrees and nothing needs remembering. */
object Roaming {
    /** One leg: stand, then walk to the next spot, in seconds. */
    const val LEG = 12.0
    /** The longest walk in a leg; a longer way is walked faster. */
    const val MAX_WALK = 9.0
    /** Walking pace, in base pixels a second. */
    const val SPEED = 12.0
    /** How far back and how far forward a pet can stand: the top of its sprite's box. */
    const val BACK = Room.BACK_LANE - 3
    const val FRONT = Room.FRONT_LANE + 1

    /** Where a pet is: `x` is the centre of its sprite as a fraction of the room's width,
     *  `top` the top of its box in base pixels. */
    data class At(val x: Double, val top: Int)

    /** The spot a pet walks to at the end of leg `k`. */
    fun spot(id: String, leg: Long, area: Span): At {
        val h = Seeds.fromId("$id~$leg")
        val x = area.lo + (h % 1001u).toDouble() / 1000 * (area.hi - area.lo)
        val top = BACK + ((h / 1001u) % (FRONT - BACK + 1).toUInt()).toInt()
        return At(x, top)
    }

    /** Where it is at `t` seconds, in a room `roomWidth` base pixels wide. It moves a whole
     *  base pixel at a time, like everything else in the room. */
    fun at(id: String, t: Double, area: Span, roomWidth: Double): At {
        // So pets don't all set off together.
        val s = t + (Seeds.fromId(id) % 120u).toDouble() / 10
        val leg = floor(s / LEG).toLong()
        val into = s - leg * LEG
        val a = spot(id, leg, area)
        val b = spot(id, leg + 1, area)
        val dx = (b.x - a.x) * roomWidth
        val dy = (b.top - a.top).toDouble()
        val walk = minOf(MAX_WALK, sqrt(dx * dx + dy * dy) / SPEED)
        val start = LEG - walk
        val f = if (walk <= 0 || into <= start) 0.0 else (into - start) / walk
        val px = floor(a.x * roomWidth + dx * f + 0.5)
        return At(px / roomWidth, floor(a.top + dy * f + 0.5).toInt())
    }
}
