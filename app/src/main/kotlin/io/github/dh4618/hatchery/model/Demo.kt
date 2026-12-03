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
import io.github.dh4618.hatchery.ui.Language
import io.github.dh4618.hatchery.ui.ThemeId

/** A made-up week, for screenshots and for trying the app in the emulator, kept in memory so
 *  it never touches what is saved. Debug builds only — the same week as the iOS app's demo.
 *
 *  Launch extras set it up:
 *
 *      adb shell am start -n io.github.dh4618.hatchery/.MainActivity \
 *          --ez demo true            the made-up week, in memory
 *          --es tab pet              day · pet · store · progress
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
    )

    fun prepare(model: AppModel, options: Options) {
        seed(model.local, model.today, model.deviceId, model.clock() / 1000.0)
        model.refresh()
        model.showOnly(ThemeId.of(options.theme), Language.of(options.language))
        model.tab = when (options.tab) {
            "pet" -> AppTab.PET
            "store" -> AppTab.STORE
            "progress" -> AppTab.PROGRESS
            else -> AppTab.DAY
        }
        if (options.goal != null) {
            model.showSettings = true
            model.settingsPath = listOf(options.goal)
        } else if (options.settings) {
            model.showSettings = true
        }
        if (options.form == "add") model.openAddTask(goalId = "g-home")
        if (options.signedOut) model.showSignedOut()
        if (options.petsSleep) model.petsSleep = true
    }

    private fun seed(store: LocalStore, today: String, device: String, at: Double) {
        val day = { n: Int -> Dates.addDays(today, n) }
        store.apply { Ledger.saveGoal(it, Goal("g-fitness", "Fitness", icon = "dumbbell")) }
        store.apply { Ledger.saveGoal(it, Goal("g-home", "Home", icon = "leaf")) }
        store.apply { Ledger.saveGoal(it, Goal("g-reading", "Read Middlemarch", kind = "project", icon = "book")) }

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
        )
        store.apply { Ledger.saveGame(it, game, device, at) }
    }
}
