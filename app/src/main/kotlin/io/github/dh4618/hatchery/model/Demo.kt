package io.github.dh4618.hatchery.model

import android.content.Intent
import io.github.dh4618.hatchery.BuildConfig
import io.github.dh4618.hatchery.core.Dates
import io.github.dh4618.hatchery.core.Entry
import io.github.dh4618.hatchery.core.Game
import io.github.dh4618.hatchery.core.Goal
import io.github.dh4618.hatchery.core.Icon
import io.github.dh4618.hatchery.core.Ledger
import io.github.dh4618.hatchery.core.OneOffTask
import io.github.dh4618.hatchery.core.Preset
import io.github.dh4618.hatchery.core.RepeatingTask
import io.github.dh4618.hatchery.core.Schedule
import io.github.dh4618.hatchery.core.Stage
import io.github.dh4618.hatchery.core.UndatedTask
import io.github.dh4618.hatchery.ui.Language
import io.github.dh4618.hatchery.ui.ThemeId

/** A made-up week, for screenshots and for trying the app in the emulator, kept in memory so
 *  it never touches what is saved. Debug builds only — the same week as the iOS app's demo.
 *
 *  Launch extras set it up:
 *
 *      adb shell am start -n io.github.dh4618.hatchery/.MainActivity \
 *          --ez demo true            the made-up week, in memory
 *          --es tab pet              day · missions · pet · store · progress
 *          --es mission m-hall       the Missions tab open on a mission (or someday)
 *          --es plan u-paint         the plan sheet open on a waiting task
 *          --ez planDay true         Plan today open
 *          --ez chest true           a mission just achieved, its chest waiting
 *          --ez chestOpened true     the same, its chest collected, for the Progress tab
 *          --es theme dark           light · dark
 *          --es language zh-CN       en · zh-CN
 *          --ez settings true        Settings open
 *          --es goal g-fitness       Settings open on a goal (or __no_goal__)
 *          --es form add             the task form open, adding
 *          --ez signedOut true       the account section signed out (its buttons do nothing)
 *          --ez petsSleep true       pets sleep through their hours, by the phone's clock
 *
 *  Theme and language are shown, never written down. */
object Demo {
    /** What the demo opens on. */
    data class Options(
        val tab: String? = null,
        val theme: String? = null,
        val language: String? = null,
        val settings: Boolean = false,
        val goal: String? = null,
        val form: String? = null,
        /** The account section as it looks signed out, with nobody's account behind it. */
        val signedOut: Boolean = false,
        /** Pets sleep through their hours, by the demo's clock. */
        val petsSleep: Boolean = false,
        /** The Missions tab open on a mission's id, or "someday". */
        val mission: String? = null,
        /** The plan sheet open on a waiting task's id. */
        val plan: String? = null,
        /** Plan today open. */
        val planDay: Boolean = false,
        /** A mission just achieved, its chest waiting. */
        val chest: Boolean = false,
        /** The same mission, its chest already collected: what the Progress tab celebrates. */
        val chestOpened: Boolean = false,
        /** A brand-new account: nothing seeded, as a first launch sees it. */
        val fresh: Boolean = false,
    )

    fun isOn(intent: Intent?): Boolean = BuildConfig.DEBUG && intent?.getBooleanExtra("demo", false) == true

    fun options(intent: Intent) = Options(
        tab = intent.getStringExtra("tab"),
        theme = intent.getStringExtra("theme"),
        language = intent.getStringExtra("language"),
        settings = intent.getBooleanExtra("settings", false),
        goal = intent.getStringExtra("goal"),
        form = intent.getStringExtra("form"),
        signedOut = intent.getBooleanExtra("signedOut", false),
        petsSleep = intent.getBooleanExtra("petsSleep", false),
        mission = intent.getStringExtra("mission"),
        plan = intent.getStringExtra("plan"),
        planDay = intent.getBooleanExtra("planDay", false),
        chest = intent.getBooleanExtra("chest", false),
        chestOpened = intent.getBooleanExtra("chestOpened", false),
        fresh = intent.getBooleanExtra("fresh", false),
    )

    fun prepare(model: AppModel, options: Options) {
        model.isDemo = true
        if (!options.fresh) seed(model.local, model.today, model.deviceId, model.clock() / 1000.0)
        if (options.chest || options.chestOpened) seedChest(model.local, model.today, model.clock() / 1000.0)
        model.refresh()
        if (options.chestOpened) {
            val game = model.world().game
            model.local.apply { Ledger.saveGame(it, game.copy(missionChests = game.missionChests + ("m-bulbs" to 1)), model.deviceId, model.clock() / 1000.0) }
            model.refresh()
        }
        model.showOnly(ThemeId.of(options.theme), Language.of(options.language))
        model.tab = when (options.tab) {
            "missions" -> AppTab.MISSIONS
            "pet" -> AppTab.PET
            "store" -> AppTab.STORE
            "progress" -> AppTab.PROGRESS
            else -> AppTab.DAY
        }
        if (options.goal != null && !options.goal.startsWith("~")) {
            // A category's page, on the Plans tab.
            model.tab = AppTab.MISSIONS
            model.missionRoute = options.goal
        } else if (options.goal != null) {
            model.showSettings = true
            model.settingsPath = listOf(options.goal)
        } else if (options.settings) {
            model.showSettings = true
        }
        if (options.form == "add") model.openAddTask(goalId = "g-home")
        options.mission?.let {
            model.tab = AppTab.MISSIONS
            model.missionRoute = if (it == "someday") SOMEDAY else it
        }
        if (options.planDay) model.showPlanDay = true
        options.plan?.let { id -> model.planning = model.world().waiting.firstOrNull { it.id == id } }
        if (options.signedOut) model.showSignedOut()
        if (options.petsSleep) model.petsSleep = true
    }

    /** A third mission, its four tasks done and achieved today: its chest waits. */
    private fun seedChest(store: LocalStore, today: String, at: Double) {
        val day = { n: Int -> Dates.addDays(today, n) }
        store.apply { Ledger.saveGoal(it, Goal("m-bulbs", "Plant the bulbs", kind = "project", achievedDate = today, parentId = "g-home")) }
        listOf("Buy bulbs", "Dig the bed", "Plant tulips", "Plant crocuses").forEachIndexed { i, name ->
            val date = day(i - 6)
            store.apply { Ledger.saveTask(it, OneOffTask("t-bulb$i", name, goalId = "m-bulbs", addedOn = day(-9)), date) }
            store.apply { Ledger.setDone(it, true, "t-bulb$i", date, at, date) }
        }
    }

    private fun seed(store: LocalStore, today: String, device: String, at: Double) {
        val day = { n: Int -> Dates.addDays(today, n) }
        store.apply { Ledger.saveGoal(it, Goal("g-fitness", "Fitness", icon = "dumbbell")) }
        store.apply { Ledger.saveGoal(it, Goal("g-home", "Home", icon = "leaf")) }
        store.apply { Ledger.saveGoal(it, Goal("g-learning", "Learning", icon = "book")) }
        // Two missions, one under each of two categories, each with a deadline.
        store.apply { Ledger.saveGoal(it, Goal("g-reading", "Read Middlemarch", kind = "project", icon = "book", parentId = "g-learning", deadline = day(12))) }
        store.apply { Ledger.saveGoal(it, Goal("m-hall", "Repaint the hall", kind = "project", parentId = "g-home", deadline = day(5))) }

        val run = RepeatingTask("r-run", "Morning run", "07:00", "g-fitness", "weekly", listOf(1, 3, 5, 6), createdDate = day(-20))
        val water = RepeatingTask("r-water", "Water the plants", goalId = "g-home", freq = "weekly", days = Schedule.allDays, createdDate = day(-20))
        val stretch = RepeatingTask("r-stretch", "Stretch", goalId = "g-fitness", freq = "weekly", days = Schedule.allDays, createdDate = day(-20))
        val rent = RepeatingTask("r-rent", "Pay rent", "09:00", "g-home", "monthly", monthDays = listOf(1), createdDate = day(-60))
        for (r in listOf(run, water, stretch, rent)) store.apply { Ledger.saveRepeat(it, r) }

        store.apply { Ledger.savePreset(it, Preset("p-laundry", "Laundry", goalId = "g-home")) }
        store.apply { Ledger.savePreset(it, Preset("p-hoover", "Hoover the stairs", goalId = "g-home")) }

        val tasks = listOf(
            OneOffTask("t-milk", "Buy oat milk") to today,
            OneOffTask("t-plumber", "Call the plumber", "10:30", "g-home") to today,
            OneOffTask("t-ch1", "Chapters 1–5", goalId = "g-reading") to day(-3),
            OneOffTask("t-ch2", "Chapters 6–10", goalId = "g-reading", carryOver = true) to day(-1),
            OneOffTask("t-laundry1", "Laundry", goalId = "g-home") to day(-6),
            OneOffTask("t-laundry2", "Laundry", goalId = "g-home") to day(-2),
        )
        for ((task, date) in tasks) store.apply { Ledger.saveTask(it, task, date) }

        // Waiting with no day: in the missions, and in Someday.
        val undated = listOf(
            UndatedTask("u-paint", "Buy paint", "m-hall", deadline = day(2), addedOn = day(-8)),
            UndatedTask("u-tape", "Tape the edges", "m-hall", addedOn = day(-8)),
            UndatedTask("u-ch3", "Chapters 11–15", "g-reading", addedOn = day(-10)),
            UndatedTask("u-ch4", "Chapters 16–20", "g-reading", addedOn = day(-10)),
            UndatedTask("u-juggle", "Learn to juggle", addedOn = day(-24)),
            UndatedTask("u-photos", "Sort old photos", addedOn = day(-3)),
        )
        for (u in undated) store.apply { Ledger.saveUndated(it, u) }
        store.apply { Ledger.saveTask(it, OneOffTask("t-sand", "Sand the skirting", goalId = "m-hall", addedOn = day(-8)), day(1)) }

        // Nine days in a row of something done, and today under way.
        // Each ticked on its own day, as someone keeping up would have.
        val done = { id: String, date: String -> store.apply { Ledger.setDone(it, true, id, date, at, date) } }
        for (n in -9..-1) {
            val date = day(n)
            done("r-water", date)
            if (n % 3 != 0) done("r-stretch", date)
            if (run.repeatsOn(date) && n != -4) done("r-run", date)
        }
        done("t-ch1", day(-3))
        done("t-laundry1", day(-6))
        done("t-laundry2", day(-2))
        done("r-water", today)
        done("t-milk", today)
        store.apply { Ledger.skip(it, "r-run", day(-11)) }

        // A roomful: three creatures at three stages, one of them Rare, an egg in the nest, one unopened, a
        // cushion bought, and the dumpling pinned as the app's face. The streak above earned
        // Ember's egg, long since taken in and hatched, so no visitor covers the screens.
        val game = Game(
            baseline = 0,
            spent = 14,
            eggs = listOf(Entry("e-inky", "inky", 0), Entry("e-new")),
            creatures = listOf(Entry("c-dumpling", "dumpling", 3), Entry("c-cloudlet", "cloudlet", 2), Entry("c-ember", "ember", 1)),
            activeId = "c-cloudlet",
            icon = Icon("dumpling", Stage.ADULT),
            owned = listOf("cushion"),
            // The quest began today and today's first reward is collected, so the screens open
            // on the week rather than on a reward waiting to be collected.
            questFrom = today,
            claims = mapOf(today to listOf(1)),
            gifts = listOf("streak-5"),
            // Already on missions: nothing to convert.
            missionsFrom = day(-30),
        )
        store.apply { Ledger.saveGame(it, game, device, at) }
    }
}
