@file:OptIn(ExperimentalLayoutApi::class)

package com.trainlog.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trainlog.app.data.AppData
import com.trainlog.app.data.BodyEntry
import com.trainlog.app.data.BodyMetric
import com.trainlog.app.data.Profile
import com.trainlog.app.data.Store
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val bodyChartDate = DateTimeFormatter.ofPattern("d MMM", Locale.UK)

private enum class Range(val label: String, val days: Long?) { M1("1M", 30), M3("3M", 91), Y1("1Y", 365), ALL("All", null) }

private fun AppData.series(m: BodyMetric): List<Pair<LocalDate, Double>> =
    body.mapNotNull { e -> e.values[m]?.let { e.date to it } }.sortedBy { it.first }

private fun AppData.latest(m: BodyMetric): Double? = series(m).lastOrNull()?.second

private fun fmtVal(v: Double, m: BodyMetric) = fmtNum(v) + if (m.unit == "%") "%" else " ${m.unit}"

/** Body tab: weight, BMI, goal, a chart for any measurement, and the history. */
@Composable
fun BodyScreen(data: AppData) {
    var editing by remember { mutableStateOf<BodyEntry?>(null) }
    var editProfile by remember { mutableStateOf(false) }
    var metric by remember { mutableStateOf(BodyMetric.WEIGHT) }
    var range by remember { mutableStateOf(Range.M3) }
    val today = LocalDate.now()
    val history = remember(data.body) { data.body.sortedByDescending { it.date } }
    val tracked = remember(data.body) { BodyMetric.entries.filter { m -> m == BodyMetric.WEIGHT || data.body.any { m in it.values } } }

    fun logToday() {
        editing = data.body.find { it.date == today } ?: BodyEntry(date = today)
    }

    ScreenScaffold("Body", actions = {
        TextButton(onClick = { logToday() }) { Text("+ Log", fontSize = 17.sp) }
    }) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { WeightCard(data, onLog = { logToday() }, onProfile = { editProfile = true }) }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(tracked) { m ->
                        FilterChip(selected = metric == m, onClick = { metric = m }, label = { Text(m.label) })
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${metric.label} (${metric.unit})", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            Range.entries.forEach { r ->
                                Text(
                                    r.label,
                                    color = if (r == range) Palette.Blue else Palette.Grey,
                                    fontWeight = if (r == range) FontWeight.Bold else null,
                                    modifier = Modifier.clickable { range = r }.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                        val all = data.series(metric)
                        val from = range.days?.let { today.minusDays(it) }
                        val pts = all.filter { from == null || !it.first.isBefore(from) }
                        LineChart(pts.map { it.first.format(bodyChartDate) to it.second.toFloat() }, Palette.Blue)
                        if (pts.size >= 2) {
                            val diff = pts.last().second - pts.first().second
                            val sign = if (diff > 0) "+" else if (diff < 0) "−" else "±"
                            Text(
                                "$sign${fmtNum(abs(diff))} ${metric.unit} since ${pts.first().first.nice()} · low ${fmtNum(pts.minOf { it.second })} · high ${fmtNum(pts.maxOf { it.second })}",
                                color = Palette.Grey,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }

            item { SectionTitle("History", Modifier.padding(top = 4.dp)) }
            if (history.isEmpty()) {
                item { Text("Tap \"+ Log\" to record your weight and measurements.", color = Palette.Grey) }
            }
            items(history, key = { it.id }) { e ->
                val w = e.values[BodyMetric.WEIGHT]
                val others = e.values.filterKeys { it != BodyMetric.WEIGHT }.entries.sortedBy { it.key.ordinal }
                    .joinToString(" · ") { (m, v) -> "${m.label} ${fmtVal(v, m)}" }
                ActivityLine(
                    "${e.date.nice()}" + (w?.let { " · ${fmtNum(it)} kg" } ?: ""),
                    listOf(others, e.notes).filter { it.isNotBlank() }.joinToString("\n").ifBlank { "Tap to edit" },
                    Palette.Blue,
                ) { editing = e }
            }
        }
    }

    editing?.let { e -> BodyDialog(data, e, isNew = data.body.none { it.id == e.id }) { editing = null } }
    if (editProfile) ProfileDialog(data.profile) { editProfile = false }
}

@Composable
private fun WeightCard(data: AppData, onLog: () -> Unit, onProfile: () -> Unit) {
    val series = data.series(BodyMetric.WEIGHT)
    val current = series.lastOrNull()
    val today = LocalDate.now()
    val monthAgo = series.lastOrNull { !it.first.isAfter(today.minusDays(30)) } ?: series.firstOrNull()
    val week = series.filter { !it.first.isBefore(today.minusDays(6)) }
    val h = data.profile.heightCm
    val goal = data.profile.goalWeightKg
    val bmi = if (current != null && h != null && h > 0) current.second / ((h / 100) * (h / 100)) else null

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f).clickable(onClick = onLog)) {
                    Text("Weight", color = Palette.Grey, fontSize = 13.sp)
                    Text(
                        current?.let { "${fmtNum(it.second)} kg" } ?: "—",
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(current?.let { "Last logged ${it.first.nice()}" } ?: "Tap to log your weight", color = Palette.Grey, fontSize = 13.sp)
                }
                if (current != null && monthAgo != null && monthAgo.first != current.first) {
                    val diff = current.second - monthAgo.second
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            (if (diff > 0) "▲ " else if (diff < 0) "▼ " else "") + "${fmtNum(abs(diff))} kg",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                        Text("since ${monthAgo.first.nice()}", color = Palette.Grey, fontSize = 12.sp)
                    }
                }
            }
            HorizontalDivider(color = Palette.Raised)
            Row(Modifier.fillMaxWidth().clickable(onClick = onProfile), horizontalArrangement = Arrangement.SpaceAround) {
                StatBox(h?.let { "${fmtNum(it)}" } ?: "—", "height cm")
                StatBox(bmi?.let { String.format(Locale.UK, "%.1f", it) } ?: "—", "BMI")
                StatBox(
                    if (week.size >= 2) fmtNum(Math.round(week.map { it.second }.average() * 10) / 10.0) else "—",
                    "7-day avg",
                )
                StatBox(goal?.let { fmtNum(it) } ?: "—", "goal kg")
            }
            if (goal != null && current != null) {
                val left = goal - current.second
                Text(
                    if (abs(left) < 0.05) "🎯 At your goal weight" else "🎯 ${fmtNum(abs(left))} kg to ${if (left > 0) "gain" else "lose"}",
                    color = Palette.Blue,
                    fontSize = 14.sp,
                )
            }
            if (h == null) Text("Tap the row above to set your height and goal.", color = Palette.Grey, fontSize = 13.sp)
        }
    }
}

@Composable
private fun BodyDialog(data: AppData, initial: BodyEntry, isNew: Boolean, onDismiss: () -> Unit) {
    var date by remember { mutableStateOf(initial.date) }
    val fields = remember {
        mutableStateMapOf<BodyMetric, String>().apply { initial.values.forEach { (m, v) -> put(m, fmtNum(v)) } }
    }
    var notes by remember { mutableStateOf(initial.notes) }
    var more by remember { mutableStateOf(initial.values.keys.any { it != BodyMetric.WEIGHT } || initial.notes.isNotBlank()) }
    var confirmDelete by remember { mutableStateOf(false) }

    @Composable
    fun field(m: BodyMetric, modifier: Modifier) {
        NumberField(
            value = fields[m].orEmpty(),
            onChange = { fields[m] = it },
            label = "${m.label} (${m.unit})",
            placeholder = data.latest(m)?.let { fmtNum(it) },
            decimal = m != BodyMetric.RESTING_HR,
            modifier = modifier,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Log measurements" else "Edit measurements") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DateRow(date, { date = it })
                field(BodyMetric.WEIGHT, Modifier.fillMaxWidth())
                if (!more) {
                    TextButton(onClick = { more = true }) { Text("+ Body fat, tape measurements, resting HR") }
                } else {
                    BodyMetric.entries.drop(1).chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { m -> field(m, Modifier.weight(1f)) }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    Text("Tap a box to see your last measurement in grey. Measure the same way each time (e.g. morning, before eating).", color = Palette.Grey, fontSize = 12.sp)
                    OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                }
                if (!isNew) {
                    TextButton(onClick = { confirmDelete = true }) { Text("Delete entry", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            val values = fields.mapNotNull { (m, s) -> s.toDoubleOrNull()?.takeIf { it > 0 }?.let { m to it } }.toMap()
            TextButton(enabled = values.isNotEmpty(), onClick = {
                Store.upsertBody(initial.copy(date = date, values = values, notes = notes.trim()))
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete this entry?",
            text = "Measurements for ${initial.date.nice()} will be removed.",
            confirm = "Delete",
            onConfirm = { Store.deleteBody(initial.id); onDismiss() },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun ProfileDialog(p: Profile, onDismiss: () -> Unit) {
    var h by remember { mutableStateOf(p.heightCm?.let { fmtNum(it) } ?: "") }
    var g by remember { mutableStateOf(p.goalWeightKg?.let { fmtNum(it) } ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Height & goal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField(h, { h = it }, Modifier.fillMaxWidth(), label = "Height (cm)")
                NumberField(g, { g = it }, Modifier.fillMaxWidth(), label = "Goal weight (kg) — optional")
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Store.setProfile(Profile(h.toDoubleOrNull()?.takeIf { it > 0 }, g.toDoubleOrNull()?.takeIf { it > 0 }))
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
