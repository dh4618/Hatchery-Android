@file:OptIn(ExperimentalLayoutApi::class)

package io.github.dh4618.hatchery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dh4618.hatchery.core.DateKey
import io.github.dh4618.hatchery.core.Dates
import io.github.dh4618.hatchery.core.Goal
import io.github.dh4618.hatchery.core.Period
import io.github.dh4618.hatchery.core.PeriodKind
import io.github.dh4618.hatchery.core.Recap
import io.github.dh4618.hatchery.core.Report
import io.github.dh4618.hatchery.core.isMission
import io.github.dh4618.hatchery.model.LocalWorld
import io.github.dh4618.hatchery.model.World
import kotlin.math.PI

/** How a week or a month went. The day page answers "how is today going"; this answers "have
 *  I actually been doing this". A pet and its ring say the good news first (ReportHero.kt); under it, a
 *  week shows every task day by day, and a month, where that would be too much to read, how
 *  much of each was done.
 *
 *  Repeats and on-demand tasks are shown differently on purpose. A repeat has a schedule, so
 *  it can be scored. Laundry has none: "3 times this month" is the whole truth about it, and
 *  dividing that by an invented target would turn it into a failure. */
@Composable
fun ProgressPage() {
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    var kind by rememberSaveable { mutableStateOf(PeriodKind.WEEK) }
    // 0 is the period containing today; negative steps back. There is no positive: a report
    // on days that haven't happened would be all misses.
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val recap = remember(world, kind, offset) {
        Recap(Period(kind, offset, world.today), world.log, world.goals, world.presets, world.undated, world.game)
    }
    val period = recap.period
    TabScaffold {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 2.dp, bottom = 30.dp)) {
            Segmented(listOf(PeriodKind.WEEK to lang.t("report.week"), PeriodKind.MONTH to lang.t("report.month")), kind, {
                kind = it
                offset = 0
            })
            Row(Modifier.padding(top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(Icons.Outlined.ChevronLeft, lang.t("report.prev"), { offset -= 1 })
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    val label = when {
                        kind == PeriodKind.MONTH -> lang.monthYear(period.start)
                        offset == 0 -> lang.t("report.thisWeek")
                        else -> "${lang.shortDate(period.start)} – ${lang.shortDate(period.end)}"
                    }
                    Text(label, style = p.display(15, FontWeight.Medium))
                    if (period.end > world.today) Text(lang.t("report.soFar"), style = p.ui(11).copy(color = p.mutedColor))
                }
                IconAction(Icons.Outlined.ChevronRight, lang.t("report.next"), { if (offset < 0) offset += 1 }, Modifier.alpha(if (offset == 0) 0.35f else 1f))
            }
            ReportHero(recap)
            when {
                recap.report.all.isEmpty() && recap.missions.isEmpty() -> EmptyNote(lang.t("report.empty"), padding = 24.dp)
                kind == PeriodKind.WEEK -> WeekGrid(recap)
                else -> MonthList(recap)
            }
        }
    }
}

/** A goal's colour: a mission wears its category's. */
private fun World.reportColour(goal: Goal?, p: Palette): Color = p.goal(colorSlot(if (goal?.isMission == true) categoryOf(goal.id) else goal))

/** One group of the report, a hairline over every one but the first. */
@Composable
private fun Group(first: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    Column(if (first) Modifier.padding(top = 4.dp).fillMaxWidth() else Modifier.padding(top = 14.dp).fillMaxWidth().topLine(p).padding(top = 14.dp), content = content)
}

/** A group's name beside its icon, in a ring filled as far as its repeats were done. One with no
 *  repeats has nothing to be a share of: its icon stands on a plain tint. */
@Composable
private fun GroupHeader(name: String, colour: Color, done: Int, due: Int, trailing: @Composable () -> Unit = {}, mark: @Composable () -> Unit) {
    val p = LocalPalette.current
    val lang = LocalLang.current
    Row(Modifier.padding(bottom = 5.dp).semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        if (due > 0) Ring(done, due, colour, 38.dp, 4.5.dp) { mark() }
        else Box(Modifier.size(38.dp).background(colour.copy(alpha = 0.12f), CircleShape), contentAlignment = Alignment.Center) { mark() }
        Column(Modifier.weight(1f)) {
            Text(name, style = p.ui(16, FontWeight.SemiBold))
            if (due > 0) Text(lang.t("report.ofRepeats", mapOf("done" to "$done", "due" to "$due")), style = p.ui(12).copy(color = p.mutedColor))
        }
        if (due > 0) Text("${Report.percent(done, due)}%", style = p.ui(17, FontWeight.SemiBold))
        trailing()
    }
}

@Composable
private fun SectionHeader(section: Report.Section) {
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val goal = section.goal
    val colour = world.reportColour(goal, p)
    GroupHeader(goal?.name ?: lang.t("common.others"), colour, section.done, section.due, trailing = {
        if (goal?.isMission == true && goal.isAchieved) Text(lang.t("report.missionDone"), style = p.ui(13, FontWeight.SemiBold).copy(color = p.accentColor))
    }) {
        if (goal?.isMission == true) Icon(Icons.Outlined.Flag, null, tint = colour, modifier = Modifier.size(16.dp)) else GoalMark(goal?.icon, colour, size = 16.dp)
    }
}

// ---- the week: a circle a day ----

/** What a day was for a task. Today's not yet done is not a miss: there is time. */
private enum class Cell { DONE, MISSED, OPEN, NOT_DUE, BLANK }

private val cellSize = 20.dp
private val cellGap = 4.dp

/** Every task of the week, with the Day tab's circles, one for each day. Ticked against hollow,
 *  not two colours: the difference has to survive being read at a glance. */
@Composable
private fun WeekGrid(recap: Recap) {
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val week = Dates.range(recap.period.start, recap.period.end)
    GridRow(Modifier.padding(top = 18.dp).clearAndSetSemantics { }, name = {}, cells = {
        week.forEachIndexed { i, date ->
            val today = date == world.today
            Text(
                lang.weekdayLetters.getOrElse(i) { "" }, Modifier.width(cellSize),
                style = p.ui(11, if (today) FontWeight.Bold else FontWeight.Medium)
                    .copy(color = if (today) p.accentColor else p.mutedColor, textAlign = TextAlign.Center),
            )
        }
    }, score = {})
    recap.report.all.forEachIndexed { index, section ->
        val colour = world.reportColour(section.goal, p)
        Group(first = index == 0) {
            SectionHeader(section)
            for (row in section.repeats) {
                val cells = week.map { date ->
                    val i = row.dates.indexOf(date)
                    when {
                        date > recap.period.last -> Cell.BLANK
                        i < 0 -> Cell.NOT_DUE
                        row.dots[i] -> Cell.DONE
                        date == world.today -> Cell.OPEN
                        else -> Cell.MISSED
                    }
                }
                TaskRowOfWeek(row.name, cells, colour, muted = false, aria = lang.t("report.dotsAria", mapOf("done" to "${row.done}", "due" to "${row.due}"))) {
                    Text("${Report.percent(row.done, row.due)}%", style = p.ui(13, FontWeight.SemiBold))
                    Text(lang.t("report.outOf", mapOf("done" to "${row.done}", "due" to "${row.due}")), style = p.ui(11).copy(color = p.mutedColor))
                }
            }
            for (row in section.oneOffs) {
                val none = row.count == 0
                // A dash rather than "0×": a template not reached for is an absence, not a score
                // of nothing.
                val count = if (none) "—" else lang.t("report.times", row.count)
                TaskRowOfWeek(row.name, week.map { if (it in row.dates) Cell.DONE else Cell.BLANK }, colour, muted = none, aria = count) {
                    Text(count, style = p.ui(13, if (none) FontWeight.Normal else FontWeight.SemiBold).copy(color = if (none) p.mutedColor else p.inkColor))
                }
            }
        }
    }
    if (recap.report.due > 0) WeekKey(open = recap.period.isCurrent)
}

@Composable
private fun GridRow(modifier: Modifier = Modifier, name: @Composable () -> Unit, cells: @Composable () -> Unit, score: @Composable ColumnScope.() -> Unit) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).padding(end = 8.dp)) { name() }
        Row(horizontalArrangement = Arrangement.spacedBy(cellGap)) { cells() }
        Column(Modifier.width(52.dp), horizontalAlignment = Alignment.End, content = score)
    }
}

@Composable
private fun TaskRowOfWeek(name: String, cells: List<Cell>, colour: Color, muted: Boolean, aria: String, score: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    GridRow(
        Modifier.heightIn(min = 36.dp).padding(vertical = 2.dp).clearAndSetSemantics { contentDescription = "$name, $aria" },
        name = { Text(name, style = p.ui(14).copy(color = if (muted) p.mutedColor else p.inkColor, lineHeight = 17.sp), maxLines = 2) },
        cells = { for (cell in cells) DayCell(cell, colour, cellSize) },
        score = score,
    )
}

@Composable
private fun DayCell(cell: Cell, colour: Color, size: Dp) {
    val p = LocalPalette.current
    val line = if (size > 16.dp) 2.dp else 1.5.dp
    when (cell) {
        Cell.DONE -> Box(Modifier.size(size).background(colour, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Check, null, tint = p.bgColor, modifier = Modifier.size(size * 0.7f))
        }
        Cell.MISSED -> Box(Modifier.size(size).border(line, colour.copy(alpha = 0.45f), CircleShape))
        Cell.OPEN -> Box(
            Modifier.size(size).drawBehind {
                val w = line.toPx()
                val r = (this.size.width - w) / 2
                // Eight dashes, however small.
                val dash = (2 * PI * r / 16).toFloat()
                drawCircle(colour, r, style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))))
            },
        )
        Cell.NOT_DUE -> Box(Modifier.size(size), contentAlignment = Alignment.Center) { Box(Modifier.size(4.dp).background(p.mutedColor.copy(alpha = 0.3f), CircleShape)) }
        Cell.BLANK -> Box(Modifier.size(size))
    }
}

@Composable
private fun WeekKey(open: Boolean) {
    val p = LocalPalette.current
    val lang = LocalLang.current
    FlowRow(
        Modifier.padding(top = 14.dp).fillMaxWidth().topLine(p).padding(top = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for ((cell, key) in listOfNotNull(
            Cell.DONE to "report.keyDone", Cell.MISSED to "report.keyMissed",
            if (open) Cell.OPEN to "report.keyOpen" else null, Cell.NOT_DUE to "report.keyNotDue",
        )) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DayCell(cell, p.mutedColor, 12.dp)
                Text(lang.t(key), style = p.ui(12).copy(color = p.mutedColor))
            }
        }
    }
}

// ---- the month: how much of each ----

/** Each category and, under it, how much of each of its repeats was done, then how often each
 *  one-off was. Missions follow, each as far as it got. */
@Composable
private fun MonthList(recap: Recap) {
    val p = LocalPalette.current
    val lang = LocalLang.current
    val sections = recap.report.all.filter { it.goal?.isMission != true }
    Column(Modifier.padding(top = 16.dp)) {
        sections.forEachIndexed { index, section ->
            Group(first = index == 0) {
                SectionHeader(section)
                for (row in section.repeats) MonthRow(row.name, row.done, row.due)
                for (row in section.oneOffs) MonthRow(row.name, if (row.count == 0) "—" else lang.t("report.times", row.count), muted = row.count == 0)
            }
        }
        if (recap.missions.isNotEmpty()) {
            Group(first = sections.isEmpty()) {
                GroupHeader(lang.t("category.missions"), p.accentColor, 0, 0) { Icon(Icons.Outlined.Flag, null, tint = p.accentColor, modifier = Modifier.size(16.dp)) }
                for (m in recap.missions) MonthRow(m.goal.name, m.done, m.total)
            }
        }
    }
}

@Composable
private fun MonthRow(name: String, done: Int, due: Int) =
    MonthRow(name, "${Report.percent(done, due)}%", LocalLang.current.t("report.outOf", mapOf("done" to "$done", "due" to "$due")))

@Composable
private fun MonthRow(name: String, value: String, outOf: String = "", muted: Boolean = false) {
    val p = LocalPalette.current
    Row(Modifier.heightIn(min = 32.dp).padding(vertical = 3.dp).semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f).padding(end = 8.dp), style = p.ui(14).copy(color = if (muted) p.mutedColor else p.inkColor, lineHeight = 17.sp), maxLines = 2)
        if (outOf.isNotEmpty()) Text(outOf, style = p.ui(12).copy(color = p.mutedColor), maxLines = 1)
        Text(
            value, Modifier.width(50.dp),
            style = p.ui(13, if (muted) FontWeight.Normal else FontWeight.SemiBold).copy(color = if (muted) p.mutedColor else p.inkColor, textAlign = TextAlign.End), maxLines = 1,
        )
    }
}
