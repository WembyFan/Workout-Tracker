package com.trainlog.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trainlog.app.data.AppData
import com.trainlog.app.data.BodyMetric
import com.trainlog.app.data.RugbyKind
import com.trainlog.app.data.gymStreak
import com.trainlog.app.data.muscleOf
import com.trainlog.app.data.prEvents
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK)

/** Streak line for the Calendar tab's "This week" card. */
@Composable
fun StreakLine(data: AppData, small: Boolean = false) {
    val (cur, best) = remember(data.sessions) { gymStreak(data) }
    if (cur == 0 && best == 0) return
    Text(
        when {
            cur >= 2 -> "🔥 $cur-week gym streak" + if (best > cur) " · best $best" else " · your best yet"
            cur == 1 -> "🔥 1 week in a row · best $best"
            else -> "No gym yet this week or last · best streak $best weeks"
        },
        color = if (cur >= 1) Color(0xFFFF9F0A) else Palette.Grey,
        fontWeight = FontWeight.SemiBold,
        fontSize = if (small) 13.sp else androidx.compose.ui.unit.TextUnit.Unspecified,
    )
}

/** Progress tab: one month at a glance, compared with the month before. */
@Composable
fun MonthSummaryCard(data: AppData) {
    var month by rememberSaveable { mutableStateOf(YearMonth.now()) }
    val prs = remember(data.sessions) { prEvents(data) }

    fun inMonth(m: YearMonth, d: java.time.LocalDate) = YearMonth.from(d) == m
    val gym = data.sessions.filter { inMonth(month, it.date) }
    val prevGym = data.sessions.filter { inMonth(month.minusMonths(1), it.date) }
    val monthPrs = prs.filter { inMonth(month, it.date) }
    val sets = gym.sumOf { it.totalSets }
    val volume = gym.sumOf { it.volume }
    val minutes = gym.sumOf { it.durationMin }
    val rugby = data.rugby.filter { inMonth(month, it.date) && !it.date.isAfter(java.time.LocalDate.now()) }
    val km = data.cardio.filter { inMonth(month, it.date) }.sumOf { it.distanceKm }
    val trainedDays = (gym.map { it.date } + rugby.map { it.date } + data.cardio.filter { inMonth(month, it.date) }.map { it.date }).toSet().size

    // Most-trained muscle group and exercise, by number of sets.
    val allEx = gym.flatMap { it.exercises }
    val topMuscle = allEx.groupBy { muscleOf(data, it.name) }.filterKeys { it != null }
        .mapValues { (_, l) -> l.sumOf { it.sets.size } }.maxByOrNull { it.value }
    val topExercise = allEx.groupBy { it.name }.mapValues { (_, l) -> l.sumOf { it.sets.size } }.maxByOrNull { it.value }

    // Bodyweight change across the month.
    val weights = data.body.filter { inMonth(month, it.date) }.sortedBy { it.date }.mapNotNull { it.values[BodyMetric.WEIGHT] }
    val weightChange = if (weights.size >= 2) weights.last() - weights.first() else null

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { month = month.minusMonths(1) }) { Text("◀") }
                Text(month.format(monthFmt), Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                TextButton(onClick = { month = month.plusMonths(1) }, enabled = month < YearMonth.now()) { Text("▶") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                StatBox("${gym.size}", "workouts")
                StatBox("${monthPrs.size}", "PRs")
                StatBox("$sets", "sets")
                StatBox("$trainedDays", "active days")
            }
            val diff = gym.size - prevGym.size
            if (prevGym.isNotEmpty() || gym.isNotEmpty()) {
                Text(
                    when {
                        diff > 0 -> "▲ $diff more workout${if (diff > 1) "s" else ""} than ${month.minusMonths(1).month.name.lowercase().replaceFirstChar { it.uppercase() }}"
                        diff < 0 -> "▼ ${-diff} fewer workout${if (diff < -1) "s" else ""} than ${month.minusMonths(1).month.name.lowercase().replaceFirstChar { it.uppercase() }}"
                        else -> "Same number of workouts as last month"
                    },
                    color = if (diff >= 0) Palette.Green else Palette.Grey,
                    fontSize = 14.sp,
                )
            }
            HorizontalDivider(color = Palette.Raised)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (gym.isNotEmpty()) {
                    Line("Time in the gym", fmtMinutes(minutes.toDouble()))
                    Line("Weight lifted", "${fmtNum(volume.roundToLong().toDouble())} kg")
                }
                topMuscle?.let { Line("Most trained", "${it.key} · ${it.value} sets") }
                topExercise?.let { Line("Top exercise", "${it.key} · ${it.value} sets") }
                val trainings = rugby.count { it.kind == RugbyKind.TRAINING }
                val matches = rugby.count { it.kind == RugbyKind.MATCH }
                if (trainings + matches > 0) Line("Rugby", "$trainings training · $matches match${if (matches == 1) "" else "es"}")
                if (km > 0) Line("Cardio", "${fmtKm(km)} km")
                weightChange?.let { Line("Bodyweight", (if (it > 0) "+" else if (it < 0) "−" else "±") + "${fmtNum(abs(Math.round(it * 10) / 10.0))} kg") }
                if (monthPrs.isNotEmpty()) {
                    Text("PRs this month", color = Color(0xFFFFC233), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                    monthPrs.groupBy { it.exercise }.forEach { (ex, list) ->
                        val best = list.lastOrNull { it.type == com.trainlog.app.data.PrType.HEAVIEST } ?: list.last()
                        Line(ex, prValue(best.type, best.set) + if (list.size > 1) "  +${list.size - 1}" else "")
                    }
                }
                if (gym.isEmpty() && rugby.isEmpty() && km == 0.0) Text("Nothing logged this month.", color = Palette.Grey)
            }
        }
    }
}

@Composable
private fun Line(label: String, value: String) {
    Row {
        Text(label, Modifier.weight(1f), color = Palette.Grey, fontSize = 14.sp)
        Text(value, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}
