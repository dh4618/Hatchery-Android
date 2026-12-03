package io.github.dh4618.hatchery.model

import androidx.compose.runtime.staticCompositionLocalOf
import io.github.dh4618.hatchery.core.DateKey
import io.github.dh4618.hatchery.core.Dates
import io.github.dh4618.hatchery.core.DayView
import io.github.dh4618.hatchery.core.Game
import io.github.dh4618.hatchery.core.Goal
import io.github.dh4618.hatchery.core.GoalFilter
import io.github.dh4618.hatchery.core.Goals
import io.github.dh4618.hatchery.core.OneOffTask
import io.github.dh4618.hatchery.core.Preset
import io.github.dh4618.hatchery.core.RepeatingTask
import io.github.dh4618.hatchery.core.Schedule
import io.github.dh4618.hatchery.core.Snapshot
import io.github.dh4618.hatchery.core.Sprite
import io.github.dh4618.hatchery.core.Sprites
import io.github.dh4618.hatchery.core.Streak
import io.github.dh4618.hatchery.core.TaskLog
import io.github.dh4618.hatchery.core.DailyStars
import io.github.dh4618.hatchery.core.BonusState
import io.github.dh4618.hatchery.core.Quest
import io.github.dh4618.hatchery.core.bonusState
import io.github.dh4618.hatchery.core.Achievements
import io.github.dh4618.hatchery.core.giftsWaiting
import io.github.dh4618.hatchery.core.undiscovered
import io.github.dh4618.hatchery.core.stableSorted
import io.github.dh4618.hatchery.ui.Lang

/** Everything the screens show, worked out once per change from what is saved: the
 *  snapshot, the task log for today, the streak and the stars.
 *
 *  A value, rebuilt whenever a record changes, so no screen holds a copy of anything — each
 *  reads this and changes things through the app model. */
class World(val snapshot: Snapshot, val today: DateKey) {
    val log: TaskLog = snapshot.log(today)
    val streak: Streak = Streak.of(snapshot.days, today)
    /** The hatchery as the rules read it, brought up to date with any old save's rules. */
    val game: Game = snapshot.game.migrated(log.completedTotal)
    /** What ticks from before the daily quest earned, under the old daily limit. */
    val total: Int = DailyStars.counted(snapshot.days, game, today)
    /** Today's quest, and every reward reached and not yet collected, oldest first. */
    val quest: Quest.DayQuest = Quest.day(snapshot.days, game, today)
    val pending: List<Quest.Reward> = Quest.pending(snapshot.days, game, today)
    /** Every task on today's page ticked — the whole day, not a goal filter's view of it —
     *  and enough of them for the bonus (`Quest.earnsBonus`). */
    val allDone: Boolean = log.tasksOn(today).let { todays ->
        val done = log.day(today).completed
        Quest.earnsBonus(todays.size, todays.count { done[it.id] == true })
    }
    /** Today's all-done bonus. */
    val bonus: BonusState = game.bonusState(today, allDone)
    /** The hidden achievements' standing, the first egg earned and not yet taken in (it waits
     *  on the doorstep while the shelf is full), and the pets not yet met. */
    val facts: Achievements.Facts = Achievements.facts(snapshot.days, snapshot.recurring, snapshot.goals, today)
    val gift: Achievements.Gift? = game.giftsWaiting(facts).firstOrNull()
    val giftFits: Boolean get() = game.eggs.size < Game.MAX_EGGS
    val dex: List<Achievements.Unmet> = game.undiscovered()

    val goals: List<Goal> get() = snapshot.goals
    val recurring: List<RepeatingTask> get() = snapshot.recurring
    val presets: List<Preset> get() = snapshot.presets

    fun goal(id: String?): Goal? = id?.let { i -> goals.firstOrNull { it.id == i } }

    /** Which of the theme's goal colours a goal wears. */
    fun colorSlot(goal: Goal?): Int? = Goals.colorIndex(goal, goals)

    /** Newest first: the most recent achievement is the one you want to see. */
    val achievedGoals: List<Goal>
        get() = goals.filter { it.isAchieved }.stableSorted { a, b -> (a.achievedDate ?: "") > (b.achievedDate ?: "") }

    val balance: Int get() = game.stars(total).balance

    fun dayView(date: DateKey, filter: GoalFilter?): DayView =
        DayView(log.tasksOn(date), log.day(date).completed, goals, filter)

    /** The preset a task was made from, if one matches it exactly. */
    fun matchingPreset(task: OneOffTask): Preset? =
        presets.firstOrNull { it.name == task.name && it.time == task.time && it.goalId == task.goalId }

    /** Whether a preset is already on today — by name alone, which is the safer way to be
     *  wrong: you can always add a second from the day page on purpose. */
    fun presetIsOnToday(preset: Preset): Boolean =
        log.tasksOn(today).any { !it.isRecurring && Schedule.sameTaskName(it.name, preset.name) }

    /** What the app draws as its face: the pinned picture, or the plain egg. */
    val faceSprite: Sprite get() = game.face?.let { Sprites.sprite(it.species, it.stage) } ?: Sprites.mysteryEgg

    /** The name of a species, once one of them has hatched; until then, ???. */
    fun creatureName(species: String?, lang: Lang): String =
        if (species == null || species !in game.knownSpecies) lang.t("game.unknownName") else lang.t("species.$species")

    companion object {
        val empty = World(Snapshot.empty, Dates.keyAt(System.currentTimeMillis() / 1000.0))
    }
}

val LocalWorld = staticCompositionLocalOf { World.empty }
