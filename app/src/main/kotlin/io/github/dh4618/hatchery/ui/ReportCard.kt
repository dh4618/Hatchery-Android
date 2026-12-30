package io.github.dh4618.hatchery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dh4618.hatchery.core.Dates
import io.github.dh4618.hatchery.core.PeriodKind
import io.github.dh4618.hatchery.core.Recap
import io.github.dh4618.hatchery.core.Sprites
import io.github.dh4618.hatchery.model.AppTab
import io.github.dh4618.hatchery.model.LocalWorld

/** The pet's report, over the week or the month: how much was finished, the biggest news in a
 *  band of its own — a mission done, or else a longest streak — and the smaller wins under it.
 *  Only good news: the misses are in the list below, for whoever wants them. */
@Composable
fun ReportCard(recap: Recap) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    val pet = world.rememberingPet
    val party = recap.finished.isNotEmpty() || recap.record != null
    Column(Modifier.fillMaxWidth().pixelCard(p, on = true).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.width(80.dp), contentAlignment = Alignment.BottomCenter) {
                PixelImage(
                    pet?.let { (species, stage) -> Sprites.sprite(species, stage) } ?: Sprites.mysteryEgg, 72.dp,
                    Modifier.padding(top = if (party) 12.dp else 0.dp),
                )
                if (party) {
                    PixelImage(Sprites.sparkle, 14.dp, Modifier.align(Alignment.TopStart).offset(x = 2.dp), tint = GOLD)
                    PixelImage(Sprites.sparkle, 14.dp, Modifier.align(Alignment.TopEnd).offset(x = (-10).dp, y = (-4).dp), tint = p.accent)
                    PixelImage(Sprites.sparkle, 10.dp, Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = 14.dp), tint = GOLD)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    pet?.let { (species, _) -> lang.t("report.title", mapOf("pet" to world.creatureName(species, lang))) } ?: lang.t("report.titleNoPet"),
                    style = p.pixel(13, FontWeight.SemiBold).copy(color = p.accentColor),
                )
                Text(headline(recap, lang), style = p.display(20).copy(lineHeight = 24.sp))
                val say = sentence(recap, lang)
                if (say.isNotEmpty()) Text(say, style = p.ui(13).copy(color = p.mutedColor, lineHeight = 18.sp))
            }
        }
        val finished = recap.finished
        val record = recap.record
        if (finished.isNotEmpty()) {
            val only = finished.singleOrNull()
            Band(
                if (only != null) lang.t("chest.missionTitle") else lang.t("report.missionsDone", finished.size),
                when {
                    only == null -> finished.joinToString(if (lang.isEnglish) ", " else "、") { it.goal.name }
                    only.done == 0 -> only.goal.name
                    only.done == 1 -> lang.t("chest.missionTasksOne", mapOf("name" to only.goal.name))
                    else -> lang.t("chest.missionTasks", mapOf("name" to only.goal.name, "n" to "${only.done}"))
                },
                only?.finished?.let { lang.shortDate(it) } ?: "",
            ) { PixelImage(Sprites.chestOpen, 34.dp, tint = p.onAccent) }
        } else if (record != null) {
            Band(lang.t("report.record"), lang.t("report.recordDays", record.days), lang.t("report.recordWas", record.was)) {
                Icon(Icons.Filled.LocalFireDepartment, null, tint = p.onAccentColor, modifier = Modifier.size(32.dp))
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            val streak = world.streak
            // The streak is a running fact about today, so an earlier week or month has none; and
            // a record in the band has said it already.
            if (recap.period.isCurrent && (finished.isNotEmpty() || record == null)) {
                Win(
                    if (streak.current > 0) lang.t("streak.days", streak.current) else lang.t("streak.none"),
                    when {
                        streak.current == 0 -> lang.t("streak.startToday")
                        !streak.includesToday -> lang.t("streak.keepGoing")
                        // The best run only earns its space once it is better than now.
                        streak.longest > streak.current -> lang.t("report.best", streak.longest)
                        else -> ""
                    },
                ) { Icon(Icons.Filled.LocalFireDepartment, null, tint = if (streak.current > 0) p.accentColor else p.mutedColor, modifier = Modifier.size(18.dp)) }
            }
            recap.everyTime?.let {
                Win(lang.t("report.everyTime", mapOf("name" to it.name)), lang.t("report.outOf", mapOf("done" to "${it.done}", "due" to "${it.due}"))) {
                    Icon(Icons.Filled.CheckCircle, null, tint = p.accentColor, modifier = Modifier.size(17.dp))
                }
            }
            if (recap.stars > 0) {
                Win(if (recap.stars == 1) lang.t("report.starsOne") else lang.t("report.stars", recap.stars), "") { PixelImage(Sprites.star, 16.dp, tint = p.accent) }
            }
        }
        if (recap.offersToday) {
            FilledButton(lang.t("report.leftToday"), {
                model.selectedDate = world.today
                model.tab = AppTab.DAY
            }, Modifier.fillMaxWidth())
        }
    }
}

private const val GOLD = 0xE0A23C

private fun headline(recap: Recap, lang: Lang): String = when {
    recap.ticked == 1 -> lang.t("report.finishedOne")
    recap.ticked > 1 -> lang.t("report.finished", recap.ticked)
    recap.period.isCurrent -> lang.t("report.nothingYet")
    recap.period.kind == PeriodKind.WEEK -> lang.t("report.quietWeek")
    else -> lang.t("report.quietMonth")
}

/** Two short sentences at most: more than last time, or else the busiest day; and how much of
 *  the repeats was done, once that is good to hear. */
private fun sentence(recap: Recap, lang: Lang): String {
    val week = recap.period.kind == PeriodKind.WEEK
    if (recap.ticked == 0) return if (recap.period.isCurrent) lang.t("report.startToday") else ""
    val said = ArrayList<String>()
    val more = recap.more
    val busiest = recap.busiest
    if (more != null) {
        said += lang.t((if (week) "report.moreWeek" else "report.moreMonth") + if (recap.period.isCurrent) "SoFar" else "", more)
    } else if (busiest != null) {
        val day = if (week) lang.weekdayAbbr.getOrElse(Dates.dayNumber(busiest.date) - Dates.dayNumber(recap.period.start)) { "" } else lang.shortDate(busiest.date)
        said += lang.t("report.busiest", mapOf("day" to day, "n" to "${busiest.count}"))
    }
    recap.percent?.let { if (it >= Recap.SAYS_PERCENT_FROM) said += lang.t("report.repeats", mapOf("pct" to "$it")) }
    if (said.isEmpty()) said += lang.t("report.counts")
    return said.joinToString(if (lang.isEnglish) " " else "")
}

/** The period's biggest news, in the accent colour. */
@Composable
private fun Band(title: String, text: String, trailing: String, icon: @Composable () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().background(p.accentColor).padding(horizontal = 12.dp, vertical = 10.dp).semantics(mergeDescendants = true) { },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        icon()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = p.pixel(16, FontWeight.SemiBold).copy(color = p.onAccentColor))
            Text(text, style = p.ui(13).copy(color = p.onAccentColor, lineHeight = 17.sp))
        }
        if (trailing.isNotEmpty()) Text(trailing, style = p.ui(12).copy(color = p.onAccentColor.copy(alpha = 0.85f)), maxLines = 1)
    }
}

@Composable
private fun Win(text: String, trailing: String, icon: @Composable () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) { icon() }
        Text(text, Modifier.weight(1f), style = p.ui(14))
        if (trailing.isNotEmpty()) Text(trailing, style = p.ui(12).copy(color = p.mutedColor, textAlign = TextAlign.End))
    }
}
