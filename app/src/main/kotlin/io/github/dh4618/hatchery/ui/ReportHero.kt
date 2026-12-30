package io.github.dh4618.hatchery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dh4618.hatchery.core.Dates
import io.github.dh4618.hatchery.core.PeriodKind
import io.github.dh4618.hatchery.core.Recap
import io.github.dh4618.hatchery.core.Sprites
import io.github.dh4618.hatchery.model.AppTab
import io.github.dh4618.hatchery.model.LocalWorld
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The good news, over the week or the month: a pet in a ring, how much was finished, and the
 *  biggest news on a card of its own — a mission done, or else a longest streak. The week's ring
 *  is its seven days, each filling as that day is done; the month's is one, filled as far as its
 *  repeats were. The misses are in the list below, for whoever wants them. */
@Composable
fun ReportHero(recap: Recap) {
    val model = LocalModel.current
    val world = LocalWorld.current
    val p = LocalPalette.current
    val lang = LocalLang.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (recap.period.kind == PeriodKind.WEEK) WeekRing(recap) else MonthRing(recap)
        Text(headline(recap, lang), Modifier.padding(top = 10.dp), style = p.display(24).copy(lineHeight = 29.sp, textAlign = TextAlign.Center))
        val say = sentence(recap, lang)
        if (say.isNotEmpty()) Text(say, Modifier.padding(top = 3.dp), style = p.ui(14).copy(color = p.mutedColor, textAlign = TextAlign.Center))
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            val streak = world.streak
            // The streak is a running fact about today, so an earlier week or month has none; and
            // a record on the card below has said it already.
            if (recap.period.isCurrent && (recap.finished.isNotEmpty() || recap.record == null)) {
                val live = streak.current > 0
                Fact(
                    if (live) lang.t("streak.days", streak.current) else lang.t("streak.none"),
                    // The best run only earns its space once it is better than now.
                    if (live && streak.longest > streak.current) lang.t("report.best", streak.longest) else "",
                ) { Icon(Icons.Filled.LocalFireDepartment, null, tint = if (live) p.accentColor else p.mutedColor, modifier = Modifier.size(17.dp)) }
            }
            if (recap.stars > 0) {
                Fact(if (recap.stars == 1) lang.t("report.starsOne") else lang.t("report.stars", recap.stars), "") { PixelImage(Sprites.star, 15.dp, tint = p.accent) }
            }
        }
        if (recap.period.isCurrent && world.streak.current > 0 && !world.streak.includesToday) {
            Text(lang.t("streak.keepGoing"), Modifier.padding(top = 4.dp), style = p.ui(12).copy(color = p.mutedColor, textAlign = TextAlign.Center))
        }
        News(recap, Modifier.padding(top = 14.dp))
        if (recap.offersToday) {
            FilledButton(lang.t("report.leftToday"), {
                model.selectedDate = world.today
                model.tab = AppTab.DAY
            }, Modifier.padding(top = 14.dp).fillMaxWidth())
        }
    }
}

@Composable
private fun Portrait(size: Dp) {
    val world = LocalWorld.current
    PixelImage(world.rememberingPet?.let { (species, stage) -> Sprites.sprite(species, stage) } ?: Sprites.mysteryEgg, size)
}

/** The week's days round the pet, Monday at the top and on clockwise. A day fills with what was
 *  done of it, and turns solid once that was everything. */
@Composable
private fun WeekRing(recap: Recap) {
    val p = LocalPalette.current
    val lang = LocalLang.current
    val radius = 92.dp
    val day = 42.dp
    Box(Modifier.size((radius + day / 2) * 2), contentAlignment = Alignment.Center) {
        Box(Modifier.size(radius * 2).border(2.dp, p.lineColor, CircleShape))
        Portrait(88.dp)
        for (i in 0..6) {
            val angle = 2 * PI * i / 7 - PI / 2
            val fill = recap.days.getOrNull(i)
            val letter = @Composable { colour: Color -> Text(lang.weekdayLetters.getOrElse(i) { "" }, style = p.ui(14, FontWeight.SemiBold).copy(color = colour)) }
            Box(
                Modifier.offset(x = radius * cos(angle).toFloat(), y = radius * sin(angle).toFloat())
                    // The ring stops short of each day.
                    .background(p.bgColor, CircleShape).padding(4.dp).size(day)
                    .clearAndSetSemantics {
                        if (fill != null) contentDescription = lang.t("report.dayAria", mapOf("day" to lang.weekdayAbbr.getOrElse(i) { "" }, "done" to "${fill.done}", "due" to "${fill.total}"))
                    },
                contentAlignment = Alignment.Center,
            ) {
                when {
                    fill == null || fill.total == 0 -> Box(Modifier.size(day).border(2.dp, p.lineColor, CircleShape), contentAlignment = Alignment.Center) { letter(p.mutedColor.copy(alpha = 0.6f)) }
                    fill.isFull -> Box(Modifier.size(day).background(p.accentColor, CircleShape), contentAlignment = Alignment.Center) { letter(p.onAccentColor) }
                    else -> Ring(fill.done, fill.total, p.accentColor, day, 4.dp) { letter(if (fill.done > 0) p.accentColor else p.mutedColor) }
                }
            }
        }
    }
}

@Composable
private fun MonthRing(recap: Recap) {
    val p = LocalPalette.current
    // With no repeats there is nothing it could have missed.
    val none = recap.report.due == 0
    Ring(if (none) minOf(recap.ticked, 1) else recap.report.done, if (none) 1 else recap.report.due, p.accentColor, 156.dp, 12.dp) { Portrait(88.dp) }
}

/** A ring filled as far as `done` goes into `total`, from the top. */
@Composable
fun Ring(done: Int, total: Int, colour: Color, size: Dp, width: Dp, content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier.size(size).drawBehind {
            val w = width.toPx()
            val box = Size(this.size.width - w, this.size.height - w)
            drawArc(colour.copy(alpha = 0.16f), 0f, 360f, useCenter = false, topLeft = Offset(w / 2, w / 2), size = box, style = Stroke(w))
            if (done > 0 && total > 0) {
                drawArc(colour, -90f, 360f * done / total, useCenter = false, topLeft = Offset(w / 2, w / 2), size = box, style = Stroke(w, cap = StrokeCap.Round))
            }
        },
        contentAlignment = Alignment.Center, content = content,
    )
}

@Composable
private fun Fact(text: String, more: String, icon: @Composable () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        icon()
        Text(text, style = p.ui(14, FontWeight.SemiBold))
        if (more.isNotEmpty()) Text(more, style = p.ui(14).copy(color = p.mutedColor))
    }
}

/** The period's biggest news, tinted with the accent; nothing in one without any. */
@Composable
private fun News(recap: Recap, modifier: Modifier) {
    val p = LocalPalette.current
    val lang = LocalLang.current
    val finished = recap.finished
    val record = recap.record
    if (finished.isEmpty() && record == null) return
    val only = finished.singleOrNull()
    val (title, text) = when {
        only != null -> lang.t("report.missionFinished", mapOf("name" to only.goal.name)) to lang.shortDate(only.finished ?: recap.period.last).let { date ->
            when (only.done) {
                0 -> date
                1 -> lang.t("report.missionTasksOne", mapOf("date" to date))
                else -> lang.t("report.missionTasks", mapOf("n" to "${only.done}", "date" to date))
            }
        }
        finished.isNotEmpty() -> lang.t("report.missionsDone", finished.size) to finished.joinToString(if (lang.isEnglish) ", " else "、") { it.goal.name }
        else -> lang.t("report.record") to lang.t("report.recordDays", mapOf("n" to "${record!!.days}", "was" to "${record.was}"))
    }
    Row(
        modifier.fillMaxWidth().background(p.accentSoft, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 11.dp).semantics(mergeDescendants = true) { },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (finished.isNotEmpty()) PixelImage(Sprites.chestOpen, 28.dp, tint = p.accent)
        else Icon(Icons.Filled.LocalFireDepartment, null, tint = p.accentColor, modifier = Modifier.size(28.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = p.ui(15, FontWeight.SemiBold))
            Text(text, style = p.ui(13).copy(color = p.mutedColor))
        }
        if (finished.isNotEmpty()) Icon(Icons.Filled.Check, null, tint = p.accentColor, modifier = Modifier.size(20.dp))
    }
}

private fun headline(recap: Recap, lang: Lang): String = when {
    recap.ticked == 1 -> lang.t("report.finishedOne")
    recap.ticked > 1 -> lang.t("report.finished", recap.ticked)
    recap.period.isCurrent -> lang.t("report.nothingYet")
    recap.period.kind == PeriodKind.WEEK -> lang.t("report.quietWeek")
    else -> lang.t("report.quietMonth")
}

/** One short sentence. A month says what its ring shows; a week, more than last time, or else
 *  its busiest day, or how much of its repeats was done once that is good to hear. */
private fun sentence(recap: Recap, lang: Lang): String {
    val week = recap.period.kind == PeriodKind.WEEK
    if (recap.ticked == 0) return if (recap.period.isCurrent) lang.t("report.startToday") else ""
    val percent = recap.percent
    val more = recap.more
    val busiest = recap.busiest
    return when {
        percent != null && !week -> lang.t("report.repeats", mapOf("pct" to "$percent"))
        more != null -> lang.t((if (week) "report.moreWeek" else "report.moreMonth") + if (recap.period.isCurrent) "SoFar" else "", more)
        busiest != null -> {
            val day = if (week) lang.weekdayAbbr.getOrElse(Dates.dayNumber(busiest.date) - Dates.dayNumber(recap.period.start)) { "" } else lang.shortDate(busiest.date)
            lang.t("report.busiest", mapOf("day" to day, "n" to "${busiest.count}"))
        }
        percent != null && percent >= Recap.SAYS_PERCENT_FROM -> lang.t("report.repeats", mapOf("pct" to "$percent"))
        else -> lang.t("report.counts")
    }
}
