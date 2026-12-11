package io.github.dh4618.hatchery.model

import io.github.dh4618.hatchery.core.starterEgg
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
import io.github.dh4618.hatchery.core.Missions
import io.github.dh4618.hatchery.core.UndatedTask
import io.github.dh4618.hatchery.core.Waiting
import io.github.dh4618.hatchery.core.chestTasks
import io.github.dh4618.hatchery.core.isMission
import io.github.dh4618.hatchery.core.MissionChest
import io.github.dh4618.hatchery.core.Stage
import io.github.dh4618.hatchery.core.Tier
import io.github.dh4618.hatchery.core.chestsWaiting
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
    // The chest counts the day's own tasks: not keep-until-complete ones carried from earlier
    // days, nor ones ticked straight from a list (Missions.kt).
    val allDone: Boolean = Quest.chestTasks(log.tasksOn(today)).let { todays ->
        val done = log.day(today).completed
        Quest.earnsBonus(todays.size, todays.count { done[it.id] == true })
    }
    /** Today's all-done bonus. */
    val bonus: BonusState = game.bonusState(today, allDone)
    /** The hidden achievements' standing, the first egg earned and not yet taken in (it waits
     *  on the doorstep while the shelf is full), and the pets not yet met. */
    val facts: Achievements.Facts = Achievements.facts(snapshot.days, snapshot.recurring, snapshot.goals, today, snapshot.undated.size)
    val gift: Achievements.Gift? = game.giftsWaiting(facts).firstOrNull()
    val giftFits: Boolean get() = game.eggs.size < Game.MAX_EGGS

    /** A new hatchery: no task yet, no pet, no starter given. The Day page asks for a task. */
    val awaitingFirstTask: Boolean
        get() = facts.tasks == 0 && game.eggs.isEmpty() && game.creatures.isEmpty() && Game.STARTER_GIFT !in game.gifts

    /** The starter egg waits and there is a star to hatch it: the Pet tab's dot. */
    val starterReady: Boolean get() = game.starterEgg != null && balance >= Game.FEED_COST
    val dex: List<Achievements.Unmet> = game.undiscovered()

    val goals: List<Goal> get() = snapshot.goals
    /** Goals that never finish: Fitness, Home. What the pills, sections and pickers list. */
    val categories: List<Goal> get() = goals.filter { !it.isMission }
    /** Missions, in the order they were made. */
    val missions: List<Goal> get() = goals.filter { it.isMission }
    val undated: List<UndatedTask> get() = snapshot.undated

    /** Everything waiting on a list with no day — in Someday and in missions not yet achieved —
     *  and when each mission was last ticked, which breaks Up next's ties. */
    val waiting: List<Waiting> = Missions.waiting(snapshot.undated, log, snapshot.goals)
    val lastTicked: Map<String, DateKey> = Missions.lastTicked(log, snapshot.goals)
    /** Missions achieved whose chest is waiting to be collected (MissionExtras.kt). */
    val chests: List<MissionChest> = Missions.chestsWaiting(snapshot.goals, log, snapshot.undated, game)
    /** Something on the Missions tab wants a look: a task missed, or a mission gone quiet. A dot
     *  on the tab says so. */
    val missionsNeedLook: Boolean
        get() = waiting.any { it.missedOn != null } ||
            missions.any { !it.isAchieved && Missions.isQuiet(it.id, log, undated) }
    /** Plan today's list and which are ticked to start with. */
    val planToday: Missions.PlanToday get() = Missions.planToday(waiting, lastTicked, today)
    /** The pet that remembers, on the Pet tab: one whose name you know (the one on show if so),
     *  else the one on show if it has hatched, else the first hatched. Null with none hatched: an
     *  egg remembers nothing. */
    val rememberingPet: Pair<String, Stage>?
        get() {
            val known = game.knownSpecies
            val hatched = game.creatures.filter { it.species != null }
            val pet = hatched.firstOrNull { it.id == game.activeId && it.species in known }
                ?: hatched.firstOrNull { it.species in known }
                ?: hatched.firstOrNull { it.id == game.activeId } ?: hatched.firstOrNull() ?: return null
            val species = pet.species ?: return null
            val stage = Game.stage(pet.progress, Tier.of(species), species)
            return if (stage == Stage.EGG) null else species to stage
        }
    /** Up next, on today's page: the few waiting tasks with the closest deadlines. */
    val upNext: List<Waiting> get() = Missions.upNext(waiting, lastTicked)
    /** Everything waiting, in Up next's order. */
    val waitingInOrder: List<Waiting> get() = Missions.ordered(waiting, lastTicked)
    /** What is waiting in one mission, or in Someday for null. */
    fun waitingIn(missionId: String?): List<Waiting> = waitingInOrder.filter { it.missionId == missionId }
    /** A task's deadline as it reads: the earlier of its own and its mission's. */
    fun deadline(own: DateKey?, goalId: String?): DateKey? = Missions.deadline(own, goalId, goals)
    /** A mission's tasks done, of all of them. */
    fun progress(missionId: String): Pair<Int, Int> = Missions.progress(missionId, log, undated)
    /** The category a goal or mission sits under: a mission's parent, a category itself. */
    fun categoryOf(goalId: String?): Goal? = goal(goalId)?.let { if (it.isMission) goal(it.parentId) else it }
    /** A mission's tasks planned for today or later and not yet done, soonest first. */
    fun plannedTasks(missionId: String): List<Pair<OneOffTask, DateKey>> =
        log.dates.filter { it >= today }.flatMap { date ->
            log.day(date).oneOff.filter { it.goalId == missionId && log.doneOn[it.id] == null }.map { it to date }
        }
    /** A mission's tasks done, newest first, with the day each was done. */
    fun doneTasks(missionId: String): List<Pair<OneOffTask, DateKey>> =
        log.dates.flatMap { date ->
            log.day(date).oneOff.mapNotNull { t -> if (t.goalId == missionId) log.doneOn[t.id]?.let { t to it } else null }
        }.sortedByDescending { it.second }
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
        DayView(log.tasksOn(date), log.day(date).completed, goals, filter, missions = true)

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
