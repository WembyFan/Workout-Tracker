package com.trainlog.app.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trainlog.app.data.AppData
import com.trainlog.app.data.GymSession
import com.trainlog.app.data.SetEntry
import com.trainlog.app.data.exerciseNotes
import com.trainlog.app.data.muscleOf
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong

private val exChartDate = DateTimeFormatter.ofPattern("d MMM", Locale.UK)

private enum class ExMetric(val label: String, val unit: String) {
    HEAVIEST("Heaviest weight", "kg"),
    SET_VOLUME("Best set volume", "kg"),
    E1RM("Est. 1RM", "kg"),
    SESSION_VOLUME("Session volume", "kg"),
    REPS("Most reps", "reps"),
}

/** One session's work on this exercise. */
private class ExDay(val date: LocalDate, val sessionId: Long, val sets: List<SetEntry>)

private fun historyOf(data: AppData, name: String): List<ExDay> =
    data.sessions
        .sortedWith(compareBy<GymSession> { it.date }.thenBy { it.startMillis })
        .mapNotNull { s ->
            val sets = s.exercises.filter { it.name.equals(name, ignoreCase = true) }.flatMap { it.sets }
            if (sets.isEmpty()) null else ExDay(s.date, s.id, sets)
        }

private fun ExMetric.of(sets: List<SetEntry>): Double = when (this) {
    ExMetric.HEAVIEST -> sets.maxOf { it.w }
    ExMetric.SET_VOLUME -> sets.maxOf { it.w * it.r }
    ExMetric.E1RM -> sets.maxOf { e1rm(it) }
    ExMetric.SESSION_VOLUME -> sets.sumOf { it.w * it.r }
    ExMetric.REPS -> sets.maxOf { it.r }.toDouble()
}

private fun kg(v: Double) = "${fmtNum(v)} kg"
private fun setLine(s: SetEntry) = (if (s.w == 0.0) "BW" else kg(s.w)) + " × ${s.r}"

/** Graphs, personal records and history for one exercise. */
@Composable
fun ExerciseScreen(data: AppData, name: String, nav: Nav) {
    var metric by rememberSaveable { mutableStateOf(ExMetric.HEAVIEST) }
    val history = remember(data.sessions, name) { historyOf(data, name) }
    val muscle = muscleOf(data, name)
    val notes = exerciseNotes(data, name)

    ScreenScaffold(name, onBack = nav.pop) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (muscle != null || notes.isNotBlank()) {
                item {
                    Column {
                        muscle?.let { Text(it, color = Palette.Grey, fontSize = 14.sp) }
                        if (notes.isNotBlank()) Text("ℹ $notes", color = Palette.Grey, fontSize = 14.sp, fontStyle = FontStyle.Italic)
                    }
                }
            }
            if (history.isEmpty()) {
                item { Text("No finished sets of $name yet. Tick some sets and finish a workout to see graphs and records here.", color = Palette.Grey) }
                return@LazyColumn
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ExMetric.entries) { m ->
                        Surface(
                            onClick = { metric = m },
                            color = if (metric == m) Palette.Blue else Palette.Raised,
                            shape = RoundedCornerShape(9.dp),
                        ) { Text(m.label, color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF161618))) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("${metric.label} (${metric.unit})", fontWeight = FontWeight.SemiBold)
                        val pts = history.takeLast(30).map { it.date.format(exChartDate) to metric.of(it.sets).toFloat() }
                        LineChart(pts, Palette.Blue)
                        val best = history.maxBy { metric.of(it.sets) }
                        Text(
                            "Best: ${fmtNum(metric.of(best.sets).roundTo1())} ${metric.unit} on ${best.date.nice()}" +
                                if (history.size > 30) " · showing last 30 sessions" else "",
                            color = Palette.Grey,
                            fontSize = 13.sp,
                        )
                    }
                }
            }

            item { Records(history) }
            item { RepRecords(history) }

            item { SectionTitle("History", Modifier.padding(top = 4.dp)) }
            items(history.reversed(), key = { it.sessionId }) { day ->
                ActivityLine(
                    day.date.nice(),
                    day.sets.joinToString("\n") { s -> setLine(s) + (s.rpe?.let { " @ ${fmtNum(it)}" } ?: "") },
                    Palette.Blue,
                ) { nav.push(Route.Session(day.sessionId)) }
            }
        }
    }
}

private fun Double.roundTo1() = Math.round(this * 10) / 10.0

@Composable
private fun Records(history: List<ExDay>) {
    val all = history.flatMap { d -> d.sets.map { d.date to it } }
    val heaviest = all.maxWith(compareBy<Pair<LocalDate, SetEntry>> { it.second.w }.thenBy { it.second.r })
    val bestSet = all.maxBy { it.second.w * it.second.r }
    val best1rm = all.maxBy { e1rm(it.second) }
    val bestSession = history.maxBy { d -> d.sets.sumOf { it.w * it.r } }
    val mostReps = all.maxWith(compareBy<Pair<LocalDate, SetEntry>> { it.second.r }.thenBy { it.second.w })
    val weighted = heaviest.second.w > 0

    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF161618))) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Personal records", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            if (weighted) {
                Pr("Heaviest weight", setLine(heaviest.second), heaviest.first)
                Pr("Best set volume", "${setLine(bestSet.second)} = ${kg((bestSet.second.w * bestSet.second.r).roundTo1())}", bestSet.first)
                Pr("Best est. 1RM", kg(e1rm(best1rm.second).roundToLong().toDouble()) + "  (${setLine(best1rm.second)})", best1rm.first)
                Pr("Best session volume", kg(bestSession.sets.sumOf { it.w * it.r }.roundToLong().toDouble()) + "  (${bestSession.sets.size} sets)", bestSession.date)
            }
            Pr("Most reps", setLine(mostReps.second), mostReps.first)
            HorizontalDivider(color = Palette.Raised)
            Row {
                Text("${history.size} sessions · ${all.size} sets", color = Palette.Grey, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text("Since ${history.first().date.nice()}", color = Palette.Grey, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun Pr(label: String, value: String, date: LocalDate) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = Palette.Grey, fontSize = 13.sp)
            Text(value, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(date.nice(), color = Palette.Grey, fontSize = 13.sp)
    }
}

/** Heaviest weight you've moved for at least N reps. */
@Composable
private fun RepRecords(history: List<ExDay>) {
    val all = history.flatMap { d -> d.sets.map { d.date to it } }.filter { it.second.w > 0 }
    if (all.isEmpty()) return
    // For each rep count, the heaviest set with at least that many reps. Keep only rows where that
    // set was done for exactly that many reps, so the table isn't full of repeats.
    val rows = (1..all.maxOf { it.second.r }).mapNotNull { n ->
        all.filter { it.second.r >= n }.maxWithOrNull(compareBy<Pair<LocalDate, SetEntry>> { it.second.w }.thenBy { it.second.r })
            ?.takeIf { it.second.r == n }?.let { n to it }
    }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF161618))) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Best weight for reps", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Row {
                Text("REPS", Modifier.width(64.dp), color = Palette.Grey, fontSize = 12.sp)
                Text("BEST", Modifier.weight(1f), color = Palette.Grey, fontSize = 12.sp)
                Text("DATE", color = Palette.Grey, fontSize = 12.sp)
            }
            rows.forEach { (n, p) ->
                Row {
                    Text("$n", Modifier.width(64.dp), color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(setLine(p.second), Modifier.weight(1f), color = Color.White)
                    Text(p.first.nice(), color = Palette.Grey, fontSize = 13.sp)
                }
            }
        }
    }
}
