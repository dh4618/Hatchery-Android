package io.github.dh4618.hatchery.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

// The port gives the prototype's answers — and so the iOS app's. Every case in fixtures/ was
// run through the prototype's own rules; each test here runs the same case through the
// Kotlin port and requires the same result. A failure names the case, so it can be found in
// the fixture.
//
// The fixtures are a snapshot, not a live link. When the app changes a rule on purpose, the
// cases that rule decides will fail here — on both platforms — and that is the moment to
// update them on purpose too.

class ParityTests {
    @Test
    fun seedsBitForBit() {
        for (c in Fixture.list("seeds")) {
            val id = c.string("id")!!
            val seed = c.long("seed").toUInt()
            assertEquals(seed, Seeds.fromId(id), "seed of $id")
            val ks = listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 40)
            assertEquals(norm(c["at"]), norm(ks.map { Seeds.at(seed, it) }), "seedAt of $id")
        }
    }

    @Test
    fun dateArithmetic() {
        val f = asObject(Fixture.load("dates"))!!
        for (c in f.objects("cases")) {
            val key = c.string("key")!!
            assertEquals(c.long("weekday").toInt(), Dates.weekday(key), "weekday of $key")
            assertEquals(c.long("daysInMonth").toInt(), Dates.daysInMonth(key), "days in month of $key")
            assertEquals(c.string("startOfWeek"), Dates.startOfWeek(key), "week of $key")
            for (s in c["shifted"] as List<*>) {
                val (days, expected) = s as List<*>
                assertEquals(expected, Dates.addDays(key, (days as Number).toInt()), "$key + $days")
            }
        }
        for (r in f.objects("ranges")) {
            assertEquals(r.strings("range"), Dates.range(r.string("start")!!, r.string("end")!!), "${r["start"]}…${r["end"]}")
        }
    }

    @Test
    fun whenARepeatingTaskFalls() {
        for (c in Fixture.list("schedule")) {
            val r = RepeatingTask.read(c["repeat"])!!
            val from = c.string("from")!!
            val expected = c.string("hits")!!
            val hits = (expected.indices).joinToString("") { if (r.repeatsOn(Dates.addDays(from, it))) "1" else "0" }
            assertEquals(expected, hits, "repeat ${r.id} from $from")
        }
    }

    private fun taskShape(t: TaskInstance): JsonObject {
        val r = t.repeating
        return mapOf(
            "id" to t.id, "name" to t.name, "time" to t.time, "goalId" to t.goalId,
            "isRecurring" to t.isRecurring, "carryOver" to t.carryOver, "carriedFrom" to t.carriedFrom,
            "days" to r?.let { it.days ?: Schedule.allDays },
            "freq" to r?.let { if (it.isMonthly) "monthly" else "weekly" },
            "monthDays" to r?.monthDaysOrFirst,
            "createdDate" to r?.createdDate,
            "endDate" to r?.endDate,
        )
    }

    private fun streakShape(s: Streak) = mapOf("current" to s.current, "longest" to s.longest, "includesToday" to s.includesToday)

    private fun reportSection(s: Report.Section) = mapOf(
        "goalId" to s.goal?.id, "done" to s.done, "due" to s.due,
        "repeats" to s.repeats.map { mapOf("id" to it.id, "name" to it.name, "time" to it.time, "dots" to it.dots, "done" to it.done, "due" to it.due) },
        "oneOffs" to s.oneOffs.map { mapOf("key" to it.key, "name" to it.name, "count" to it.count) },
    )

    @Test
    fun theTaskLogTheDayPageGoalsAndTheReport() {
        Fixture.list("tasks").forEachIndexed { n, c ->
            val today = c.string("today")!!
            val goals = c.lossy("goals", Goal::read)!!
            val recurring = c.lossy("recurring", RepeatingTask::read)!!
            val presets = c.lossy("presets", Preset::read)!!
            val days = Day.readLog(c["days"])
            val log = TaskLog(days, recurring, today)
            assertEquals(norm(c["doneOn"]), norm(log.doneOn), "case $n: done on")
            assertEquals(c.long("total").toInt(), log.completedTotal, "case $n: total")
            assertEquals(norm(c["streak"]), norm(streakShape(Streak.of(days, today))), "case $n: streak")

            for ((id, expected) in c.obj("homeDay")) {
                val e = (expected as List<*>).map { it as String }
                assertEquals(e, listOf(e[0], log.homeDay(id, planned = e[0]), log.homeDay(id)), "case $n: home of $id")
            }
            for ((date, expected) in c.obj("tasksOn")) {
                assertEquals(norm(expected), norm(log.tasksOn(date).map(::taskShape)), "case $n: tasks on $date")
            }
            for ((goalId, expected) in c.obj("stepsComplete")) {
                assertEquals(expected, log.stepsComplete(goalId), "case $n: steps of $goalId")
            }
            val known = goals.map { it.id }.toSet()
            for ((goalId, expected) in c.obj("history")) {
                val belongs: (OneOffTask) -> Boolean =
                    if (goalId == Goals.NO_GOAL_ID) { t -> t.goalId == null || t.goalId !in known } else { t -> t.goalId == goalId }
                val rows = log.history(belongs).map { mapOf("id" to it.task.id, "date" to it.date, "sourceDate" to it.sourceDate, "completed" to it.completed) }
                assertEquals(norm(expected), norm(rows), "case $n: history of $goalId")
            }

            for (v in c.objects("views")) {
                val date = v.string("date")!!
                val f = v.string("filter")
                val filter: GoalFilter? = f?.let { if (it == Goals.NO_GOAL_ID) GoalFilter.NoGoal else GoalFilter.OfGoal(it) }
                val view = DayView(log.tasksOn(date), log.day(date).completed, goals, filter)
                val label = "case $n: view of $date / ${f ?: "all"}"
                assertEquals(v.strings("tasks"), view.tasks.map { it.id }, label)
                val sections = view.sections.map { s ->
                    val key = when (val k = s.kind) {
                        DayView.SectionKind.Earlier -> "__earlier__"
                        DayView.SectionKind.Timed -> "__timed__"
                        is DayView.SectionKind.OfGoal -> k.goal.id
                        DayView.SectionKind.Others -> Goals.NO_GOAL_ID
                    }
                    mapOf("key" to key, "ids" to s.tasks.map { it.id })
                }
                assertEquals(norm(v["sections"]), norm(sections), "$label: sections")
                assertEquals(v.long("done").toInt(), view.done, "$label: done")
                assertEquals(norm(v["perGoal"]), norm(view.perGoal.mapValues { mapOf("done" to it.value.done, "total" to it.value.total) }), "$label: pills")
            }

            val colors = (goals + listOf(Goal("not-in-list", ""), null)).map { Goals.colorIndex(it, goals) }
            assertEquals(norm(c["colors"]), norm(colors), "case $n: colours")

            val r = c.obj("report")
            val report = Report(r.strings("range"), log, goals, presets)
            assertEquals(norm(r["sections"]), norm(report.sections.map(::reportSection)), "case $n: report")
            assertEquals(norm(r["others"]), norm(report.others?.let(::reportSection)), "case $n: report's others")
            assertEquals(norm(r["percents"]), norm(report.sections.map { Report.percent(it.done, it.due) }), "case $n: percents")
        }
    }

    @Test
    fun streaksOverLongRunsAndGaps() {
        Fixture.list("streak").forEachIndexed { n, c ->
            val s = Streak.of(Day.readLog(c["days"]), c.string("today")!!)
            assertEquals(norm(c["streak"]), norm(streakShape(s)), "case $n")
        }
    }

    @Test
    fun wherePetsStand() {
        val f = asObject(Fixture.load("items"))!!
        val nest = Catalogue.defaultItem("nest")!!
        for (a in f.objects("areas")) {
            val width = a.long("width").toDouble()
            val area = Placement.playArea(nest.at, nest.pieces[0].w, width)
            assertEquals(norm(a["area"]), norm(listOf(area.lo, area.hi)), "play area at $width")
            val bare = Placement.playArea(null, 0, width)
            assertEquals(norm(a["bare"]), norm(listOf(bare.lo, bare.hi)), "bare play area at $width")
        }
        for (s in f.objects("spreads")) {
            val fixed = number(s["fixed"])
            val count = s.long("count").toInt()
            val xs = Placement.spreadOut(count, Span(number(s["lo"])!!, number(s["hi"])!!), fixed)
            assertEquals(norm(s["xs"]), norm(xs), "spread of $count in ${s["lo"]}…${s["hi"]} around $fixed")
            assertEquals(s.strings("lanes"), Placement.lanes(xs, fixed).map { it.raw }, "lanes for $xs")
        }
        for (t in f.objects("ties")) {
            val xs = (t["xs"] as List<*>).map { number(it)!! }
            assertEquals(t.strings("lanes"), Placement.lanes(xs, number(t["fixed"])).map { it.raw }, "lanes for tied $xs")
        }
        for (c in f.objects("clutch")) {
            val n = c.long("n").toInt()
            assertEquals(norm(c["spots"]), norm(Placement.clutchSpots(nest, n).map { listOf(it.dx, it.dy) }), "clutch of $n")
        }
    }

    private fun derived(g: Game, total: Int): JsonObject {
        val s = g.stars(total)
        val f = g.furnishing
        return mapOf(
            "stars" to mapOf("earned" to s.earned, "spent" to s.spent, "balance" to s.balance),
            "collection" to g.collection.map { mapOf("id" to it.id, "species" to it.species, "progress" to it.progress, "isCreature" to it.isCreature, "stage" to it.stage.raw, "tier" to it.tier?.raw) },
            "album" to g.album.map { mapOf("species" to it.species, "tier" to it.tier.raw, "stages" to it.stages.map { st -> st.raw }) },
            "known" to g.knownSpecies.sorted(),
            "residents" to g.residents.map { mapOf("id" to it.id, "species" to it.species, "stage" to it.stage.raw, "walks" to it.walks, "isActive" to it.isActive, "seed" to it.seed) },
            "room" to mapOf("wallpaper" to f.slots["wallpaper"], "nest" to f.slots["nest"], "carpet" to f.slots["carpet"], "accessories" to f.accessories),
            "face" to g.face?.let { mapOf("species" to it.species, "stage" to it.stage.raw) },
            "eggsLeft" to g.eggsLeft,
            "eggsWaiting" to g.eggsWaiting(),
            "eggBlock" to g.eggBlock()?.let(::blockJson),
            "active" to g.activeEntry?.id,
            "next" to g.activeEntry?.let { Game.nextStage(it.progress, Tier.of(it.species)) }?.let {
                mapOf("into" to it.into.raw, "from" to it.from, "to" to it.to, "done" to it.done, "need" to it.need)
            },
        )
    }

    @Test
    fun theHatcheryThroughEveryAction() {
        Fixture.list("game").forEachIndexed { w, walk ->
            val start = Game.read(walk["start"])!!
            assertEquals(norm(walk["normalized"]), norm(start.toJson()), "walk $w: reading the save")
            var g = start
            walk.objects("steps").forEachIndexed { s, step ->
                val a = step.obj("args")
                val total = { a.int("total")!! }
                val action = step.string("action")!!
                val next: Game? = when (action) {
                    "buyEgg" -> g.buyingEgg(total(), a.string("id")!!)
                    "openEgg" -> g.openingEgg(a.string("id")!!, a.int("pick")!!)
                    "selectPet" -> g.selecting(a.string("id")!!)
                    "feed" -> g.feeding(total(), a.string("id"))
                    "buyItem" -> g.buyingItem(a.string("item")!!, total())
                    "equip" -> g.equipping(a.string("item")!!)
                    "pinIcon" -> g.pinning(a.string("species")!!, Stage.of(a.string("stage"))!!)
                    "clearIcon" -> g.unpinned()
                    "migrate" -> g.migrated(total())
                    else -> fail("unknown action $action")
                }
                val label = "walk $w, step $s: $action"
                assertEquals(norm(step["result"]), norm(next?.toJson()), label)
                if (next != null) g = next
                assertEquals(norm(step["after"]), norm(derived(g, step.int("total")!!)), "$label: what follows from it")
                // And it survives being written and read back, in the shape a backup holds.
                assertEquals(g, Game.read(Json.parse(Json.write(g.toJson()))), "$label: round trip")
            }
        }
    }

    private fun blockJson(b: EggBlock): JsonObject =
        mapOf("reason" to b.reason, "need" to (b as? EggBlock.Rare)?.need)

    private fun nextJson(n: NextStage?): JsonObject? =
        n?.let { mapOf("into" to it.into.raw, "from" to it.from, "to" to it.to, "done" to it.done, "need" to it.need) }

    @Test
    fun rarity() {
        val f = asObject(Fixture.load("rarity"))!!
        assertEquals(f.long("rareAfterAdults").toInt(), Game.RARE_AFTER_ADULTS)
        val weights = f.obj("weights")
        for (tier in Tier.entries) assertEquals((weights[tier.raw] as Number).toInt(), tier.weight, "$tier weight")
        for (s in f.objects("stages")) {
            val tier = Tier.named(s.string("tier"))!!
            assertEquals(norm(s["steps"]), norm(tier.steps), "$tier steps")
            s.objects("at").forEachIndexed { p, at ->
                assertEquals(at.string("stage"), Game.stage(p, tier).raw, "$tier at $p: stage")
                assertEquals(at["grown"], Game.isFullyGrown(p, tier), "$tier at $p: grown")
                assertEquals(norm(at["next"]), norm(nextJson(Game.nextStage(p, tier))), "$tier at $p: next")
            }
        }
        f.objects("cases").forEachIndexed { n, c ->
            val t = c.obj("tiers").mapValues { it.value as String }
            val g = Game.read(c["game"])!!
            for ((species, tier) in c.obj("tierOf")) assertEquals(tier, Tier.of(species, t).raw, "case $n: tier of $species")
            val u = g.unlocks(t)
            assertEquals(norm(c["unlocks"]), norm(mapOf("common" to u.common, "rare" to u.rare, "legendary" to u.legendary, "adults" to u.adults)), "case $n: unlocks")
            assertEquals(c.strings("pool"), g.eggPool(t), "case $n: pool")
            assertEquals(c.long("waiting").toInt(), g.eggsWaiting(t), "case $n: waiting")
            assertEquals(norm(c["block"]), norm(g.eggBlock(t)?.let(::blockJson)), "case $n: block")
            assertEquals(c["buys"], g.buyingEgg(100, "new", t) != null, "case $n: buys")
            val picks = (c["picks"] as List<*>).map { (it as Number).toInt() }
            for (open in c.objects("opens")) {
                val id = open.string("id")!!
                val got = picks.map { p -> g.openingEgg(id, p, t)?.eggs?.firstOrNull { it.id == id }?.species ?: "-" }
                assertEquals(open.strings("species"), got, "case $n: opening $id")
            }
            val rows = g.collection(t).map { mapOf("id" to it.id, "tier" to it.tier?.raw, "stage" to it.stage.raw) }
            assertEquals(norm(c["collection"]), norm(rows), "case $n: collection")
            // The web prototype has no rooms, so it hatches into any number of pets; here a pet
            // can't hatch with every room full. Its growth is checked with rooms to spare, the
            // rooms and where it went left out.
            val roomy = g.copy(owned = g.owned + Scenes.all.map { it.id })
            val fed = (g.eggs + g.creatures).map { e ->
                val full = g.hatchesWhenFed(e.id, t) && g.scenesWithSpace.isEmpty()
                (if (full) roomy.feeding(100, e.id, t)?.copy(owned = g.owned, homes = emptyMap()) else g.feeding(100, e.id, t))?.toJson()
            }
            assertEquals(norm(c["fed"]), norm(fed), "case $n: feeding")
        }
    }

    @Test
    fun hiddenAchievements() {
        val f = asObject(Fixture.load("gifts"))!!
        assertEquals(norm(f["achievements"]), norm(Achievements.all.map { mapOf("id" to it.id, "kind" to it.kind.raw, "at" to it.at) }))
        f.objects("cases").forEachIndexed { n, c ->
            val today = c.string("today")!!
            val days = Day.readLog(c["days"])
            val recurring = (c["recurring"] as List<*>).map { RepeatingTask.read(it)!! }
            val goals = (c["goals"] as List<*>).map { Goal.read(it)!! }
            val from = c.obj("from").mapValues { it.value as String }
            val g = Game.read(c["game"])!!.copy(gifts = c.strings("gifts"))
            // The prototype predates the starter egg (Game.STARTER), so its cases count no tasks.
            val facts = Achievements.facts(days, recurring, goals, today).copy(tasks = 0)
            assertEquals(norm(c["facts"]), norm(mapOf("streak" to facts.streak, "project" to facts.project, "daily" to facts.daily)), "case $n: facts")
            assertEquals(c.strings("earned"), Achievements.earned(facts), "case $n: earned")
            assertEquals(norm(c["waiting"]), norm(g.giftsWaiting(facts, from).map { mapOf("id" to it.id, "species" to it.species) }), "case $n: waiting")
            for (a in c.objects("accepted")) {
                val next = g.acceptingGift(a.string("id")!!, "gift", facts, from)
                assertEquals(norm(a["eggs"]), norm(next?.eggs?.map { it.toJson() }), "case $n: accepting ${a["id"]} — eggs")
                assertEquals(norm(a["gifts"]), norm(next?.gifts), "case $n: accepting ${a["id"]} — gifts")
            }
            assertEquals(norm(c["undiscovered"]), norm(g.undiscovered(from).map { mapOf("species" to it.species, "from" to it.from) }), "case $n: undiscovered")
            assertEquals(c.strings("store"), storePets(from), "case $n: store pets")
            assertEquals(c.strings("pool"), g.eggPool(from = from), "case $n: pool")
            assertEquals(norm(c["block"]), norm(g.eggBlock(from = from)?.let(::blockJson)), "case $n: block")
        }
    }

    @Test
    fun whereAHeartGoes() {
        for (c in Fixture.list("sprites")) {
            val label = "${c["species"]}/${c["stage"]}"
            val sprite = Sprites.sprite(c.string("species"), Stage.of(c.string("stage"))!!)
            val box = Sprites.contentBox(sprite.rows, sprite.w, sprite.h)
            assertEquals(norm(c["box"]), norm(mapOf("x" to box.x, "y" to box.y, "w" to box.w, "h" to box.h)), "$label box")
            // The prototype puts it in the middle of the drawing: a lopsided pet's art says better.
            if (sprite.headX != null) continue
            val head = Sprites.headAnchor(sprite)
            assertEquals(norm(c["head"]), norm(mapOf("x" to head.x, "y" to head.y)), "$label head")
        }
    }

    @Test
    fun stars() {
        for ((n, c) in Fixture.list("stars").withIndex()) {
            val today = c.string("today")!!
            val days = Day.readLog(c["days"])
            val game = Game.read(c["game"])!!
            val counts = DailyStars.counts(days)
            assertEquals(norm(c["counts"]), norm(mapOf("untimed" to counts.untimed, "byDay" to counts.byDay)), "case $n: counts")
            val total = DailyStars.counted(days, game, today)
            assertEquals(wholeNumber(c["total"]), total, "case $n: counted")
            for ((date, limit) in asObject(c["limits"])!!) assertEquals(wholeNumber(limit), game.dailyLimit(date), "case $n: limit on $date")
            val stars = game.stars(total)
            assertEquals(norm(c["stars"]), norm(mapOf("earned" to stars.earned, "spent" to stars.spent, "balance" to stars.balance)), "case $n: stars")
            assertEquals(wholeNumber(c["questStars"]), game.questStars, "case $n: quest stars")
            assertEquals(norm(c["settled"]), norm(game.settlingDebt(total)?.let { mapOf("forgiven" to it.forgiven) }), "case $n: settled")
            for ((date, quest) in asObject(c["quests"])!!) {
                val q = Quest.day(days, game, date)
                val shape = mapOf("date" to q.date, "ticked" to q.ticked, "collected" to q.collected, "max" to q.max,
                    "milestones" to q.steps.map { mapOf("at" to it.at, "stars" to it.stars, "reached" to it.reached, "claimed" to it.claimed) })
                assertEquals(norm(quest), norm(shape), "case $n: quest on $date")
            }
            val pending = Quest.pending(days, game, today).map { mapOf("date" to it.date, "at" to it.at, "stars" to it.stars) }
            assertEquals(norm(c["pending"]), norm(pending), "case $n: pending")
            for (claim in c.objects("claims")) {
                val got = game.claimingReward(days, today, claim.string("date")!!, claim.int("at")!!)?.claims
                assertEquals(norm(claim["claims"]), norm(got), "case $n: claiming ${claim["at"]} on ${claim["date"]}")
            }
            val started = game.startingQuest(days, today)?.let { mapOf("questFrom" to it.questFrom, "baseline" to it.baseline) }
            assertEquals(norm(c["started"]), norm(started), "case $n: starting the quest")
            for (b in c.objects("bonus")) {
                val allDone = b["allDone"] as Boolean
                assertEquals(b.string("state"), game.bonusState(today, allDone).raw, "case $n: bonus state")
                assertEquals(norm(b["bonus"]), norm(game.claimingBonus(today, allDone)?.bonus), "case $n: bonus")
            }
        }
    }
}
