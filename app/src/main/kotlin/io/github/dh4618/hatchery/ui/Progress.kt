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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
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
import io.github.dh4618.hatchery.core.Sprites
import io.github.dh4618.hatchery.core.isMission
import io.github.dh4618.hatchery.model.LocalWorld
import io.github.dh4618.hatchery.model.World

/** How a week or a month went. The day page answers "how is today going"; this answers "have
 *  I actually been doing this". A pet says the good news first (ReportCard.kt); under it, a
 *  week shows every task day by day, and a month, where that would be too much to read, how
 *  much of each category was done.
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
            ReportCard(recap)
            when {
                recap.report.all.isEmpty() && recap.missions.isEmpty() -> EmptyNote(lang.t("report.empty"), padding = 24.dp)
                kind == PeriodKind.WEEK -> WeekGrid(recap)
                else -> MonthBars(recap)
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

// ---- the week: a square a day ----

/** What a day was for a task. Today's not yet done is not a miss: there is time. */
private enum class Cell { DONE, MISSED, OPEN, NOT_DUE, BLANK }

private val cellSize = 20.dp
private val cellGap = 4.dp

/** Every task of the week, a square for each day. Filled against hollow, not two colours: the
 *  difference has to survive being read at a glance. */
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
            Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(10.dp).background(colour))
                Text(section.goal?.name ?: lang.t("common.others"), Modifier.weight(1f), style = p.display(16))
                when {
                    section.due > 0 -> Text(
                        lang.t("report.consistency", mapOf("done" to "${section.done}", "due" to "${section.due}", "pct" to "${Report.percent(section.done, section.due)}")),
                        style = p.mono(12).copy(color = p.mutedColor), maxLines = 1,
                    )
                    section.goal?.isMission == true && section.goal!!.isAchieved -> Row(
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PixelImage(Sprites.chestOpen, 16.dp, tint = p.accent)
                        Text(lang.t("report.missionDone"), style = p.ui(12, FontWeight.Medium).copy(color = p.accentColor))
                    }
                }
            }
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
    val bevel = if (size > 16.dp) 2.dp else 1.5.dp
    Box(
        when (cell) {
            Cell.DONE -> Modifier.size(size).bevelled(colour, bevel)
            Cell.MISSED -> Modifier.size(size).border(bevel, colour.copy(alpha = 0.55f))
            Cell.OPEN -> Modifier.size(size).drawBehind {
                val w = bevel.toPx()
                val side = this.size.width - w
                // Each side the same: a dash at both corners and gaps between.
                val dash = side / 5
                drawRect(
                    colour.copy(alpha = 0.85f), Offset(w / 2, w / 2), Size(side, side),
                    style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash), dash / 2)),
                )
            }
            Cell.NOT_DUE -> Modifier.size(size).drawBehind {
                val d = 4.dp.toPx()
                drawRect(p.mutedColor.copy(alpha = 0.3f), Offset((this.size.width - d) / 2, (this.size.height - d) / 2), Size(d, d))
            }
            Cell.BLANK -> Modifier.size(size)
        },
    )
}

/** Filled like a pixel block: lit along the top and shaded along the bottom. */
private fun Modifier.bevelled(colour: Color, edge: Dp): Modifier = this.background(colour).drawBehind {
    val e = edge.toPx()
    drawRect(Color.White.copy(alpha = 0.22f), Offset.Zero, Size(size.width, e))
    drawRect(Color.Black.copy(alpha = 0.16f), Offset(0f, size.height - e), Size(size.width, e))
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

/** Each category's repeats as one big bar, a thin one for each task under it, and what was done
 *  now and then as counts. Missions follow, each as far as it got. */
@Composable
private fun MonthBars(recap: Recap) {
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val sections = recap.report.all.filter { it.goal?.isMission != true }
    Column(Modifier.padding(top = 14.dp)) {
        sections.forEachIndexed { index, section ->
            val colour = world.reportColour(section.goal, p)
            val name = section.goal?.name ?: lang.t("common.others")
            Group(first = index == 0) {
                if (section.due > 0) {
                    val percent = Report.percent(section.done, section.due)
                    Row(Modifier.semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f)) {
                            Text(name, style = p.display(17))
                            Text(lang.t("report.outOfDone", mapOf("done" to "${section.done}", "due" to "${section.due}")), style = p.ui(12).copy(color = p.mutedColor))
                        }
                        Text(
                            buildAnnotatedString {
                                append("$percent")
                                withStyle(SpanStyle(fontSize = 15.sp)) { append("%") }
                            },
                            style = p.ui(26, FontWeight.SemiBold),
                        )
                    }
                    Bar(section.done, section.due, colour, 16.dp, Modifier.padding(top = 8.dp, bottom = 6.dp).fillMaxWidth())
                    val only = section.repeats.singleOrNull()
                    if (only != null) {
                        Text(lang.t("report.allFrom", mapOf("name" to only.name)), style = p.ui(13).copy(color = p.mutedColor))
                    } else {
                        for (row in section.repeats) ThinBar(row.name, row.done, row.due, colour)
                    }
                } else {
                    Text(name, style = p.display(17))
                }
                if (section.oneOffs.isNotEmpty()) Counts(section.oneOffs)
            }
        }
        if (recap.missions.isNotEmpty()) {
            Group(first = sections.isEmpty()) {
                Text(lang.t("category.missions"), Modifier.padding(bottom = 4.dp), style = p.display(17))
                for (m in recap.missions) ThinBar(m.goal.name, m.done, m.total, world.reportColour(m.goal, p))
            }
        }
    }
}

@Composable
private fun ThinBar(name: String, done: Int, due: Int, colour: Color) {
    val p = LocalPalette.current
    val lang = LocalLang.current
    Row(Modifier.heightIn(min = 32.dp).padding(vertical = 3.dp).semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f).padding(end = 8.dp), style = p.ui(14).copy(lineHeight = 17.sp), maxLines = 2)
        Bar(done, due, colour, 8.dp, Modifier.weight(1f))
        Text(
            lang.t("report.outOf", mapOf("done" to "$done", "due" to "$due")), Modifier.width(66.dp),
            style = p.ui(12).copy(color = p.mutedColor, textAlign = TextAlign.End), maxLines = 1,
        )
        Text("${Report.percent(done, due)}%", Modifier.width(48.dp), style = p.ui(13, FontWeight.SemiBold).copy(textAlign = TextAlign.End), maxLines = 1)
    }
}

@Composable
private fun Bar(done: Int, due: Int, colour: Color, height: Dp, modifier: Modifier) {
    Box(modifier.height(height).background(colour.copy(alpha = 0.16f))) {
        val share = if (due > 0) done.toFloat() / due else 0f
        if (share > 0) Box(Modifier.fillMaxHeight().fillMaxWidth(share).bevelled(colour, if (height > 10.dp) 3.dp else 2.dp))
    }
}

/** "Laundry 4×", as tags: they have no schedule to be a share of. */
@Composable
private fun Counts(rows: List<Report.OneOff>) {
    val p = LocalPalette.current
    val lang = LocalLang.current
    val shape = RoundedCornerShape(8.dp)
    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in rows) {
            val none = row.count == 0
            Text(
                buildAnnotatedString {
                    append(row.name + " ")
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(if (none) "—" else lang.t("report.times", row.count)) }
                },
                (if (none) Modifier.border(1.dp, p.lineColor, shape) else Modifier.background(p.surfaceColor, shape)).padding(horizontal = 9.dp, vertical = 5.dp),
                style = p.ui(13).copy(color = if (none) p.mutedColor else p.inkColor),
            )
        }
    }
}
