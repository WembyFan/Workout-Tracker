@file:OptIn(ExperimentalLayoutApi::class)

package com.trainlog.app.ui

import com.trainlog.app.data.muscleOf
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trainlog.app.data.AppData
import com.trainlog.app.data.CardioType
import com.trainlog.app.data.GymSession
import com.trainlog.app.data.RugbyKind
import com.trainlog.app.data.SetEntry
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong

private val chartDate = DateTimeFormatter.ofPattern("d MMM", Locale.UK)

private enum class Metric(val label: String, val unit: String) {
    TOP("Top weight", "kg"),
    E1RM("Est. 1RM", "kg"),
    VOLUME("Volume", "kg"),
    REPS("Best reps", "reps"),
}

@Composable
fun ProgressScreen(data: AppData) {
    val today = LocalDate.now()
    val exNames = remember(data.sessions) {
        data.sessions.flatMap { s -> s.exercises.map { it.name } }
            .groupingBy { it }.eachCount().entries
            .sortedByDescending { it.value }
            .map { it.key }
    }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val exercise = selected?.takeIf { it in exNames } ?: exNames.firstOrNull()
    var metric by rememberSaveable { mutableStateOf(Metric.E1RM) }

    ScreenScaffold("Progress") { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { MonthSummaryCard(data) }
            item { WeeklyTraining(data, today) }
            item { MuscleSets(data, today) }

            item { SectionTitle("Gym") }
            if (exercise == null) {
                item { Text("Finish a gym workout to see your lifts here.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExerciseDropdown(exNames, exercise) { selected = it }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Metric.entries.forEach { m ->
                                    Surface(
                                        onClick = { metric = m },
                                        color = if (metric == m) Palette.Blue else Palette.Raised,
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(9.dp),
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    ) { Text(m.label, color = androidx.compose.ui.graphics.Color.White, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) }
                                }
                            }
                            val history = exerciseHistory(data, exercise)
                            val points = history.takeLast(20).map { (date, sets) ->
                                date.format(chartDate) to metricValue(metric, sets).toFloat()
                            }
                            LineChart(points, ActivityColors.Gym)
                            ExerciseRecords(history)
                        }
                    }
                }
            }

            item { SectionTitle("Cardio") }
            item { CardioProgress(data, today) }

            item { SectionTitle("Rugby") }
            item { RugbyProgress(data, today) }
        }
    }
}

private fun exerciseHistory(data: AppData, name: String): List<Pair<LocalDate, List<SetEntry>>> =
    data.sessions
        .sortedWith(compareBy<GymSession> { it.date }.thenBy { it.startMillis })
        .mapNotNull { s ->
            val sets = s.exercises.filter { it.name.equals(name, ignoreCase = true) }.flatMap { it.sets }
            if (sets.isEmpty()) null else s.date to sets
        }

private fun metricValue(m: Metric, sets: List<SetEntry>): Double = when (m) {
    Metric.TOP -> sets.maxOf { it.w }
    Metric.E1RM -> sets.maxOf { e1rm(it) }
    Metric.VOLUME -> sets.sumOf { it.w * it.r }
    Metric.REPS -> sets.maxOf { it.r }.toDouble()
}

@Composable
private fun ExerciseDropdown(names: List<String>, current: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$current  ▾", fontWeight = FontWeight.SemiBold)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            names.forEach { n ->
                DropdownMenuItem(text = { Text(n) }, onClick = { onPick(n); open = false })
            }
        }
    }
}

@Composable
private fun ExerciseRecords(history: List<Pair<LocalDate, List<SetEntry>>>) {
    val all = history.flatMap { it.second }
    if (all.isEmpty()) return
    val heaviest = all.maxWith(compareBy<SetEntry> { it.w }.thenBy { it.r })
    val best1rm = all.maxOf { e1rm(it) }
    val bestVolume = history.maxOf { (_, sets) -> sets.sumOf { it.w * it.r } }
    val mostReps = all.maxOf { it.r }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Personal records", style = MaterialTheme.typography.labelLarge)
        if (heaviest.w > 0) {
            RecordRow("Heaviest set", "${fmtNum(heaviest.w)} kg × ${heaviest.r}")
            RecordRow("Best est. 1RM", "${fmtNum(best1rm.roundToLong().toDouble())} kg")
            RecordRow("Best session volume", "${fmtNum(bestVolume.roundToLong().toDouble())} kg")
        }
        RecordRow("Most reps in a set", "$mostReps")
        RecordRow("Sessions", "${history.size}")
    }
}

@Composable
private fun RecordRow(label: String, value: String) {
    Row {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun WeeklyTraining(data: AppData, today: LocalDate) {
    val thisWeek = today.weekStart()
    val bars = (9 downTo 0).map { i ->
        val start = thisWeek.minusWeeks(i.toLong())
        val end = start.plusDays(6)
        Bar(
            label = start.format(chartDate).substringBefore(' ') + "/" + start.monthValue,
            segments = listOf(
                data.sessions.count { it.date.inRange(start, end) }.toFloat() to ActivityColors.Gym,
                data.cardio.count { it.date.inRange(start, end) }.toFloat() to ActivityColors.Cardio,
                data.rugby.count { it.kind == RugbyKind.TRAINING && it.date.inRange(start, minOf(end, today)) }.toFloat() to ActivityColors.Training,
                data.rugby.count { it.kind == RugbyKind.MATCH && it.date.inRange(start, minOf(end, today)) }.toFloat() to ActivityColors.Match,
            ),
        )
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Sessions per week (last 10 weeks)", style = MaterialTheme.typography.labelLarge)
            StackedBarChart(bars, valueFmt = { it.toInt().toString() })
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(
                    ActivityColors.Gym to "Gym",
                    ActivityColors.Cardio to "Cardio",
                    ActivityColors.Training to "Training",
                    ActivityColors.Match to "Match",
                ).forEach { (c, l) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Dot(c)
                        Spacer(Modifier.width(4.dp))
                        Text(l, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun CardioProgress(data: AppData, today: LocalDate) {
    val thisWeek = today.weekStart()
    val bars = (9 downTo 0).map { i ->
        val start = thisWeek.minusWeeks(i.toLong())
        val km = data.cardio.filter { it.date.inRange(start, start.plusDays(6)) }.sumOf { it.distanceKm }
        Bar(start.dayOfMonth.toString() + "/" + start.monthValue, listOf(km.toFloat() to ActivityColors.Cardio))
    }
    val yearStart = today.withDayOfYear(1)
    val runs = data.cardio.filter { it.type == CardioType.RUN && it.distanceKm > 0 && it.durationMin > 0 }
    val longest = runs.maxByOrNull { it.distanceKm }
    val fastest = runs.filter { it.distanceKm >= 3 }.minByOrNull { it.durationMin / it.distanceKm }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Distance per week (km)", style = MaterialTheme.typography.labelLarge)
            StackedBarChart(bars, valueFmt = { fmtKm(it.toDouble()) })
            RecordRow("Total this year", "${fmtKm(data.cardio.filter { !it.date.isBefore(yearStart) }.sumOf { it.distanceKm })} km")
            longest?.let { RecordRow("Longest run", "${fmtKm(it.distanceKm)} km · ${it.date.nice()}") }
            fastest?.let { RecordRow("Fastest pace (3 km+)", "${pace(it.distanceKm, it.durationMin)} · ${fmtKm(it.distanceKm)} km") }
        }
    }
}

@Composable
private fun RugbyProgress(data: AppData, today: LocalDate) {
    val season = rugbySeasonStart(today)
    val played = data.rugby.filter { it.date.inRange(season, today) }
    val trainings = played.filter { it.kind == RugbyKind.TRAINING }
    val matches = played.filter { it.kind == RugbyKind.MATCH }
    val scored = matches.filter { it.scoreFor != null && it.scoreAgainst != null }
    val fourWeeksAgo = today.minusWeeks(4)
    val recentRpe = played.filter { !it.date.isBefore(fourWeeksAgo) }.map { it.rpe }
    // Session load = minutes × RPE (a common way coaches track rugby workload).
    val load = played.filter { it.date.inRange(today.weekStart(), today) }.sumOf { it.durationMin * it.rpe }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Season since 1 Aug ${season.year}", style = MaterialTheme.typography.labelLarge)
            RecordRow("Trainings", "${trainings.size}")
            RecordRow("Matches", "${matches.size}")
            if (scored.isNotEmpty()) {
                val w = scored.count { it.scoreFor!! > it.scoreAgainst!! }
                val l = scored.count { it.scoreFor!! < it.scoreAgainst!! }
                RecordRow("Won / drawn / lost", "$w / ${scored.size - w - l} / $l")
                RecordRow("Points for / against", "${scored.sumOf { it.scoreFor!! }} / ${scored.sumOf { it.scoreAgainst!! }}")
            }
            RecordRow("Rugby hours", fmtMinutes(played.sumOf { it.durationMin }.toDouble()))
            if (recentRpe.isNotEmpty()) RecordRow("Avg effort, last 4 weeks", "RPE ${fmtNum((recentRpe.average() * 10).roundToLong() / 10.0)}")
            RecordRow("Rugby load this week", "$load (min × RPE)")
        }
    }
}

/** Sets per muscle group in a week, with last week's count as a faint marker. */
@Composable
private fun MuscleSets(data: AppData, today: LocalDate) {
    var weeksBack by rememberSaveable { mutableIntStateOf(0) }
    val start = today.weekStart().minusWeeks(weeksBack.toLong())
    fun countsFor(from: LocalDate): Map<String, Int> {
        val to = from.plusDays(6)
        val m = mutableMapOf<String, Int>()
        data.sessions.filter { it.date.inRange(from, to) }.forEach { s ->
            s.exercises.forEach { e ->
                val g = muscleOf(data, e.name) ?: "Other"
                m[g] = (m[g] ?: 0) + e.sets.size
            }
        }
        return m
    }
    val now = remember(data.sessions, data.exerciseMuscles, start) { countsFor(start) }
    val prev = remember(data.sessions, data.exerciseMuscles, start) { countsFor(start.minusWeeks(1)) }
    val groups = (now.keys + prev.keys).sortedWith(compareByDescending<String> { now[it] ?: 0 }.thenByDescending { prev[it] ?: 0 })
    val max = (groups.maxOfOrNull { maxOf(now[it] ?: 0, prev[it] ?: 0) } ?: 0).coerceAtLeast(1)

    Surface(color = androidx.compose.ui.graphics.Color(0xFF161618), shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Sets per muscle", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text(
                        when (weeksBack) { 0 -> "This week"; 1 -> "Last week"; else -> "Week of ${start.nice()}" } + " · ${now.values.sum()} ${if (now.values.sum() == 1) "set" else "sets"}",
                        color = Palette.Grey, fontSize = 12.sp,
                    )
                }
                IconBox("‹", { weeksBack++ }, Palette.Blue)
                IconBox("›", { if (weeksBack > 0) weeksBack-- }, if (weeksBack > 0) Palette.Blue else Palette.Raised)
            }
            if (groups.isEmpty()) {
                Text("No gym sets this week yet.", color = Palette.Grey, fontSize = 13.sp)
            }
            groups.forEach { g ->
                val n = now[g] ?: 0
                val p = prev[g] ?: 0
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(g, color = androidx.compose.ui.graphics.Color.White, fontSize = 13.sp, maxLines = 1, modifier = Modifier.width(92.dp))
                    BoxWithConstraints(Modifier.weight(1f).height(14.dp)) {
                        val full = maxWidth
                        Box(Modifier.fillMaxSize().background(Palette.Raised, androidx.compose.foundation.shape.RoundedCornerShape(4.dp)))
                        if (n > 0) Box(Modifier.width(full * (n.toFloat() / max)).fillMaxHeight().background(Palette.Blue, androidx.compose.foundation.shape.RoundedCornerShape(4.dp)))
                        if (p > 0) Box(Modifier.offset(x = full * (p.toFloat() / max) - 1.dp).width(2.dp).fillMaxHeight().background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.6f)))
                    }
                    Text("$n", color = androidx.compose.ui.graphics.Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.width(30.dp))
                }
            }
            if (groups.isNotEmpty()) Text("White line = the week before", color = Palette.Grey, fontSize = 11.sp)
        }
    }
}
