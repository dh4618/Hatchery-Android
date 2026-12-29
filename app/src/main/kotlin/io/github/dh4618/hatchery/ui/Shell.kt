package io.github.dh4618.hatchery.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import io.github.dh4618.hatchery.core.Sprites
import io.github.dh4618.hatchery.model.AppModel
import io.github.dh4618.hatchery.model.AppTab
import io.github.dh4618.hatchery.model.Confirmation
import io.github.dh4618.hatchery.model.LocalWorld
import kotlinx.coroutines.delay

/** The tabs, the header over each of them, and everything that opens over them. */
@Composable
fun AppShell() {
    val model = LocalModel.current
    val p = LocalPalette.current
    Box(Modifier.fillMaxSize().background(p.bgColor)) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                when (model.tab) {
                    AppTab.DAY -> DayPage()
                    AppTab.MISSIONS -> MissionsPage()
                    AppTab.PET -> PetPage()
                    AppTab.STORE -> StorePage()
                    AppTab.PROGRESS -> ProgressPage()
                }
            }
            // Above the tabs, so a page's + button moves up out of its way.
            model.undo?.let { u -> key(u.id) { UndoBar(u) } }
            TabBar()
        }
        // Not while the account is still arriving.
        val world = LocalWorld.current
        if (model.isStoreComplete) {
            val gift = world.gift
            val chest = world.chests.firstOrNull()
            // A finished mission's chest covers everything until it is opened.
            if (chest != null) MissionChestPopup(chest)
            // A hidden achievement's egg, once there is room.
            else if (gift != null && world.giftFits) GiftPopup(gift)
            // A quest milestone: a banner under the header that collects itself.
            RewardBanner(world.pending.firstOrNull(), Modifier.align(Alignment.TopCenter).padding(top = 64.dp))
        }
        StarFlightLayer()
    }
    if (model.showQuest) QuestSheet()
    // Each opens in a window of its own, on top of whatever opened before it — so the task
    // form opened from Settings is over Settings, and a confirmation is over both.
    if (model.showCalendar) CalendarSheet()
    if (model.showAlbum) AlbumScreen()
    if (model.showSettings) SettingsScreen()
    model.backup?.let { BackupScreen(it) }
    if (model.showPlanDay) PlanDaySheet()
    model.planning?.let { item -> key(item.id) { PlanSheet(item) } }
    model.editingMission?.let { draft -> key(draft.id) { MissionFormScreen(draft) } }
    model.editingCategory?.let { draft -> key(draft.id) { CategoryFormScreen(draft) } }
    model.taskDraft?.let { draft -> key(draft.id) { TaskFormScreen(draft) } }
    model.confirm?.let { ConfirmDialog(it) }
    // The phone's leave for deadline reminders, asked here rather than from the form, which has
    // closed by the time the answer comes.
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted -> model.answeredNotifications(granted) }
    LaunchedEffect(model.askingNotifications) {
        if (model.askingNotifications) ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }
}

@Composable
private fun TabBar() {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    Column {
        Box(Modifier.fillMaxWidth().padding(0.dp).hairline(p))
        NavigationBar(containerColor = p.bgColor, tonalElevation = 0.dp) {
            val colours = NavigationBarItemDefaults.colors(
                selectedIconColor = p.accentColor, selectedTextColor = p.accentColor, indicatorColor = p.accentSoft,
                unselectedIconColor = p.mutedColor, unselectedTextColor = p.mutedColor,
            )
            // The egg fills only part of its frame, so it is cropped to its drawn pixels and
            // drawn at 4/3 dp a pixel: about as tall as the bar's other icons.
            val eggBox = remember { Sprites.mysteryEgg.let { Sprites.contentBox(it.pixels(Frame.STILL), it.w, it.h) } }
            val egg = remember {
                BitmapPainter(
                    PixelCache.image(Sprites.mysteryEgg, Frame.STILL, 0),
                    srcOffset = IntOffset(eggBox.x, eggBox.y), srcSize = IntSize(eggBox.w, eggBox.h),
                    filterQuality = FilterQuality.None,
                )
            }
            for (tab in AppTab.entries) {
                NavigationBarItem(
                    selected = model.tab == tab,
                    onClick = { model.tab = tab },
                    colors = colours,
                    label = { Text(lang.t("tab.${tab.name.lowercase()}"), style = p.ui(11, FontWeight.Medium)) },
                    icon = {
                        when (tab) {
                            // The pet tab's icon is the pixel egg, in the bar's colour.
                            // A dot when the starter egg can be opened or hatched, or
                            // something bought waits to be seen there.
                            AppTab.PET -> BadgedBox(badge = { if (world.starterReady || model.unseen != null || model.newBox) Badge(containerColor = p.accentColor) }) {
                                // Where a bought egg lands, and bounces as it does, like the
                                // star counter.
                                var squeeze by remember { mutableFloatStateOf(1f) }
                                LaunchedEffect(model.eggLandings) {
                                    if (model.eggLandings == 0) return@LaunchedEffect
                                    squeeze = 1.25f
                                    delay(119)
                                    squeeze = 0.9f
                                    delay(119)
                                    squeeze = 1f
                                }
                                Box(
                                    Modifier.size(24.dp).scale(squeeze)
                                        .onGloballyPositioned { model.petTabCenter = it.boundsInRoot().center },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(egg, null, Modifier.size(width = (eggBox.w * 4f / 3f).dp, height = (eggBox.h * 4f / 3f).dp))
                                }
                            }
                            else -> Icon(tabIcon(tab), null, Modifier.size(24.dp))
                        }
                    },
                )
            }
        }
    }
}

private fun tabIcon(tab: AppTab): ImageVector = when (tab) {
    AppTab.DAY -> Icons.Outlined.CalendarMonth
    AppTab.MISSIONS -> Icons.Outlined.Flag
    AppTab.STORE -> Icons.Outlined.Storefront
    else -> Icons.Outlined.BarChart
}

/** The header every tab has: the app's face, its name, the stars and the gear. */
@Composable
fun HeaderBar(cheer: Boolean = false) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val world = LocalWorld.current
    Row(
        Modifier.fillMaxWidth().background(p.bgColor).windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = 20.dp, end = 14.dp, top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // The way to change it: the album, where it is chosen.
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { model.showAlbum = true }
                .semantics { contentDescription = lang.t("game.faceAria") },
            contentAlignment = Alignment.Center,
        ) {
            Cheering(cheer) { PixelImage(world.faceSprite, 38.dp) }
        }
        Column(Modifier.weight(1f)) {
            androidx.compose.material3.Text(
                lang.t("app.name"),
                style = p.display(22, FontWeight.Black).copy(letterSpacing = if (lang.isEnglish) (-0.02).em else 0.em),
                maxLines = 1,
            )
            androidx.compose.material3.Text(
                lang.t("app.tagline"),
                style = p.display(12, FontWeight.Normal).copy(color = p.mutedColor, fontStyle = if (lang.isEnglish) FontStyle.Italic else FontStyle.Normal),
                maxLines = 1,
            )
        }
        StarCounter()
        IconAction(Icons.Outlined.Settings, lang.t("manage.title"), { model.showSettings = true }, size = 22.dp)
    }
}

/** The stars, in the header so a flying star always has somewhere to land. Tapping it goes
 *  to the store, which is the only thing stars are for. */
@Composable
private fun StarCounter() {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val world = LocalWorld.current
    var squeeze by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(model.landings) {
        if (model.landings == 0) return@LaunchedEffect
        // Three held frames rather than a smooth bounce: the counter is made of pixels, and a
        // sprite squashes on a frame boundary.
        squeeze = 1f
        delay(122)
        squeeze = 1.15f
        delay(119)
        squeeze = 0.95f
        delay(119)
        squeeze = 1f
    }
    Row(
        Modifier
            .scale(squeeze)
            .onGloballyPositioned { coordinates ->
                if (model.tab == AppTab.DAY || model.counterCenter == null) model.counterCenter = coordinates.boundsInRoot().center
            }
            .background(p.accentSoft, CircleShape)
            // The ring round the star is today's quest; tapping opens the quest, which is
            // where stars come from.
            .clickable { model.showQuest = true }
            .semantics {
                contentDescription = lang.t("quest.title") + ": " +
                    lang.t(if (world.quest.ticked == 1) "quest.tickedOne" else "quest.ticked", world.quest.ticked)
            }
            .padding(start = 1.dp, end = 9.dp, top = 1.dp, bottom = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        QuestRing(world.quest.ticked) { PixelImage(Sprites.starSmall, 14.dp) }
        // Holds back the stars still in the air, so the number goes up as each one lands
        // rather than before it arrives.
        androidx.compose.material3.Text("${countedStars(maxOf(0, world.balance - model.flights.count { !it.egg }))}", style = p.pixel(15, FontWeight.SemiBold).copy(color = p.accentColor))
    }
}

/** A gentle stepped hop while `on`. */
@Composable
fun Cheering(on: Boolean, content: @Composable BoxScope.() -> Unit) {
    val model = LocalModel.current
    var hop by remember { mutableStateOf(false) }
    LaunchedEffect(on) {
        if (!on || model.reduceMotion) {
            hop = false
            return@LaunchedEffect
        }
        while (true) {
            val t = (model.clock() % 1600) / 1600.0
            hop = t >= 0.15 && t < 0.4
            delay(100)
        }
    }
    Box(Modifier.offset { IntOffset(0, if (hop) (-3).dp.roundToPx() else 0) }, content = content)
}

/** A tab's page: the header, then its content under it. */
@Composable
fun TabScaffold(cheer: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    Column(Modifier.fillMaxSize().background(p.bgColor)) {
        HeaderBar(cheer)
        model.saveError?.let { problem ->
            Column(
                Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp).fillMaxWidth()
                    .background(p.dangerColor.copy(alpha = 0.1f), RoundedCornerShape(12.dp)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                androidx.compose.material3.Text("⚠ " + lang.t("error.notSaving"), style = p.ui(13, FontWeight.SemiBold).copy(color = p.dangerColor))
                androidx.compose.material3.Text(problem, style = p.ui(12).copy(color = p.dangerColor))
            }
        }
        content()
    }
}

/** "Are you sure?" */
@Composable
private fun ConfirmDialog(c: Confirmation) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    AlertDialog(
        onDismissRequest = { model.confirm = null },
        containerColor = p.surfaceColor,
        text = { androidx.compose.material3.Text(c.message, style = p.ui(15).copy(color = p.inkColor)) },
        confirmButton = {
            TextButton(onClick = {
                model.confirm = null
                c.action()
            }) {
                androidx.compose.material3.Text(c.label, style = p.ui(14, FontWeight.SemiBold).copy(color = if (c.destructive) p.dangerColor else p.accentColor))
            }
        },
        dismissButton = {
            TextButton(onClick = { model.confirm = null }) {
                androidx.compose.material3.Text(lang.t("common.cancel"), style = p.ui(14, FontWeight.Medium).copy(color = p.mutedColor))
            }
        },
    )
}

/** A gap of a given width, for rows. */
@Composable
fun Gap(width: Int) = Spacer(Modifier.width(width.dp))

/** "Deleted “Call the plumber” · Undo", for a few seconds after a delete. */
@Composable
private fun UndoBar(u: AppModel.Undo) {
    val model = LocalModel.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    LaunchedEffect(u.id) {
        kotlinx.coroutines.delay(UNDO_SHOWN_MS)
        if (model.undo?.id == u.id) model.undo = null
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .background(p.inkColor, RoundedCornerShape(12.dp)).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Text(
            u.message, Modifier.weight(1f).padding(vertical = 12.dp), maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = p.ui(14).copy(color = p.bgColor),
        )
        TextButton(onClick = { model.takeBack() }) {
            androidx.compose.material3.Text(lang.t("undo.action"), style = p.ui(14, FontWeight.SemiBold).copy(color = p.bgColor))
        }
    }
}

private const val UNDO_SHOWN_MS = 5000L
