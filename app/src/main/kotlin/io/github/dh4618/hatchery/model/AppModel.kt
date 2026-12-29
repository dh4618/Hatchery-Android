package io.github.dh4618.hatchery.model

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.core.content.edit
import io.github.dh4618.hatchery.core.Backup
import io.github.dh4618.hatchery.core.DateKey
import io.github.dh4618.hatchery.core.Dates
import io.github.dh4618.hatchery.core.EmailSignIn
import io.github.dh4618.hatchery.core.Game
import io.github.dh4618.hatchery.core.Scenes
import io.github.dh4618.hatchery.core.Catalogue
import io.github.dh4618.hatchery.core.Goal
import io.github.dh4618.hatchery.core.GoalFilter
import io.github.dh4618.hatchery.core.Goals
import io.github.dh4618.hatchery.core.Ledger
import io.github.dh4618.hatchery.core.OneOffTask
import io.github.dh4618.hatchery.core.Preset
import io.github.dh4618.hatchery.core.RepeatingTask
import io.github.dh4618.hatchery.core.Records
import io.github.dh4618.hatchery.core.Reminders
import io.github.dh4618.hatchery.core.Snapshot
import io.github.dh4618.hatchery.core.Stage
import io.github.dh4618.hatchery.core.Sleep
import io.github.dh4618.hatchery.core.TaskForm
import io.github.dh4618.hatchery.core.TaskInstance
import io.github.dh4618.hatchery.core.of
import io.github.dh4618.hatchery.core.settlingDebt
import io.github.dh4618.hatchery.core.startingQuest
import io.github.dh4618.hatchery.core.claimingReward
import io.github.dh4618.hatchery.core.claimingBonus
import io.github.dh4618.hatchery.core.Quest
import io.github.dh4618.hatchery.core.acceptingGift
import io.github.dh4618.hatchery.core.Change
import io.github.dh4618.hatchery.core.Missions
import io.github.dh4618.hatchery.core.isMission
import io.github.dh4618.hatchery.core.MissionChest
import io.github.dh4618.hatchery.core.claimingMissionChest
import io.github.dh4618.hatchery.core.UndatedTask
import io.github.dh4618.hatchery.core.Waiting
import io.github.dh4618.hatchery.core.Write
import io.github.dh4618.hatchery.core.unplanned
import io.github.dh4618.hatchery.sync.AccountUser
import io.github.dh4618.hatchery.sync.Accounts
import io.github.dh4618.hatchery.sync.CloudStore
import io.github.dh4618.hatchery.ui.Lang
import io.github.dh4618.hatchery.ui.DateStyle
import io.github.dh4618.hatchery.ui.Language
import io.github.dh4618.hatchery.ui.Palette
import io.github.dh4618.hatchery.ui.ThemeId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.random.Random

enum class AppTab { DAY, MISSIONS, PET, STORE, PROGRESS }

/** The Missions tab's route to Someday; any other route is a mission's id. */
const val SOMEDAY = "~someday"

/** A category being made or changed: its name and icon. Its colour is the app's to give
 *  (Goals.freshColor), not chosen. */
data class CategoryDraft(
    val categoryId: String? = null,
    val name: String = "",
    val icon: String? = null,
    val id: String = UUID.randomUUID().toString(),
) {
    companion object {
        fun of(goal: Goal) = CategoryDraft(goal.id, goal.name, goal.icon)
    }
}

/** A mission being made or changed. */
data class MissionDraft(
    val missionId: String? = null,
    val name: String = "",
    val parentId: String? = null,
    val deadline: DateKey? = null,
    val id: String = UUID.randomUUID().toString(),
) {
    companion object {
        fun of(m: Goal) = MissionDraft(m.id, m.name, m.parentId, m.deadline)
    }
}

/** The task form, open: what it was opened with, and an identity of its own so opening it
 *  twice on the same task starts afresh. */
data class TaskDraft(val form: TaskForm, val id: String = UUID.randomUUID().toString())

enum class BackupSheet { EXPORT, RESTORE }

/** "Are you sure?" — the actions ask through this, and the screen shows it. */
class Confirmation(val message: String, val label: String, val destructive: Boolean, val action: () -> Unit)

/** A star on its way from a checkbox to the counter. */
class StarFlight(
    val from: Offset,
    val to: Offset,
    val start: Long,
    /** Whole-pixel hops, about one per 14 travelled: pixel art moved smoothly reads as an
     *  effect laid over the game rather than part of it. */
    val steps: Int,
    /** How high it is thrown: a flick for a tick near the counter, a lob from the bottom. */
    val lift: Float,
    val id: String = UUID.randomUUID().toString(),
    /** A bought egg on its way from the store to the Pet tab, rather than a star. */
    val egg: Boolean = false,
) {
    companion object {
        const val DURATION_MS = 580L
    }
}

/** Whether this phone is signed in to an account, as the screens show it. */
sealed interface AccountState {
    /** This build has no Firebase settings, so it keeps everything on the phone. */
    data object Unavailable : AccountState
    data object SignedOut : AccountState
    data class SignedIn(val user: AccountUser) : AccountState
}

/** What is on screen, and every change a person can make.
 *
 *  The screens read the snapshot, which is rebuilt whenever the store says something changed
 *  — a change made here, or, when signed in, one from another device. They never hold a copy.
 *  Every change goes through here to the store, and each one reads what is saved at that
 *  moment rather than what the screen last showed.
 *
 *  The store is the phone's while nobody is signed in, and the account's once someone is. The
 *  first sign-in on a phone that has been used moves what it holds into the account, so
 *  nothing done before signing in is lost. */
class AppModel(
    private val context: Context,
    /** The phone's own store, which is the store while nobody is signed in. */
    val local: LocalStore,
    val accounts: Accounts?,
    /** The time, in milliseconds. Screenshots hold it still, so a blink or a pet's sway never
     *  changes a picture. */
    val clock: () -> Long = System::currentTimeMillis,
) {
    private val prefs: SharedPreferences = context.getSharedPreferences("hatchery", Context.MODE_PRIVATE)
    private val scope: CoroutineScope = MainScope()

    var store: RecordStore = local
        private set
    private var cloud: CloudStore? = null

    /** Everything saved, as the screens read it. */
    var snapshot: Snapshot by mutableStateOf(Snapshot.empty)
        private set
    var account: AccountState by mutableStateOf(if (accounts == null) AccountState.Unavailable else AccountState.SignedOut)
        private set
    /** Signing in, out or deleting is under way. */
    var accountBusy by mutableStateOf(false)
    /** Why the last sign-in, sign-out or deletion did not go through. */
    var accountError: String? by mutableStateOf(null)
    /** Something to say about the account that is not a failure: a link has been emailed. */
    var accountNotice: String? by mutableStateOf(null)
    /** Signed in, and the phone's records are waiting for the account to load before they
     *  join it. */
    var joining by mutableStateOf(false)
        private set

    var today: DateKey by mutableStateOf(Dates.keyAt(clock() / 1000.0))
        private set
    private var tabChoice by mutableStateOf(AppTab.DAY)
    var tab: AppTab
        get() = tabChoice
        set(value) {
            // Each look into the room finds the pets somewhere new, as if they moved about while
            // you were away (Placement.scattered). The demo keeps them still, for its screenshots.
            // A pet asleep (Pets can sleep) hasn't moved, so it stays where it was.
            if (tabChoice == AppTab.PET && value != AppTab.PET) saveRoomSpots()
            if (value == AppTab.PET && tabChoice != AppTab.PET && !isDemo) {
                roomKeep = roomSpots.filterKeys { it in sleeping() }
                roomVisit = Random.nextInt().toUInt().coerceAtLeast(1u)
            }
            tabChoice = value
        }
    /** Which visit to the room this is: 0 is the even layout. */
    var roomVisit by mutableStateOf(0u)
        private set
    /** The pets that stay put on this visit, at their spots: those asleep when it began. */
    var roomKeep by mutableStateOf<Map<String, Double>>(emptyMap())
        private set
    /** Where each pet stood when the room was last drawn, as a share of its width: written by the
     *  room itself, so not watched, and kept between launches. */
    var roomSpots: Map<String, Double> = loadRoomSpots()

    /** The hatched pets asleep right now, with Pets can sleep on. */
    private fun sleeping(): Set<String> {
        if (!petsSleep) return emptySet()
        return World(snapshot, today).game.residents
            .filter { it.stage != Stage.EGG && Sleep.isAsleep(it.species, it.stage, hour) }.map { it.id }.toSet()
    }

    private fun loadRoomSpots(): Map<String, Double> =
        prefs.getString(ROOM_SPOTS_KEY, null).orEmpty().split(";").mapNotNull { pair ->
            val (id, x) = pair.split("=").takeIf { it.size == 2 } ?: return@mapNotNull null
            x.toDoubleOrNull()?.let { id to it }
        }.toMap()

    private fun saveRoomSpots() {
        if (isDemo || keepChoices) return
        prefs.edit { putString(ROOM_SPOTS_KEY, roomSpots.entries.joinToString(";") { "${it.key}=${it.value}" }) }
    }
    var selectedDate: DateKey by mutableStateOf(today)
    var goalFilter: GoalFilter? by mutableStateOf(null)
    var showCalendar by mutableStateOf(false)
    private var settingsOpen by mutableStateOf(false)
    var showSettings: Boolean
        get() = settingsOpen
        // Settings opens on its list each time, with nothing half-done in it.
        set(value) {
            settingsOpen = value
            if (!value) settingsPath = emptyList()
        }
    /** The goals open in Settings, by id; Goals.NO_GOAL_ID for "Others". */
    var settingsPath: List<String> by mutableStateOf(emptyList())
    var taskDraft: TaskDraft? by mutableStateOf(null)
    /** A waiting task whose plan sheet is open. */
    var planning: Waiting? by mutableStateOf(null)
    /** A mission being made or changed. */
    var editingMission: MissionDraft? by mutableStateOf(null)
    /** A category being made or changed. */
    var editingCategory: CategoryDraft? by mutableStateOf(null)
    /** What the Plans tab has open: a mission's or a category's id, `SOMEDAY`,
     *  `Goals.NO_GOAL_ID` for Others, or null for the list. Kept
     *  here, so it is as you left it when you come back from another tab. */
    var missionRoute: String? by mutableStateOf(null)
    var confirm: Confirmation? by mutableStateOf(null)
    var backup: BackupSheet? by mutableStateOf(null)
    /** Why the last change was not saved, until one is. */
    var saveError: String? by mutableStateOf(null)

    private var themeChoice by mutableStateOf(ThemeId.of(prefs.getString(THEME_KEY, null)) ?: ThemeId.fallback)
    private var themeByTimeChoice by mutableStateOf(prefs.getBoolean(THEME_BY_TIME_KEY, false))
    private var petsSleepChoice by mutableStateOf(prefs.getBoolean(PETS_SLEEP_KEY, false))
    private var streakReminderChoice by mutableStateOf(prefs.getBoolean(STREAK_REMINDER_KEY, false))
    private var planDayChoice by mutableStateOf(prefs.getBoolean(PLAN_DAY_KEY, true))
    private var deadlineReminderChoice by mutableStateOf(prefs.getBoolean(DEADLINE_REMINDER_KEY, true))
    private var sundayNudgeChoice by mutableStateOf(prefs.getBoolean(SUNDAY_NUDGE_KEY, false))
    /** The day the pet's note was put away with Later: it stays away until tomorrow. */
    var noteLaterDay: DateKey? by mutableStateOf(prefs.getString(NOTE_LATER_KEY, null))
        private set
    /** Plan today is open. */
    var showPlanDay by mutableStateOf(false)
    /** The made-up week (Demo): Plan today opens only when the demo asks. */
    internal var isDemo = false
    private var languageChoice by mutableStateOf(Language.of(prefs.getString(LANGUAGE_KEY, null)) ?: Language.fallback)
    private var dateStyleChoice by mutableStateOf(DateStyle.of(prefs.getString(DATE_STYLE_KEY, null)) ?: DateStyle.NAMED)
    /** Set from the demo's launch: shown, never written down. */
    private var keepChoices = false

    /** The hour now, by the phone's clock: what the time-of-day theme and the reminders go by.
     *  Kept up to date by refreshToday, which the screen calls each minute. */
    var hour by mutableIntStateOf(hourAt(clock()))
        private set

    /** The theme on screen: the one chosen, or with the time of day if that is on. Setting it
     *  sets the one chosen. */
    var theme: ThemeId
        get() = if (themeByTime) ThemeId.forHour(hour) else themeChoice
        set(value) {
            themeChoice = value
            if (!keepChoices) prefs.edit { putString(THEME_KEY, value.raw) }
        }

    /** The theme picked by hand, kept while the time of day decides, for when it stops. */
    val chosenTheme: ThemeId get() = themeChoice

    /** Light by day and dark by night, by the phone's clock (ThemeId.forHour). */
    var themeByTime: Boolean
        get() = themeByTimeChoice
        set(value) {
            themeByTimeChoice = value
            if (!keepChoices) prefs.edit { putBoolean(THEME_BY_TIME_KEY, value) }
        }

    /** Pets sleep through their sleeping hours (Sleep in core) when this is on. */
    var petsSleep: Boolean
        get() = petsSleepChoice
        set(value) {
            petsSleepChoice = value
            if (!keepChoices) prefs.edit { putBoolean(PETS_SLEEP_KEY, value) }
        }

    /** Plan today, the first time the app opens each morning (Missions.planToday). On to start
     *  with. */
    var planDay: Boolean
        get() = planDayChoice
        set(value) {
            planDayChoice = value
            if (!keepChoices) prefs.edit { putBoolean(PLAN_DAY_KEY, value) }
        }

    // ---- notifications ----

    /** The 3pm streak reminder (Reminders.nextStreak). Turning it on asks the phone first, from
     *  the Notifications page; refused, it stays off and the page says where to change that. */
    val streakReminder: Boolean get() = streakReminderChoice
    /** The phone has said no to notifications from the app. */
    var notificationsDenied by mutableStateOf(false)
        private set

    /** On only with the phone's leave: `permitted` is what the permission asked for came back as. */
    fun setStreakReminder(on: Boolean, permitted: Boolean = StreakAlarm.permitted(context)) {
        val value = on && permitted
        notificationsDenied = on && !permitted
        streakReminderChoice = value
        prefs.edit { putBoolean(STREAK_REMINDER_KEY, value) }
        scheduleReminders()
    }

    /** The morning reminder of what is due (Reminders.nextDeadline). On to start with; it
     *  is posted only once the phone lets the app notify. */
    val deadlineReminder: Boolean get() = deadlineReminderChoice
    /** The Sunday evening nudge to plan the week (Reminders.nextSunday). Off to start with. */
    val sundayNudge: Boolean get() = sundayNudgeChoice

    fun setDeadlineReminder(on: Boolean, permitted: Boolean = StreakAlarm.permitted(context)) {
        notificationsDenied = on && !permitted
        deadlineReminderChoice = on
        prefs.edit { putBoolean(DEADLINE_REMINDER_KEY, on) }
        scheduleReminders()
    }

    fun setSundayNudge(on: Boolean, permitted: Boolean = StreakAlarm.permitted(context)) {
        val value = on && permitted
        notificationsDenied = on && !permitted
        sundayNudgeChoice = value
        prefs.edit { putBoolean(SUNDAY_NUDGE_KEY, value) }
        scheduleReminders()
    }

    /** Whether the phone still lets the app notify, for the Notifications page to say so. */
    fun checkNotificationPermission() {
        notificationsDenied = (streakReminder || deadlineReminder || sundayNudge) && !StreakAlarm.permitted(context)
    }

    /** Leaves the one streak reminder the log calls for waiting with the phone, replacing any
     *  left before: asked again on every change, so ticking something moves it to tomorrow. */
    fun scheduleReminders() {
        if (keepChoices) return
        scheduleMissionReminders()
        val next = if (streakReminder) Reminders.nextStreak(snapshot.days, today, hour) else null
        if (next == null) {
            StreakAlarm.cancel(context)
            return
        }
        val l = lang
        StreakAlarm.schedule(
            context, epochAt(next.day, Reminders.STREAK_HOUR), l.t("notify.streakTitle"),
            if (next.streak == 1) l.t("notify.streakBodyOne") else l.t("notify.streakBody", next.streak),
            l.t("notify.streak"),
        )
    }

    private fun epochAt(day: DateKey, hour: Int): Long =
        java.time.LocalDate.parse(day).atTime(hour, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** The deadline reminder and the Sunday nudge, like the streak's: one of each left
     *  waiting, replaced on every change. */
    private fun scheduleMissionReminders() {
        val w = World(snapshot, today)
        val l = lang
        val next = if (deadlineReminder) Reminders.nextDeadline(w.log, w.undated, w.goals, hour) else null
        if (next == null) {
            StreakAlarm.cancel(context, StreakAlarm.DEADLINE)
        } else {
            val lines = ArrayList<String>()
            next.tasks.firstOrNull()?.let { first ->
                lines += if (next.tasks.size == 1) l.t("notify.dueOne", mapOf("name" to first))
                else l.t("notify.dueMany", mapOf("name" to first, "more" to "${next.tasks.size - 1}", "total" to "${next.tasks.size}"))
            }
            for (m in next.missions) lines += l.t("notify.missionBody", mapOf("name" to m.name, "date" to l.shortDate(m.deadline), "n" to "${m.left}"))
            StreakAlarm.schedule(
                context, epochAt(next.day, Reminders.DEADLINE_HOUR),
                l.t(if (next.tasks.isEmpty()) "notify.missionTitle" else "notify.dueTitle"), lines.joinToString("\n"),
                l.t("notify.deadlines"), StreakAlarm.DEADLINE,
            )
        }
        if (sundayNudge && w.waiting.isNotEmpty()) {
            StreakAlarm.schedule(
                context, epochAt(Reminders.nextSunday(today, hour), Reminders.SUNDAY_HOUR),
                l.t("notify.sundayTitle"), l.t("notify.sundayBody", mapOf("n" to "${w.waiting.size}")),
                l.t("notify.sunday"), StreakAlarm.SUNDAY,
            )
        } else {
            StreakAlarm.cancel(context, StreakAlarm.SUNDAY)
        }
    }

    /** How dates are written (DateStyle). "31 Jan 2027" to start with. */
    var dateStyle: DateStyle
        get() = dateStyleChoice
        set(value) {
            dateStyleChoice = value
            if (!keepChoices) prefs.edit { putString(DATE_STYLE_KEY, value.raw) }
        }

    var language: Language
        get() = languageChoice
        set(value) {
            languageChoice = value
            if (!keepChoices) prefs.edit { putString(LANGUAGE_KEY, value.raw) }
        }

    val flights = mutableStateListOf<StarFlight>()
    /** Where the star counter is on screen, which is where every star is aimed. */
    var counterCenter: Offset? by mutableStateOf(null)
    /** Bumped as each star lands, so the counter can squeeze. */
    var landings by mutableIntStateOf(0)
        private set
    /** Where a bought egg lands: the Pet tab's icon. */
    var petTabCenter: Offset? by mutableStateOf(null)
    /** Counts eggs landing on the Pet tab, which bounces for each. */
    var eggLandings by mutableIntStateOf(0)
        private set
    /** Counts eggs bought, so the store card can say where the last one went. */
    var eggsBought by mutableIntStateOf(0)
        private set
    /** When the last egg was bought, so its note shows only for a few seconds after. */
    var eggBoughtAt = 0L
        private set

    val lang: Lang get() = Lang(language, dateStyle)
    val palette: Palette get() = theme.palette

    init {
        local.onChange = { storeChanged(local) }
        refresh()
        local.unreadable?.let { saveError = lang.t("error.saveFailedApp", mapOf("detail" to it)) }
        accounts?.listen { user -> signedIn(user) }
    }

    /** Which device this is: a name for its copy of the hatchery in the account. Made up once,
     *  and kept for as long as the app is installed. */
    val deviceId: String
        get() = prefs.getString(DEVICE_KEY, null) ?: UUID.randomUUID().toString().lowercase().also {
            prefs.edit { putString(DEVICE_KEY, it) }
        }

    fun refresh() {
        snapshot = Snapshot.of(store.records)
        settleStars()
        scheduleReminders()
        offerPlanDay()
    }

    /** Starting the daily quest (and, on a new account, the baseline), and letting off a task
     *  from before the quest unticked after its star was spent. Checked on every change rather
     *  than on the untick, so it is caught however it came about — a goal's page, another
     *  device, a backup. Saving changes the store again, and the second look finds nothing to
     *  do. Not while the account is still arriving: a hatchery read before its ticks would start
     *  from the wrong history. */
    private fun settleStars() {
        if (!store.isComplete) return
        val w = World(snapshot, today)
        if (w.game.missionsFrom == null) { perform { convertToMissions(w) }; return }
        // Once: every category's colour written down as it is now, so none moves again.
        val unwritten = Goals.unwritten(w.goals)
        if (unwritten.isNotEmpty()) {
            perform { store.apply { r -> all(r, *unwritten.map { g -> { x: Records -> Ledger.saveGoal(x, g) } }.toTypedArray()) } }
            return
        }
        w.game.startingQuest(snapshot.days, today)?.let { next -> perform { saveGame(next) }; return }
        w.game.settlingDebt(w.total)?.let { next -> perform { saveGame(next) } }
    }

    /** Whether the account has fully arrived: until it has, a reward that looks waiting may
     *  only be one whose claim hasn't been read yet. */
    val isStoreComplete: Boolean get() = store.isComplete

    /** Only the store in use redraws the screens: the phone's store still changes while a
     *  sign-in is joining it to the account, and the account's changes before then are not
     *  yet what is shown. */
    private fun storeChanged(changed: RecordStore) {
        if (changed === store) refresh()
    }

    /** What is saved right now. */
    internal fun world(): World = World(Snapshot.of(store.records), today)

    /** Midnight, or coming back to the app on another day. If you were looking at today, you
     *  still are. */
    /** The hour moves on too, for the time-of-day theme and the reminders. */
    fun refreshToday() {
        val h = hourAt(clock())
        if (h != hour) { hour = h; offerPlanDay() }
        val key = Dates.keyAt(clock() / 1000.0)
        if (key == today) return
        if (selectedDate == today) selectedDate = key
        today = key
        scheduleReminders()
        offerPlanDay()
    }

    // ---- the don't-forget extras ----

    /** Plan today opens the first time the app is open each day from 5am, if anything is
     *  missed, due soon or waiting long — once a day at most, and not while the account is still
     *  arriving. */
    private fun offerPlanDay() {
        if (!planDay || !store.isComplete || hour < 5 || keepChoices || isDemo || showPlanDay) return
        if (prefs.getString(PLAN_DAY_SHOWN_KEY, null) == today) return
        if (!World(snapshot, today).planToday.show) return
        prefs.edit { putString(PLAN_DAY_SHOWN_KEY, today) }
        showPlanDay = true
    }

    /** Plan today's "Add to today": each ticked task onto today. */
    fun planAll(items: List<Waiting>) {
        for (item in items) plan(item, today)
        showPlanDay = false
    }

    /** The pet's note, put away until tomorrow. */
    fun noteLater() {
        noteLaterDay = today
        if (!keepChoices) prefs.edit { putString(NOTE_LATER_KEY, today) }
    }

    /** A finished mission's chest: its stars thrown to the counter, as a reward's are. */
    fun collect(chest: MissionChest, from: Offset?) {
        play { game, _ -> game.claimingMissionChest(chest) }
        if (from != null) repeat(chest.stars) { launchStar(from, it * 140L) }
    }

    /** Writes down anything the rules brought up to date on reading — an old save's growth,
     *  folded in once. */
    fun settle() = perform {
        val w = world()
        if (w.game != w.snapshot.game) saveGame(w.game)
        settleStars()
    }

    /** For the demo: what it shows, chosen at launch and not written down. */
    fun showOnly(theme: ThemeId?, language: Language?) {
        keepChoices = true
        theme?.let { themeChoice = it }
        language?.let { languageChoice = it }
    }

    /** For the demo's screenshots: the account section as it looks signed out, with no account
     *  behind it, so its buttons do nothing. */
    fun showSignedOut() {
        account = AccountState.SignedOut
    }

    private inline fun perform(work: () -> Unit) {
        try {
            work()
            saveError = null
        } catch (e: Exception) {
            saveError = lang.t("error.saveFailedApp", mapOf("detail" to (e.message ?: e.toString())))
        }
    }

    private fun ask(message: String, label: String? = null, destructive: Boolean = true, action: () -> Unit) {
        confirm = Confirmation(message, label ?: lang.t("common.delete"), destructive, action)
    }

    private fun newId(): String = UUID.randomUUID().toString().lowercase()
    private fun nowSeconds(): Double = clock() / 1000.0
    private fun saveGame(game: Game) = store.apply { Ledger.saveGame(it, game, deviceId, nowSeconds()) }

    // ---- the task form ----

    fun openAddTask(goalId: String? = null, repeats: Boolean = false, presetMode: Boolean = false, date: DateKey? = null, noDay: Boolean = false) {
        taskDraft = TaskDraft(TaskForm.adding(goalId, repeats, presetMode, date = date ?: selectedDate, today = today, noDay = noDay))
    }

    /** A task with no day, in the form. */
    fun openEdit(undated: UndatedTask) {
        taskDraft = TaskDraft(TaskForm.editing(undated, today))
    }

    fun openEdit(task: TaskInstance, presetMode: Boolean = false, date: DateKey? = null) {
        taskDraft = TaskDraft(TaskForm.editing(task, presetMode, date ?: selectedDate))
    }

    fun openEdit(repeat: RepeatingTask) {
        taskDraft = TaskDraft(TaskForm.editing(repeat, today))
    }

    fun openEdit(preset: Preset) {
        taskDraft = TaskDraft(TaskForm.editing(preset, today))
    }

    /** Saves what the form says. False when it is not fit to save, so the form stays open. */
    fun save(form: TaskForm): Boolean {
        val outcome = form.outcome(today, ::newId) ?: return false
        var saved = false
        perform {
            when (outcome) {
                is TaskForm.Outcome.Repeating -> store.apply { Ledger.saveRepeat(it, outcome.task) }
                is TaskForm.Outcome.OfPreset -> store.apply { Ledger.savePreset(it, outcome.preset) }
                is TaskForm.Outcome.Task -> {
                    // Given a day in the form: off its list too.
                    store.apply { r ->
                        all(r, { Ledger.saveTask(it, outcome.task, outcome.on) },
                            { if (it.undated.any { u -> u.value.id == outcome.task.id }) Ledger.deleteUndated(it, outcome.task.id) else Change(it, emptyList()) })
                    }
                    outcome.alsoPreset?.let { p -> store.apply { Ledger.savePreset(it, p) } }
                }
                is TaskForm.Outcome.Undated -> store.apply { r ->
                    // Given no day in the form: off the day it was on.
                    all(r, { if (it.tasks.any { t -> t.task.id == outcome.task.id }) Ledger.deleteTask(it, outcome.task.id) else Change(it, emptyList()) },
                        { Ledger.saveUndated(it, outcome.task) })
                }
            }
            saved = true
        }
        if (saved && form.deadline.isNotEmpty()) askForDeadlineReminders()
        return saved
    }

    /** The phone's leave to post deadline reminders, which are on to start with: asked the first
     *  time a deadline is set, once, since Android asks only while the app is open and Hatchery
     *  otherwise asks only from the Notifications page. The question itself is put from the app's
     *  root (AppShell), so it survives the form closing. */
    var askingNotifications by mutableStateOf(false)

    internal fun askForDeadlineReminders(permitted: Boolean = StreakAlarm.permitted(context)) {
        if (!deadlineReminder || permitted || !StreakAlarm.needsAsking || keepChoices || isDemo) return
        if (prefs.getBoolean(ASKED_DEADLINES_KEY, false)) return
        prefs.edit { putBoolean(ASKED_DEADLINES_KEY, true) }
        askingNotifications = true
    }

    /** What the phone said. Refused, deadline reminders stay on but can't be posted, and the
     *  Notifications page says where to change that. */
    fun answeredNotifications(granted: Boolean) {
        askingNotifications = false
        if (granted) scheduleReminders()
    }

    // ---- tasks ----

    /** Ticks or unticks, the tick remembering today — the day its star counts toward under the
     *  daily limit. Only a completion that earns a star flies one: unticking is a correction,
     *  and animating an undo would celebrate the wrong thing; and once today's limit is reached
     *  a tick earns nothing. */
    fun toggle(taskId: String, date: DateKey, from: Offset? = null) = perform {
        val w = world()
        val wasDone = w.log.isDone(date, taskId)
        // Unticking a step of an achieved goal means it was not achieved after all. The date
        // is a record, so it never disappears without asking.
        if (wasDone) {
            val task = w.log.tasksOn(date).firstOrNull { it.id == taskId }
                ?: w.log.day(date).oneOff.firstOrNull { it.id == taskId }?.let { TaskInstance.of(it) }
            val goal = w.goal(task?.goalId)
            val achieved = goal?.achievedDate
            if (goal != null && achieved != null) {
                ask(
                    lang.t("goal.reopenConfirm", mapOf("goal" to goal.name, "date" to lang.shortDate(achieved))),
                    label = lang.t("goal.reopen"), destructive = false,
                ) {
                    perform {
                        store.apply { Ledger.saveGoal(it, goal.copy(achievedDate = null)) }
                        store.apply { Ledger.setDone(it, false, taskId, date, nowSeconds()) }
                    }
                }
                return@perform
            }
        }
        // A tick earns no star of its own: it moves the daily quest on, and a milestone it
        // reaches is collected in a banner.
        hold(taskId, wasDone)
        store.apply { Ledger.setDone(it, !wasDone, taskId, date, nowSeconds(), if (wasDone) null else today) }
    }

    /** Tasks just ticked or unticked, with whether they were done before: they keep their
     *  place on the day for a moment (DayView), so the row doesn't jump from under the finger. */
    val holding = mutableStateMapOf<String, Boolean>()
    private val holdUntil = HashMap<String, Long>()

    private fun hold(taskId: String, wasDone: Boolean) {
        if (taskId !in holding) holding[taskId] = wasDone
        val until = clock() + HOLD_MS
        holdUntil[taskId] = until
        scope.launch {
            delay(HOLD_MS)
            if (holdUntil[taskId] == until) {
                holding.remove(taskId)
                holdUntil.remove(taskId)
            }
        }
    }

    fun skip(repeatId: String, date: DateKey) = perform { store.apply { Ledger.skip(it, repeatId, date) } }

    /** Ends the repeat the day before, so it is gone from the day you stopped it on and stays
     *  in the history of every day before. */
    fun stopRepeating(repeatId: String, date: DateKey) {
        val r = store.records.repeats.firstOrNull { it.value.id == repeatId }?.value ?: return
        perform { store.apply { Ledger.saveRepeat(it, r.copy(endDate = Dates.addDays(date, -1))) } }
        offerUndo(r.name, "undo.stopped") { store.apply { Ledger.saveRepeat(it, r) } }
    }

    /** Deletes a repeat at once, and offers to put it back as it was. Its ticks stay either way. */
    fun deleteRepeat(repeatId: String) {
        val r = store.records.repeats.firstOrNull { it.value.id == repeatId }?.value ?: return
        perform { store.apply { Ledger.deleteRepeat(it, repeatId) } }
        offerUndo(r.name) { store.apply { Ledger.saveRepeat(it, r) } }
    }

    /** From the day it is stored on, which for a carried task is not the day it is shown. */
    /** Deletes a task at once, and offers to put it back: on its day again, ticked if it was. */
    fun deleteTask(taskId: String) {
        val r = store.records
        val stored = r.tasks.firstOrNull { it.task.id == taskId }
        val tick = stored?.let { s -> r.ticks.firstOrNull { it.date == s.date && it.taskId == taskId } }
        perform { store.apply { Ledger.deleteTask(it, taskId) } }
        if (stored != null) offerUndo(stored.task.name) {
            store.apply { r2 ->
                val put = Ledger.saveTask(r2, stored.task, stored.date)
                if (tick == null) put
                else Ledger.setDone(put.records, tick.done, taskId, tick.date, tick.at, tick.on).let { Change(it.records, put.writes + it.writes) }
            }
        }
    }

    fun deletePreset(presetId: String) {
        val preset = store.records.presets.firstOrNull { it.value.id == presetId }?.value
        perform { store.apply { Ledger.deletePreset(it, presetId) } }
        if (preset != null) offerUndo(preset.name) { store.apply { Ledger.savePreset(it, preset) } }
    }

    // ---- undo ----

    /** A delete that can still be taken back, offered at the foot of the screen for a moment. */
    class Undo(val message: String, val restore: () -> Unit) {
        val id: String = UUID.randomUUID().toString()
    }

    var undo: Undo? by mutableStateOf(null)

    private fun offerUndo(name: String, message: String = "undo.deleted", restore: () -> Unit) {
        undo = Undo(lang.t(message, mapOf("name" to name)), restore)
    }

    /** Puts back what was just deleted. */
    fun takeBack() {
        val u = undo ?: return
        undo = null
        perform { u.restore() }
    }

    fun togglePreset(task: OneOffTask) = perform {
        val match = world().matchingPreset(task)
        if (match != null) {
            store.apply { Ledger.deletePreset(it, match.id) }
        } else {
            store.apply { Ledger.savePreset(it, Preset(newId(), task.name, task.time, task.goalId)) }
        }
    }

    /** The whole workflow for a template with no schedule, so it gets one tap. */
    fun addToToday(preset: Preset) = perform {
        store.apply { Ledger.saveTask(it, OneOffTask(newId(), preset.name, preset.time, preset.goalId, preset.carryOver), today) }
    }

    // ---- missions and Someday ----

    /** Several edits as one change, so a store writes them together and redraws once. */
    private fun all(r: Records, vararg edits: (Records) -> Change): Change {
        var next = r
        val writes = ArrayList<Write>()
        for (edit in edits) {
            val c = edit(next)
            next = c.records
            writes += c.writes
        }
        return Change(next, writes)
    }

    /** Plans a waiting task for a day: an undated one moves off its list onto the day; one whose
     *  day passed moves to the new day. */
    fun plan(item: Waiting, date: DateKey) = perform {
        val w = world()
        val undated = w.undated.firstOrNull { it.id == item.id }
        if (undated != null) {
            store.apply { r -> all(r, { Ledger.saveTask(it, undated.plannedOn(date), date) }, { Ledger.deleteUndated(it, undated.id) }) }
        } else {
            val stored = item.storedOn ?: return@perform
            val task = w.log.day(stored).oneOff.firstOrNull { it.id == item.id } ?: return@perform
            // A mission's task keeps how long it has waited; any other task moved to another day
            // stays an ordinary task on that day.
            val keep = if (w.goal(task.goalId)?.isMission == true) task.addedOn ?: stored else task.addedOn
            store.apply { Ledger.saveTask(it, task.copy(addedOn = keep), date) }
        }
    }

    /** Takes a task off its day and back to its list ("No day"). */
    fun unplan(taskId: String) = perform {
        val task = world().snapshot.days.values.firstNotNullOfOrNull { d -> d.oneOff.firstOrNull { it.id == taskId } } ?: return@perform
        store.apply { r -> all(r, { Ledger.saveUndated(it, task.unplanned(today)) }, { Ledger.deleteTask(it, taskId) }) }
    }

    /** Ticks a waiting task straight from its list: done today, though it was never one of
     *  today's tasks, so it counts for the daily quest and the streak but not the chest. */
    fun tickFromList(item: Waiting) = perform {
        val w = world()
        val undated = w.undated.firstOrNull { it.id == item.id }
        val task = undated?.doneFromList(today) ?: run {
            val stored = item.storedOn ?: return@perform
            val t = w.log.day(stored).oneOff.firstOrNull { it.id == item.id } ?: return@perform
            t.copy(fromList = true, addedOn = t.addedOn ?: stored)
        }
        store.apply { r ->
            all(r, { Ledger.saveTask(it, task, today) },
                { if (undated != null) Ledger.deleteUndated(it, undated.id) else Change(it, emptyList()) },
                { Ledger.setDone(it, true, item.id, today, nowSeconds(), today) })
        }
    }

    /** Moves a keep-until-complete task off the days to a mission's list, or Someday for null:
     *  the nudge on a task carried for a week. */
    fun moveToList(taskId: String, missionId: String?) = perform {
        val w = world()
        val (date, task) = w.log.dates.firstNotNullOfOrNull { d -> w.log.day(d).oneOff.firstOrNull { it.id == taskId }?.let { d to it } } ?: return@perform
        var undated = task.unplanned(today).copy(addedOn = task.addedOn ?: date)
        if (missionId != null) undated = undated.copy(goalId = missionId)
        store.apply { r -> all(r, { Ledger.saveUndated(it, undated) }, { Ledger.deleteTask(it, taskId) }) }
    }

    fun deleteUndated(id: String) {
        val task = store.records.undated.firstOrNull { it.value.id == id }?.value
        perform { store.apply { Ledger.deleteUndated(it, id) } }
        if (task != null) offerUndo(task.name) { store.apply { Ledger.saveUndated(it, task) } }
    }

    /** Puts a one-off task, on a day or waiting, into a mission, or takes it out with null. Taken
     *  out, it stays in the mission's category. It keeps its day, or keeps waiting, as it was:
     *  out of a mission, a task with no day waits in Someday. */
    fun setMission(taskId: String, missionId: String?) = perform {
        val w = world()
        fun goal(current: String?): String? = missionId ?: w.goal(current)?.takeIf { it.isMission }?.parentId ?: current
        val dated = w.log.dates.firstNotNullOfOrNull { d -> w.log.day(d).oneOff.firstOrNull { it.id == taskId }?.let { d to it } }
        if (dated != null) {
            val (date, task) = dated
            store.apply { Ledger.saveTask(it, task.copy(goalId = goal(task.goalId)), date) }
            return@perform
        }
        val waiting = w.undated.firstOrNull { it.id == taskId } ?: return@perform
        store.apply { Ledger.saveUndated(it, waiting.copy(goalId = goal(waiting.goalId))) }
    }

    /** Saves a mission from its sheet. False when it is not fit to save. */
    fun saveMission(draft: MissionDraft): Boolean {
        val name = draft.name.trim()
        if (name.isEmpty()) return false
        val id = draft.missionId
        if (id != null) {
            changeGoal(id) { it.copy(name = name, parentId = draft.parentId, deadline = draft.deadline) }
        } else {
            val made = newId()
            perform { store.apply { Ledger.saveGoal(it, Goal(made, name, "project", parentId = draft.parentId, deadline = draft.deadline)) } }
            // A new mission opens on its page, where its first task is asked for.
            tab = AppTab.MISSIONS
            missionRoute = made
        }
        if (draft.deadline != null) askForDeadlineReminders()
        return true
    }

    /** A mission and everything waiting in it go; tasks done stay in the history, under no
     *  category. */
    fun deleteMission(id: String, then: () -> Unit) {
        val mission = world().goal(id) ?: return
        ask(lang.t("mission.deleteConfirm", mapOf("name" to mission.name))) {
            perform {
                val waiting = world().undated.filter { it.goalId == id }
                store.apply { r ->
                    all(r, *(waiting.map { u -> { x: Records -> Ledger.deleteUndated(x, u.id) } } + listOf({ x: Records -> Ledger.deleteGoal(x, id) })).toTypedArray())
                }
            }
            then()
        }
    }

    /** Once per account: achievable goals become missions (Missions.converting), and the
     *  hatchery remembers the day, so no phone does it again — later keep-until-complete tasks
     *  of missions stay as they are made. One change, written together. */
    private fun convertToMissions(w: World) {
        val c = Missions.converting(w.snapshot.days, w.recurring, w.presets, w.goals, today)
        val edits = ArrayList<(Records) -> Change>()
        for (r in c.repeats) edits += { x -> Ledger.saveRepeat(x, r) }
        for (u in c.undated) edits += { x -> Ledger.saveUndated(x, u) }
        for (t in c.removedTasks) edits += { x -> Ledger.deleteTask(x, t.taskId) }
        for (p in c.removedPresets) edits += { x -> Ledger.deletePreset(x, p) }
        edits += { x -> Ledger.saveGame(x, w.game.copy(missionsFrom = today), deviceId, nowSeconds()) }
        store.apply { r -> all(r, *edits.toTypedArray()) }
    }

    // ---- goals ----

    private fun changeGoal(id: String, change: (Goal) -> Goal) = perform {
        val goal = world().goal(id) ?: return@perform
        store.apply { Ledger.saveGoal(it, change(goal)) }
    }

    /** False when there is no name, so the field stays open. */
    fun addGoal(name: String, kind: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false
        perform { store.apply { Ledger.saveGoal(it, Goal(newId(), trimmed, kind)) } }
        return true
    }

    fun newCategory(name: String = ""): CategoryDraft = CategoryDraft(name = name)

    /** Saves a category from its sheet: its id, or null when it is not fit to save. */
    fun saveCategory(draft: CategoryDraft): String? {
        val name = draft.name.trim()
        if (name.isEmpty()) return null
        val id = draft.categoryId
        if (id != null) {
            changeGoal(id) { it.copy(name = name, icon = draft.icon) }
            return id
        }
        // The colour fewest categories wear, so they stay apart.
        val made = newId()
        val color = Goals.freshColor(world().goals)
        perform { store.apply { Ledger.saveGoal(it, Goal(made, name, "ongoing", icon = draft.icon, color = color)) } }
        return made
    }

    /** A category made from inside a form, by its name alone: its id, or null for no name. */
    fun addCategory(name: String): String? = saveCategory(newCategory(name))

    fun rename(goalId: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        changeGoal(goalId) { it.copy(name = trimmed) }
    }

    /** The same icon again clears it, so a goal can always go back to its dot. */
    fun setIcon(goalId: String, icon: String) = changeGoal(goalId) { it.copy(icon = if (it.icon == icon) null else icon) }

    /** Dropping back to ongoing clears the achievement: there is nothing to achieve. */
    fun setKind(goalId: String, kind: String) = changeGoal(goalId) {
        it.copy(kind = kind, achievedDate = if (kind != "project") null else it.achievedDate)
    }

    fun achieve(goalId: String) = changeGoal(goalId) { it.copy(achievedDate = today) }
    fun reopen(goalId: String) = changeGoal(goalId) { it.copy(achievedDate = null) }

    fun deleteGoal(goalId: String) = ask(lang.t("manage.goalDeleteConfirm")) {
        perform { store.apply { Ledger.deleteGoal(it, goalId) } }
        if (missionRoute == goalId) missionRoute = null
        // Otherwise the filter points at nothing, leaving an empty day with no pill to switch
        // it off.
        if (goalFilter == GoalFilter.OfGoal(goalId)) goalFilter = null
    }

    // ---- the hatchery ----
    //
    // Each rule returns null when it cannot — no stars, nothing to feed, already grown — and
    // the button is off for the same reasons, so a null is simply not saved.

    private fun play(move: (Game, Int) -> Game?) = perform {
        val w = world()
        move(w.game, w.total)?.let { saveGame(it) }
    }

    // ---- the daily quest ----

    /** The daily quest, opened from the star counter. */
    var showQuest by mutableStateOf(false)
    /** The album (AlbumScreen), over whichever tab is open. */
    var showAlbum by mutableStateOf(false)

    /** Collect a reward: its stars are thrown from the Collect button to the counter, one after
     *  another, and the claim is written at once — the counter holds the stars in the air back,
     *  so the number still goes up as each lands. */
    fun collect(reward: Quest.Reward, from: Offset?) {
        val days = snapshot.days
        play { game, _ -> game.claimingReward(days, today, reward.date, reward.at) }
        if (from != null) repeat(reward.stars) { launchStar(from, it * 140L) }
    }

    /** Today's all-done bonus. */
    fun collectBonus(from: Offset?) {
        val allDone = World(snapshot, today).allDone
        play { game, _ -> game.claimingBonus(today, allDone) }
        if (from != null) repeat(Quest.BONUS_STARS) { launchStar(from, it * 140L) }
    }

    /** Taking in a hidden achievement's egg. */
    fun acceptGift(id: String, from: Offset? = null) {
        play { game, _ -> game.acceptingGift(id, newId(), world().facts) }
        if (id != Game.STARTER_GIFT) return
        // The first blind box goes where every bought one does.
        val to = petTabCenter
        if (from != null && to != null) launchFlight(from, to, egg = true)
    }

    /** Buys an egg, and throws it from `from` (the store's egg) to the Pet tab, where it goes. */
    fun buyEgg(from: Offset? = null) {
        val before = world().game.eggsLeft
        play { game, total -> game.buyingEgg(total, newId()) }
        if (world().game.eggsLeft >= before) return
        eggBoughtAt = clock()
        eggsBought += 1
        newBox = true
        val to = petTabCenter
        if (from != null && to != null) launchFlight(from, to, egg = true)
    }
    fun buyItem(itemId: String) {
        play { game, total -> game.buyingItem(itemId, total) }
        if (world().game.isOwned(itemId)) {
            bought = Bought(itemId, clock())
            unseen = Unseen(itemId, Catalogue.item(itemId)?.scene ?: Scenes.LIVING_ROOM, isRoom = false)
        }
    }

    /** A room or decoration bought and not yet seen on the Pet tab, which has a dot until it is. */
    data class Unseen(val id: String, val scene: String, val isRoom: Boolean)

    var unseen: Unseen? by mutableStateOf(null)

    /** What the Pet tab is showing as new just now: "New" by a room's name, or sparkles on a
     *  decoration in its place. */
    var arrived: Unseen? by mutableStateOf(null)

    /** Opening the Pet tab with something bought and not yet seen: go to its room and show it
     *  as new, once. False when there is nothing new. */
    fun showUnseen(): Boolean {
        val u = unseen ?: return false
        unseen = null
        showRoom(u.scene)
        arrived = u
        scope.launch {
            delay(ARRIVED_MS)
            if (arrived == u) arrived = null
        }
        return true
    }

    /** A blind box bought and not yet seen on the Pet tab, which has a dot until it is. */
    var newBox by mutableStateOf(false)
        private set

    /** Opening the Pet tab with one bought: up to the top of the page, where its card is. */
    fun showBox() {
        if (!newBox) return
        newBox = false
        roomCalls += 1
    }

    /** A room or decoration just bought: its row in the store celebrates for a moment. */
    data class Bought(val id: String, val at: Long)

    var bought: Bought? by mutableStateOf(null)

    /** A blind box being opened, and the egg found inside: the Pet tab plays it (UnboxView).
     *  `tornAt` is when the bag inside was torn open: until then it waits, sealed. */
    data class Unboxed(val id: String, val species: String, val at: Long, val tornAt: Long? = null)

    var unboxed: Unboxed? by mutableStateOf(null)

    /** Opens a blind box. The egg goes on show, in the nest, with the page brought up to it
     *  behind the opening. */
    fun open(eggId: String, pick: Int = Random.nextInt(0, 100_000)) {
        play { game, _ -> game.openingEgg(eggId, pick) }
        val species = world().game.eggs.firstOrNull { it.id == eggId }?.species ?: return
        select(eggId)
        unboxed = Unboxed(eggId, species, clock())
        roomCalls += 1
    }

    /** Putting a pet on show takes the room to where it lives. */
    fun select(id: String) {
        play { game, _ -> game.selecting(id) }
        viewingScene = world().game.homeOf(id)
        lastShown[viewingScene] = id
    }

    /** The pet last on show in each room, so going back to a room brings it back too. */
    private val lastShown = HashMap<String, String>()

    /** Going to another room: the pet on show goes with it, so the feeding card is always
     *  about a pet in the room on screen. The one last on show there, or else the first who
     *  lives there (in the living room, an egg in the nest counts). A room with nobody in it
     *  leaves the pet on show as it is. */
    fun showRoom(scene: String) {
        viewingScene = scene
        val game = world().game
        if (game.activeId?.let { game.homeOf(it) } == scene) return
        val here = game.collection.filter { it.species != null && game.homeOf(it.id) == scene }
        val pick = lastShown[scene]?.takeIf { id -> here.any { it.id == id } }
            ?: here.firstOrNull { it.isCreature }?.id
            ?: here.firstOrNull()?.id
            ?: return
        play { g, _ -> g.selecting(pick) }
        lastShown[scene] = pick
    }

    /** Feed the pet on show. A meal that hatches an egg puts it in a room with space, any of
     *  them, and goes there: the new pet is on show already, so you meet it where it lives. With
     *  no space anywhere it can't hatch, and says so. */
    fun feed() {
        val game = world().game
        val id = game.activeId
        if (id == null || !game.hatchesWhenFed()) {
            play { g, total -> g.feeding(total) }
            return
        }
        val room = game.scenesWithSpace.randomOrNull()?.id
        if (room == null) {
            noRoomToHatch = true
            return
        }
        play { g, total -> g.feeding(total, id, home = room) }
        if (world().game.creatures.none { it.id == id }) return
        viewingScene = room
        lastShown[room] = id
        roomCalls += 1
    }

    /** An egg was about to hatch, with every room full. */
    var noRoomToHatch by mutableStateOf(false)

    /** Goes up each time the Pet tab should bring the room into view: something just happened
     *  there, and the page may be scrolled down to the collection. */
    var roomCalls by mutableIntStateOf(0)
        private set

    /** The room on screen on the Pet tab. */
    var viewingScene by mutableStateOf(Scenes.LIVING_ROOM)

    /** Send the pet on show to live in another room, and go with it. */
    fun moveTo(scene: String) {
        val id = world().game.activeId ?: return
        play { g, _ -> g.moving(id, scene) }
        viewingScene = world().game.homeOf(id)
    }

    /** Pets just moved to a room with space (Game.rehoming), told on the Pet tab. */
    var moved: List<Game.Move>? by mutableStateOf(null)

    /** Moves the pets a room can't fit to rooms with space, if there are any; on opening the
     *  Pet tab. */
    fun settleRooms() {
        val moves = world().game.rehoming()?.second ?: return
        play { game, _ -> game.rehoming()?.first }
        moved = moves
    }

    fun buyScene(id: String) {
        play { game, total -> game.buyingScene(id, total) }
        if (world().game.ownsScene(id)) {
            bought = Bought(id, clock())
            unseen = Unseen(id, id, isRoom = true)
        }
    }
    fun pin(species: String, stage: Stage) = play { game, _ -> game.pinning(species, stage) }
    fun unpin() = play { game, _ -> game.unpinned() }

    // ---- backup ----

    /** Everything, as the file a person keeps; the hatchery as the rules read it. */
    fun backupText(): String? = try {
        val w = world()
        Backup.of(w.snapshot, nowSeconds()).copy(game = w.game).text()
    } catch (e: Exception) {
        saveError = lang.t("backup.exportFailed")
        null
    }

    /** Replaces what the backup holds. False if it did not land. */
    fun restore(backup: Backup): Boolean {
        var done = false
        perform {
            store.apply { Ledger.restore(it, backup, deviceId, nowSeconds()) }
            done = true
        }
        if (done) goalFilter = null
        return done
    }

    // ---- the account ----

    /** Who is signed in changed: a sign-in, a sign-out, or a relaunch restoring one. */
    private fun signedIn(user: AccountUser?) {
        if (user == null) {
            cloud?.stop()
            cloud = null
            joining = false
            store = local
            account = if (accounts == null) AccountState.Unavailable else AccountState.SignedOut
            refresh()
            return
        }
        account = AccountState.SignedIn(user)
        if (cloud?.uid != user.uid) {
            cloud?.stop()
            val next = CloudStore(user.uid, deviceId, prefs)
            next.onChange = { storeChanged(next) }
            next.onError = { message -> saveError = lang.t("error.saveFailedApp", mapOf("detail" to message)) }
            cloud = next
        }
        val cloud = cloud ?: return
        if (!local.records.isEmpty) {
            // The account has to be read from the server first: joining against the phone's
            // empty cache of it would add what it already has, and count the stars spent on
            // one side only.
            joining = true
            cloud.afterSync { join() }
        } else {
            store = cloud
            refresh()
        }
    }

    /** Moves what the phone holds into the account, then clears the phone. Both stores keep
     *  their own copies until the account has them, so a failure loses nothing. */
    private fun join() {
        val cloud = cloud ?: return
        if (!joining) return
        try {
            val add = Records.joining(local.records, cloud.records, deviceId, nowSeconds())
            cloud.apply { Ledger.add(it, add) }
            local.clear()
        } catch (e: Exception) {
            accountError = e.message ?: e.toString()
        }
        joining = false
        store = cloud
        refresh()
    }

    fun signInWithGoogle(activity: Activity) = signIn { it.signInWithGoogle(activity) }
    fun signInWithApple(activity: Activity) = signIn { it.signInWithApple(activity) }

    fun signInWithEmail(email: String, password: String) =
        signIn { it.signInWithEmail(EmailSignIn.normalized(email), password) }

    fun createAccount(email: String, password: String) {
        val address = EmailSignIn.normalized(email)
        signIn(done = { accountNotice = lang.t("email.verifySent", mapOf("email" to address)) }) { it.createAccount(address, password) }
    }

    /** The reset link goes to the address in the field; with nothing usable there, it says so
     *  rather than sending nowhere. */
    fun resetPassword(email: String) {
        val address = EmailSignIn.normalized(email)
        if (!EmailSignIn.looksLikeEmail(address)) {
            accountNotice = null
            accountError = lang.t("email.resetNeedsEmail")
            return
        }
        signIn(done = { accountNotice = lang.t("email.resetSent", mapOf("email" to address)) }) { it.sendPasswordReset(address) }
    }

    private fun signIn(done: () -> Unit = {}, work: suspend (Accounts) -> Unit) {
        val accounts = accounts ?: return
        accountError = null
        accountNotice = null
        accountBusy = true
        scope.launch {
            try {
                work(accounts)
                done()
            } catch (e: Exception) {
                report(e)
            }
            accountBusy = false
        }
    }

    /** A failed account action, in words: an email sign-in's own reasons, the closed sheet as
     *  nothing, and anything else as it came. */
    private fun report(e: Exception) {
        val key = Accounts.emailProblemKey(e)
        accountError = when {
            Accounts.isCancellation(e) -> null
            Accounts.isNoGoogleAccount(e) -> lang.t("account.noGoogleAccount")
            key != null -> lang.t(key, mapOf("min" to "${EmailSignIn.MIN_PASSWORD}"))
            else -> lang.t("account.failed", mapOf("detail" to (e.message ?: e.toString())))
        }
    }

    /** The data stays in the account; the phone starts empty until someone signs in again. */
    fun signOut() = ask(lang.t("account.signOutConfirm"), label = lang.t("account.signOut"), destructive = false) {
        val accounts = accounts ?: return@ask
        scope.launch {
            try {
                accounts.signOut(context)
            } catch (e: Exception) {
                accountError = e.message ?: e.toString()
            }
        }
    }

    /** The account and everything in it, on every device. Asks first, then has the person
     *  sign in once more, as deleting an account requires. With a `password` — an account
     *  with only an email and a password — the screen that asked for it was the asking. */
    fun deleteAccount(activity: Activity, password: String? = null) {
        val run = {
            val accounts = accounts
            val cloud = cloud
            if (accounts != null && cloud != null) {
                accountError = null
                accountNotice = null
                accountBusy = true
                scope.launch {
                    try {
                        val appleStillConnected = accounts.deleteAccount(activity, password) { cloud.deleteEverything() }
                        accountNotice = lang.t(if (appleStillConnected) "account.deletedApple" else "account.deleted")
                    } catch (e: Exception) {
                        report(e)
                    }
                    accountBusy = false
                }
            }
        }
        if (password != null) run() else ask(lang.t("account.deleteConfirm"), label = lang.t("account.delete")) { run() }
    }

    // ---- stars in flight ----

    /** Whether the phone asks for less motion: animations turned off in its settings. Read
     *  when the app comes to the front, not on every frame the room draws. */
    var reduceMotion by mutableStateOf(readReduceMotion())
        private set

    fun refreshSettings() {
        reduceMotion = readReduceMotion()
    }

    private fun readReduceMotion(): Boolean =
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    private fun launchStar(from: Offset, delayMs: Long = 0) {
        // The count still goes up; it just arrives without the journey.
        launchFlight(from, counterCenter ?: return, delayMs)
    }

    private fun launchFlight(from: Offset, to: Offset, delayMs: Long = 0, egg: Boolean = false) {
        if (reduceMotion) return
        val span = hypot(to.x - from.x, to.y - from.y)
        val density = context.resources.displayMetrics.density
        val spanDp = span / density
        val flight = StarFlight(
            from, to, clock() + delayMs,
            steps = (spanDp / 14).roundToInt().coerceIn(9, 26),
            lift = minOf(130f, 36f + spanDp * 0.24f).roundToInt() * density,
            egg = egg,
        )
        flights.add(flight)
        scope.launch {
            delay(StarFlight.DURATION_MS + delayMs)
            flights.removeAll { it.id == flight.id }
            if (egg) eggLandings += 1 else landings += 1
        }
    }

    companion object {
        /** How long something just bought is shown as new on the Pet tab. */
        const val ARRIVED_MS = 3000L
        /** How long a just-ticked task keeps its place. */
        const val HOLD_MS = 1200L
        const val THEME_KEY = "theme"
        const val THEME_BY_TIME_KEY = "themeByTime"
        const val PETS_SLEEP_KEY = "petsSleep"
        const val STREAK_REMINDER_KEY = "notify.streak"
        const val PLAN_DAY_KEY = "planDay"
        const val PLAN_DAY_SHOWN_KEY = "planDayShown"
        const val NOTE_LATER_KEY = "noteLater"
        const val DEADLINE_REMINDER_KEY = "notify.deadlines"
        const val SUNDAY_NUDGE_KEY = "notify.sunday"
        const val ASKED_DEADLINES_KEY = "notify.askedDeadlines"

        /** The hour of a moment, by the phone's clock and time zone. */
        fun hourAt(millis: Long): Int =
            java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).hour
        const val LANGUAGE_KEY = "language"
        const val ROOM_SPOTS_KEY = "roomSpots"
        const val DATE_STYLE_KEY = "dateStyle"
        const val DEVICE_KEY = "deviceId"
    }
}
