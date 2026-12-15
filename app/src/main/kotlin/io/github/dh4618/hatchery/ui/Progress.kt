@file:OptIn(ExperimentalLayoutApi::class)

package io.github.dh4618.hatchery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.dh4618.hatchery.core.DateKey
import io.github.dh4618.hatchery.core.Dates
import io.github.dh4618.hatchery.core.Report
import io.github.dh4618.hatchery.core.Streak
import io.github.dh4618.hatchery.model.LocalWorld

/** How a week or a month scored, per goal. The day page answers "how is today going"; this
 *  answers "have I actually been doing this".
 *
 *  Repeats and on-demand tasks are shown differently on purpose. A repeat has a schedule, so
 *  it can be scored. Laundry has none: "3 times this month" is the whole truth about it, and
 *  dividing that by an invented target would turn it into a failure. */
@Composable
fun ProgressPage() {
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    var mode by rememberSaveable { mutableStateOf("week") }
    // 0 is the period containing today; negative steps back. There is no positive: a report
    // on days that haven't happened would be all misses.
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val (start, end) = period(mode, offset, world.today)
    // Days after today haven't happened, so they are not misses.
    val last = if (end < world.today) end else world.today
    val report = Report(Dates.range(start, last), world.log, world.goals, world.presets)
    val sections = report.sections.map { it to p.goal(world.colorSlot(it.goal)) } +
        listOfNotNull(report.others?.let { it to p.mutedColor })
    TabScaffold {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 2.dp, bottom = 30.dp)) {
            StreakCard(world.streak)
            Segmented(listOf("week" to lang.t("report.week"), "month" to lang.t("report.month")), mode, {
                mode = it
                offset = 0
            })
            Row(Modifier.padding(top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(Icons.Outlined.ChevronLeft, lang.t("report.prev"), { offset -= 1 })
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    val label = when {
                        mode == "month" -> lang.monthYear(start)
                        offset == 0 -> lang.t("report.thisWeek")
                        else -> "${lang.shortDate(start)} – ${lang.shortDate(end)}"
                    }
                    Text(label, style = p.display(15, FontWeight.Medium))
                    if (end > world.today) Text(lang.t("report.soFar"), style = p.ui(11).copy(color = p.mutedColor))
                }
                IconAction(Icons.Outlined.ChevronRight, lang.t("report.next"), { if (offset < 0) offset += 1 }, Modifier.alpha(if (offset == 0) 0.35f else 1f))
            }
            if (sections.isEmpty()) EmptyNote(lang.t("report.empty"), padding = 20.dp)
            for ((section, colour) in sections) ReportSection(section, colour)
        }
    }
}

private fun period(mode: String, offset: Int, today: DateKey): Pair<DateKey, DateKey> {
    if (mode == "week") {
        val start = Dates.startOfWeek(Dates.addDays(today, offset * 7))
        return start to Dates.addDays(start, 6)
    }
    val start = shiftMonth(firstOfMonth(today), offset)
    return start to Dates.addDays(start, Dates.daysInMonth(start) - 1)
}

/** Above the period switch because it belongs to no period: the streak is a running fact
 *  about today. */
@Composable
private fun StreakCard(streak: Streak) {
    val p = LocalPalette.current
    val lang = LocalLang.current
    val live = streak.current > 0
    val colour = if (live) p.accentColor else p.mutedColor
    Row(
        Modifier.padding(bottom = 16.dp).fillMaxWidth().border(1.dp, p.lineColor, RoundedCornerShape(12.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Filled.LocalFireDepartment, null, tint = colour, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(if (live) lang.t("streak.days", streak.current) else lang.t("streak.none"), style = p.display(16).copy(color = colour))
            Text(
                when {
                    !live -> lang.t("streak.startToday")
                    !streak.includesToday -> lang.t("streak.keepGoing")
                    else -> bestRun(lang, streak.longest)
                },
                style = p.ui(12).copy(color = p.mutedColor),
            )
        }
        // The best run only earns its space once it is better than now.
        if (live && !streak.includesToday && streak.longest > streak.current) {
            Text(bestRun(lang, streak.longest), style = p.mono(11).copy(color = p.mutedColor))
        }
    }
}

@Composable
private fun ReportSection(section: Report.Section, colour: Color) {
    val p = LocalPalette.current
    val lang = LocalLang.current
    Column(Modifier.padding(top = 20.dp).fillMaxWidth().topLine(p).padding(top = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(10.dp).background(colour, CircleShape))
            Text(section.goal?.name ?: lang.t("common.others"), Modifier.weight(1f), style = p.display(15))
            if (section.due > 0) Score(section.done, section.due)
        }
        if (section.repeats.isNotEmpty()) {
            SectionLabel(lang.t("manage.repeatedSection"), Modifier.padding(top = 14.dp, bottom = 6.dp), size = 10)
            for (row in section.repeats) {
                Column(Modifier.padding(vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(row.name, Modifier.weight(1f), style = p.ui(14))
                        Score(row.done, row.due)
                    }
                    // Filled against a hollow ring, not two colours: the difference has to
                    // survive being read at a glance.
                    FlowRow(
                        Modifier.semantics(mergeDescendants = true) {
                            contentDescription = lang.t("report.dotsAria", mapOf("done" to "${row.done}", "due" to "${row.due}"))
                        },
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        for (hit in row.dots) {
                            Box(
                                Modifier.size(8.dp).alpha(if (hit) 1f else 0.4f).border(1.5.dp, colour, CircleShape)
                                    .background(if (hit) colour else Color.Transparent, CircleShape),
                            )
                        }
                    }
                }
            }
        }
        if (section.oneOffs.isNotEmpty()) {
            SectionLabel(lang.t("report.onDemand"), Modifier.padding(top = 14.dp, bottom = 6.dp), size = 10)
            for (row in section.oneOffs) {
                val colourOf = if (row.count == 0) p.mutedColor else p.inkColor
                Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(row.name, Modifier.weight(1f), style = p.ui(14).copy(color = colourOf))
                    // A dash rather than "0×": a template not reached for is an absence, not a
                    // score of nothing.
                    Text(if (row.count > 0) lang.t("report.times", row.count) else "—", style = p.mono(12).copy(color = colourOf))
                }
            }
        }
    }
}

@Composable
private fun Score(done: Int, due: Int) {
    val p = LocalPalette.current
    val lang = LocalLang.current
    Text(
        lang.t("report.consistency", mapOf("done" to "$done", "due" to "$due", "pct" to "${Report.percent(done, due)}")),
        style = p.mono(12).copy(color = p.mutedColor), maxLines = 1,
    )
}

/** "Best: 3 days", or "Best: 1 day". */
private fun bestRun(lang: Lang, n: Int): String = if (n == 1) lang.t("streak.bestOne") else lang.t("streak.best", n)
