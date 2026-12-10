package io.github.dh4618.hatchery.ui

import io.github.dh4618.hatchery.model.StreakAlarm
import androidx.compose.foundation.selection.toggleable
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.InsertEmoticon
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.dh4618.hatchery.core.isMission
import io.github.dh4618.hatchery.core.EmailSignIn
import io.github.dh4618.hatchery.core.Goal
import io.github.dh4618.hatchery.core.Goals
import io.github.dh4618.hatchery.model.AccountState
import io.github.dh4618.hatchery.model.BackupSheet
import io.github.dh4618.hatchery.model.LocalWorld
import io.github.dh4618.hatchery.sync.Accounts

/** Settings, behind the header gear: the goals, then language, preferences, notifications,
 *  the account, and your data. Opening a goal goes to that goal's page; back comes back. */
@Composable
fun SettingsScreen() {
    val model = LocalModel.current
    val lang = LocalLang.current
    val path = model.settingsPath
    val goalId = path.lastOrNull()
    SheetScreen(
        // The goal's page names the goal itself, with its badge; a title as well would say it
        // twice.
        title = when (goalId) {
            null -> lang.t("manage.title")
            LANGUAGE_ROUTE -> lang.t("manage.language")
            PREFERENCES_ROUTE -> lang.t("manage.preferences")
            NOTIFICATIONS_ROUTE -> lang.t("manage.notifications")
            DATA_ROUTE -> lang.t("manage.yourData")
            else -> ""
        },
        onClose = { model.showSettings = false },
        actionLabel = lang.t("common.done"),
        onAction = { model.showSettings = false },
        onBack = if (goalId == null) null else ({ model.settingsPath = path.dropLast(1) }),
    ) {
        when (goalId) {
            null -> SettingsList()
            LANGUAGE_ROUTE -> LanguagePage()
            PREFERENCES_ROUTE -> PreferencesPage()
            NOTIFICATIONS_ROUTE -> NotificationsPage()
            DATA_ROUTE -> DataPage()
            else -> GoalDetail(goalId)
        }
    }
}

@Composable
private fun SettingsList() {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    var iconPickerFor by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var showAchieved by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 40.dp)) {
        // Categories: missions are on their own tab.
        if (world.categories.isEmpty()) EmptyNote(lang.t("manage.noGoals"), padding = 20.dp)
        for (goal in world.categories.filter { !it.isAchieved }) {
            if (renaming == goal.id) {
                RenameRow(goal) { renaming = null }
            } else {
                GoalRow(goal, { iconPickerFor = if (iconPickerFor == goal.id) null else goal.id }, { renaming = goal.id })
            }
            if (iconPickerFor == goal.id) IconGrid(goal)
        }
        OthersRow(Modifier.padding(top = 8.dp))
        AddGoal(Modifier.padding(top = 12.dp))
        val achieved = world.achievedGoals.filter { !it.isMission }
        if (achieved.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().clickable { showAchieved = !showAchieved }.padding(top = 18.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.weight(1f).height(1.dp).background(p.lineColor))
                SectionLabel(lang.t("manage.achievedSection", achieved.size))
                Icon(Icons.Outlined.ExpandMore, null, tint = p.mutedColor, modifier = Modifier.size(16.dp).rotate(if (showAchieved) 0f else -90f))
                Box(Modifier.weight(1f).height(1.dp).background(p.lineColor))
            }
            if (showAchieved) {
                for (goal in achieved) {
                    Row(
                        Modifier.fillMaxWidth().hairline(p).clickable { model.settingsPath = listOf(goal.id) }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GoalBadge(goal, faded = true)
                        Text(goal.name, Modifier.weight(1f), style = p.ui(15).copy(color = p.mutedColor))
                        goal.achievedDate?.let { Text(lang.shortDate(it), style = p.mono(11).copy(color = p.mutedColor)) }
                        Icon(Icons.Outlined.ChevronRight, null, tint = p.mutedColor, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        // Rows that each open a page of their own, so there is room for more settings as they
        // come. Together under no title: each row's name already says what it is. Plain rows
        // with a line between, as a list. Preferences shows no value beside it, since it holds
        // several.
        SettingsSection(null) {
            PageRow(lang.t("manage.language"), model.language.nativeName, LANGUAGE_ROUTE, Modifier.hairline(p))
            PageRow(lang.t("manage.preferences"), null, PREFERENCES_ROUTE, Modifier.hairline(p))
            PageRow(lang.t("manage.notifications"), lang.t(if (model.streakReminder || model.deadlineReminder || model.sundayNudge) "notify.on" else "notify.off"), NOTIFICATIONS_ROUTE)
        }
        SettingsSection(lang.t("manage.account")) { AccountSection() }
        // Backup, last and on a page of its own: the account keeps everything, so a file is for
        // the rarer times — moving without an account, or going back.
        SettingsSection(null) {
            PageRow(lang.t("manage.yourData"), null, DATA_ROUTE)
        }
    }
}

@Composable
private fun SettingsSection(title: String?, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier.padding(top = 22.dp).fillMaxWidth().drawBehind {
            drawRect(p.lineColor, size = androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx()))
        // A list of rows under no title starts right under the line, as its rows are spaced.
        }.padding(top = if (title == null) 0.dp else 16.dp),
    ) {
        if (title != null) FieldLabel(title, Modifier.padding(bottom = 10.dp))
        content()
    }
}

@Composable
private fun GoalRow(goal: Goal, onPickIcon: () -> Unit, onRename: () -> Unit) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    Row(Modifier.fillMaxWidth().hairline(p).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        GoalBadge(goal) { model.cycleColor(goal.id) }
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { model.settingsPath = listOf(goal.id) }
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // The name and its chip take what they need of the row; the chevron stays at its
            // end, so every row's lines up.
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(goal.name, Modifier.weight(1f, fill = false), style = p.ui(15))
                if (world.log.canAchieve(goal)) ReadyChip()
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = p.mutedColor, modifier = Modifier.size(18.dp))
        }
        IconAction(Icons.Outlined.InsertEmoticon, lang.t("manage.pickIcon"), onPickIcon)
        IconAction(Icons.Outlined.Edit, lang.t("manage.rename"), onRename, size = 17.dp)
        IconAction(Icons.Outlined.Delete, lang.t("common.delete"), { model.deleteGoal(goal.id) }, size = 17.dp)
    }
}

/** Renaming a goal in place: done on the keyboard's Done, or by moving on. */
@Composable
private fun RenameRow(goal: Goal, finish: () -> Unit) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val text = rememberTextFieldState(goal.name)
    RenameField(text, lang.t("manage.rename"), {
        model.rename(goal.id, text.text.toString())
        finish()
    }) {
        GoalBadge(goal)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(p.lineColor))
}

/** A field that saves when the keyboard says Done or when focus moves away. */
@Composable
fun RenameField(state: TextFieldState, label: String, commit: () -> Unit, lead: @Composable () -> Unit) {
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    val finish = {
        if (!done) {
            done = true
            commit()
        }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        lead()
        InputBox(
            state, label,
            Modifier.weight(1f).focusRequester(focus).onFocusChanged {
                if (focused && !it.isFocused) finish()
                focused = it.isFocused
            },
            onDone = finish,
        )
    }
    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
        state.setTextAndPlaceCursorAtEnd(state.text.toString())
    }
}

@Composable
private fun IconGrid(goal: Goal) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    Column(Modifier.padding(top = 10.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in GoalIcons.all.chunked(6)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (icon in row) {
                    val on = goal.icon == icon.id
                    val shape = RoundedCornerShape(8.dp)
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).clip(shape).background(if (on) p.accentSoft else p.bgColor)
                            .border(1.dp, if (on) p.accentColor else p.lineColor, shape)
                            .clickable { model.setIcon(goal.id, icon.id) }.semantics { contentDescription = lang.t("goalIcon.${icon.id}") },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon.vector, null, tint = if (on) p.accentColor else p.mutedColor, modifier = Modifier.size(20.dp))
                    }
                }
                repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun OthersRow(modifier: Modifier = Modifier) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    Row(
        modifier.fillMaxWidth().hairline(p).clickable { model.settingsPath = listOf(Goals.NO_GOAL_ID) }.padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.width(26.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(18.dp).background(p.mutedColor, CircleShape)) }
        Text(lang.t("common.others"), Modifier.weight(1f), style = p.ui(15))
        Icon(Icons.Outlined.ChevronRight, null, tint = p.mutedColor, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun AddGoal(modifier: Modifier = Modifier) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    var adding by remember { mutableStateOf(false) }
    val name = rememberTextFieldState()
    val focus = remember { FocusRequester() }
    if (!adding) {
        QuietButton(lang.t("manage.addGoal"), { adding = true }, modifier.fillMaxWidth(), icon = Icons.Outlined.Add)
        return
    }
    val commit = {
        // A category: a mission is made on the Missions tab.
        if (model.addGoal(name.text.toString(), "ongoing")) {
            name.setTextAndPlaceCursorAtEnd("")
            adding = false
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InputBox(name, lang.t("manage.newGoalName"), Modifier.weight(1f).focusRequester(focus), onDone = commit)
            Box(
                Modifier.size(38.dp).clip(CircleShape).border(1.dp, p.mutedColor, CircleShape).clickable(onClick = commit)
                    .semantics { contentDescription = lang.t("manage.addGoal") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Check, null, tint = p.mutedColor, modifier = Modifier.size(18.dp))
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

/** A goal's colour as a round badge with its icon in it. Tapping cycles the colour. */
@Composable
fun GoalBadge(goal: Goal, faded: Boolean = false, size: Dp = 26.dp, onClick: (() -> Unit)? = null) {
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val tap = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = lang.t("manage.changeColour") }
    Box(
        Modifier.size(size).alpha(if (faded) 0.55f else 1f).clip(CircleShape).background(p.goal(world.colorSlot(goal))).then(tap),
        contentAlignment = Alignment.Center,
    ) {
        GoalIcons.vector(goal.icon)?.let { Icon(it, null, tint = p.onAccentColor, modifier = Modifier.size(size * 0.55f)) }
    }
}

/** "READY": a project with nothing outstanding, which can be achieved. */
@Composable
fun ReadyChip() {
    val p = LocalPalette.current
    val lang = LocalLang.current
    Row(
        Modifier.background(p.accentSoft, CircleShape).padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(Icons.Filled.AutoAwesome, null, tint = p.accentColor, modifier = Modifier.size(10.dp))
        Text(lang.t("goal.ready").uppercase(), style = p.ui(10, FontWeight.Bold).copy(color = p.accentColor))
    }
}

/** A row that opens a page of Settings, with what is set there beside it, if one thing is. */
@Composable
private fun PageRow(title: String, value: String?, route: String, modifier: Modifier = Modifier) {
    val model = LocalModel.current
    val p = LocalPalette.current
    Row(
        modifier.fillMaxWidth()
            .clickable { model.settingsPath = listOf(route) }
            .padding(horizontal = 4.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = p.ui(15, FontWeight.SemiBold))
        if (value != null) Text(value, style = p.ui(14).copy(color = p.mutedColor))
        Icon(Icons.Outlined.ChevronRight, null, tint = p.mutedColor, modifier = Modifier.padding(start = 4.dp).size(18.dp))
    }
}

/** A switch with its words, and a line saying what it does when it needs one: a plain row with
 *  a line under it, as the rest of Settings. */
@Composable
private fun SwitchRow(title: String, hint: String?, on: Boolean, set: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier.fillMaxWidth().hairline(p)
            .toggleable(value = on, role = Role.Switch, onValueChange = set)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = p.ui(15, FontWeight.SemiBold))
            androidx.compose.material3.Switch(
                checked = on, onCheckedChange = null,
                colors = androidx.compose.material3.SwitchDefaults.colors(
                    checkedTrackColor = p.accentColor, checkedThumbColor = p.onAccentColor,
                    uncheckedTrackColor = p.lineColor, uncheckedThumbColor = p.mutedColor, uncheckedBorderColor = p.lineColor,
                ),
            )
        }
        if (hint != null) Text(hint, style = p.ui(12).copy(color = p.mutedColor))
    }
}

/** The route of the preferences page in Settings' path; no goal id looks like it. */
const val PREFERENCES_ROUTE = "~preferences"
/** The route of the notifications page. */
const val NOTIFICATIONS_ROUTE = "~notifications"
/** The route of the your-data page. */
const val DATA_ROUTE = "~data"

/** Your data: a backup file to export, or one to restore from. */
@Composable
private fun DataPage() {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(lang.t("data.hint"), style = p.ui(13).copy(color = p.mutedColor))
        Text(lang.t("manage.backup").uppercase(), Modifier.padding(top = 14.dp), style = p.ui(11, FontWeight.SemiBold).copy(color = p.mutedColor))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuietButton(lang.t("backup.export"), { model.backup = BackupSheet.EXPORT }, Modifier.weight(1f), icon = Icons.Outlined.Upload)
            QuietButton(lang.t("backup.restore"), { model.backup = BackupSheet.RESTORE }, Modifier.weight(1f), icon = Icons.Outlined.Download)
        }
    }
}

/** The theme, whether the time of day chooses it, and whether pets sleep. */
@Composable
private fun PreferencesPage() {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(lang.t("prefs.theme").uppercase(), style = p.ui(11, FontWeight.SemiBold).copy(color = p.mutedColor))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (theme in ThemeId.entries) ThemeCard(theme, Modifier.weight(1f))
        }
        Column(Modifier.padding(top = 8.dp)) {
            SwitchRow(lang.t("prefs.byTime"), lang.t("prefs.byTimeHint"), model.themeByTime) { model.themeByTime = it }
            SwitchRow(lang.t("prefs.petsSleep"), lang.t("prefs.petsSleepHint"), model.petsSleep) { model.petsSleep = it }
            SwitchRow(lang.t("prefs.planDay"), lang.t("prefs.planDayHint"), model.planDay) { model.planDay = it }
        }
        Text(lang.t("prefs.dateFormat").uppercase(), Modifier.padding(top = 14.dp), style = p.ui(11, FontWeight.SemiBold).copy(color = p.mutedColor))
        DateStylePicker()
    }
}

/** How dates are written: each style shown on today's date, the chosen one ticked. */
@Composable
private fun DateStylePicker() {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.bgColor)) {
        DateStyle.entries.forEachIndexed { i, style ->
            val on = model.dateStyle == style
            Row(
                Modifier.fillMaxWidth().then(if (i < DateStyle.entries.size - 1) Modifier.hairline(p) else Modifier)
                    .clickable(role = Role.RadioButton) { model.dateStyle = style }.padding(horizontal = 14.dp, vertical = 13.dp)
                    .semantics { selected = on },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(Lang(lang.language, style).fullDate(world.today), Modifier.weight(1f), style = p.ui(15))
                if (on) Icon(Icons.Filled.Check, null, tint = p.accentColor, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** What the app may tell you about, each on or off. The streak reminder, for now. Turning it on
 *  asks the phone's leave first, where the phone wants asking (Android 13 and later). */
@Composable
private fun NotificationsPage() {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val context = androidx.compose.ui.platform.LocalContext.current
    // Which switch asked the phone, for the answer to go back to.
    var asking by remember { mutableStateOf("streak") }
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted ->
        when (asking) {
            "deadline" -> model.setDeadlineReminder(true, permitted = granted)
            "sunday" -> model.setSundayNudge(true, permitted = granted)
            else -> model.setStreakReminder(true, permitted = granted)
        }
    }
    val needsAsk = { StreakAlarm.needsAsking && !StreakAlarm.permitted(context) }
    LaunchedEffect(Unit) { model.checkNotificationPermission() }
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SwitchRow(lang.t("notify.streak"), null, model.streakReminder) { on ->
            if (on && needsAsk()) {
                asking = "streak"
                ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            } else {
                model.setStreakReminder(on)
            }
        }
        SwitchRow(lang.t("notify.deadlines"), lang.t("notify.deadlinesHint"), model.deadlineReminder) { on ->
            if (on && needsAsk()) {
                asking = "deadline"
                ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            } else {
                model.setDeadlineReminder(on)
            }
        }
        SwitchRow(lang.t("notify.sunday"), lang.t("notify.sundayHint"), model.sundayNudge) { on ->
            if (on && needsAsk()) {
                asking = "sunday"
                ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            } else {
                model.setSundayNudge(on)
            }
        }
        if (model.notificationsDenied) {
            // The phone said no, and only its own settings can change that.
            Text(lang.t("notify.denied"), Modifier.padding(top = 4.dp), style = p.ui(13).copy(color = p.mutedColor))
            QuietButton(lang.t("notify.openSettings"), {
                context.startActivity(
                    android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            })
        }
    }
}

/** A theme, drawn in its own colours. With the time of day choosing, the cards show which it
 *  has chosen and can't be picked. */
@Composable
private fun ThemeCard(theme: ThemeId, modifier: Modifier) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val own = theme.palette
    val on = model.theme == theme
    val outer = RoundedCornerShape(18.dp)
    Column(
        modifier.alpha(if (model.themeByTime && !on) 0.55f else 1f)
            .clip(outer).background(p.surfaceColor).border(if (on) 2.dp else 1.dp, if (on) p.accentColor else p.lineColor, outer)
            .clickable(enabled = !model.themeByTime, role = Role.RadioButton) { model.theme = theme }.padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val inner = RoundedCornerShape(8.dp)
        Box(Modifier.fillMaxWidth().clip(inner).background(own.bgColor).border(1.dp, p.inkColor.copy(alpha = 0.12f), inner).padding(8.dp)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 30.dp).background(own.surfaceColor, RoundedCornerShape(5.dp)).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.size(12.dp).background(own.accentColor, CircleShape))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.fillMaxWidth().height(4.dp).background(own.inkColor, CircleShape))
                    Box(Modifier.width(40.dp).height(4.dp).background(own.mutedColor, CircleShape))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(lang.t(theme.nameKey), Modifier.weight(1f), style = p.ui(13, FontWeight.SemiBold), maxLines = 1)
            if (on) Icon(Icons.Filled.Check, null, tint = p.accentColor, modifier = Modifier.size(14.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (slot in 0 until Goals.COLOR_SLOTS) Box(Modifier.size(11.dp).background(own.goal(slot), CircleShape))
        }
    }
}

/** Settings' account section: signing in to sync, and who is signed in.
 *
 *  Signing in is never required. The app does everything on the phone alone; an account is
 *  what keeps it the same on every device, Android and iPhone. */
@Composable
private fun AccountSection() {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val activity = LocalActivity.current
    val enabled = !model.accountBusy
    var askPassword by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (val account = model.account) {
            AccountState.Unavailable -> Hint(lang.t("account.unavailable"))
            AccountState.SignedOut -> {
                Hint(lang.t("account.syncHint"))
                if (model.accounts?.googleReady == true) {
                    SignInButton(lang.t("account.google"), enabled) { activity?.let(model::signInWithGoogle) }
                }
                SignInButton(lang.t("account.apple"), enabled) { activity?.let(model::signInWithApple) }
                EmailForm(enabled)
            }
            is AccountState.SignedIn -> {
                val name = account.user.name
                Text(
                    if (name.isEmpty()) lang.t("account.signedIn") else lang.t("account.signedInAs", mapOf("name" to name)),
                    style = p.ui(14, FontWeight.Medium),
                )
                if (model.joining) Hint(lang.t("account.joining"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuietButton(lang.t("account.signOut"), { model.signOut() }, Modifier.weight(1f), enabled = enabled, icon = Icons.AutoMirrored.Outlined.Logout)
                    QuietButton(
                        lang.t("account.delete"),
                        {
                            if (Accounts.needsPasswordToDelete(account.user)) askPassword = true
                            else activity?.let { model.deleteAccount(it) }
                        },
                        Modifier.weight(1f), danger = true, enabled = enabled, icon = Icons.Outlined.Delete,
                    )
                }
            }
        }
        if (model.accountBusy) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(16.dp), color = p.accentColor, strokeWidth = 2.dp)
                Hint(lang.t("account.working"))
            }
        }
        model.accountError?.let { Text(it, style = p.ui(12).copy(color = p.dangerColor)) }
        model.accountNotice?.let { Text(it, style = p.ui(12).copy(color = p.mutedColor)) }
    }
    if (askPassword) {
        PasswordToDelete({ askPassword = false }) { password ->
            askPassword = false
            activity?.let { model.deleteAccount(it, password) }
        }
    }
}

/** Signing in with an email address and a password, or making an account with them. The
 *  buttons are off until what is typed could be sent; the account service has the last word,
 *  and its answer shows under the form. */
@Composable
private fun EmailForm(enabled: Boolean) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val email = rememberTextFieldState()
    val password = rememberTextFieldState()
    val address = email.text.toString()
    val secret = password.text.toString()
    val toSignIn = EmailSignIn.problem(address, secret, creating = false)
    val toCreate = EmailSignIn.problem(address, secret, creating = true)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f).height(1.dp).background(p.lineColor))
            SectionLabel(lang.t("email.or"))
            Box(Modifier.weight(1f).height(1.dp).background(p.lineColor))
        }
        InputBox(email, lang.t("email.placeholder"), email = true)
        PasswordBox(password, lang.t("email.passwordPlaceholder"), onDone = {
            if (enabled && toSignIn == null) model.signInWithEmail(address, secret)
        })
        if (toCreate == EmailSignIn.Problem.SHORT_PASSWORD) Hint(lang.t("email.tooShort", mapOf("min" to "${EmailSignIn.MIN_PASSWORD}")))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledButton(lang.t("email.signIn"), { model.signInWithEmail(address, secret) }, Modifier.weight(1f), enabled = enabled && toSignIn == null)
            QuietButton(lang.t("email.create"), { model.createAccount(address, secret) }, Modifier.weight(1f), accentText = true, enabled = enabled && toCreate == null)
        }
        Text(
            lang.t("email.forgot"),
            Modifier.clip(RoundedCornerShape(6.dp)).clickable(enabled = enabled, role = Role.Button) { model.resetPassword(address) }
                .padding(vertical = 4.dp),
            style = p.ui(12, FontWeight.Medium).copy(color = p.accentColor),
        )
    }
}

/** Deleting an account that has only an email and a password: the password is how it is
 *  confirmed, and asking for it is the "are you sure". */
@Composable
private fun PasswordToDelete(dismiss: () -> Unit, delete: (String) -> Unit) {
    val p = LocalPalette.current
    val lang = LocalLang.current
    val password = rememberTextFieldState()
    val ready = password.text.isNotEmpty()
    AlertDialog(
        onDismissRequest = dismiss,
        containerColor = p.surfaceColor,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(lang.t("email.deletePassword"), style = p.ui(15))
                PasswordBox(password, lang.t("email.passwordPlaceholder"), onDone = { if (ready) delete(password.text.toString()) })
            }
        },
        confirmButton = {
            TextButton(onClick = { delete(password.text.toString()) }, enabled = ready) {
                Text(lang.t("account.delete"), style = p.ui(14, FontWeight.SemiBold).copy(color = if (ready) p.dangerColor else p.mutedColor))
            }
        },
        dismissButton = {
            TextButton(onClick = dismiss) { Text(lang.t("common.cancel"), style = p.ui(14).copy(color = p.mutedColor)) }
        },
    )
}

/** A sign-in button: the ink colour, filled, so it reads on every theme. */
@Composable
private fun SignInButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier.fillMaxWidth().height(44.dp).alpha(if (enabled) 1f else 0.5f).clip(shape).background(p.inkColor)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = p.ui(15, FontWeight.SemiBold).copy(color = p.bgColor))
    }
}

/** The line under a section, used across pages. */
fun Modifier.topLine(palette: Palette): Modifier = this.drawBehind {
    drawRect(palette.lineColor, topLeft = Offset.Zero, size = androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx()))
}

/** The route of the language page in Settings' path; no goal id looks like it. */
const val LANGUAGE_ROUTE = "~language"

/** Every language, each in its own name, the current one ticked. Choosing one switches to it
 *  and goes back, so the Settings you return to is already in the new language. */
@Composable
private fun LanguagePage() {
    val model = LocalModel.current
    val p = LocalPalette.current
    Column {
        for (language in Language.entries) {
            val on = language == model.language
            Row(
                Modifier.fillMaxWidth().hairline(p)
                    .clickable {
                        model.language = language
                        model.settingsPath = emptyList()
                    }
                    .semantics { selected = on }
                    .padding(vertical = 14.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(language.nativeName, Modifier.weight(1f), style = p.ui(15, if (on) FontWeight.SemiBold else FontWeight.Normal))
                if (on) Icon(Icons.Filled.Check, null, tint = p.accentColor, modifier = Modifier.size(18.dp))
            }
        }
    }
}
