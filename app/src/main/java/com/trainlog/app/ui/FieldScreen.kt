@file:OptIn(ExperimentalLayoutApi::class)

package com.trainlog.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.trainlog.app.data.AppData
import com.trainlog.app.data.CardioEntry
import com.trainlog.app.data.CardioType
import com.trainlog.app.data.Dated
import com.trainlog.app.data.RugbyEntry
import com.trainlog.app.data.RugbyKind
import com.trainlog.app.data.Store
import java.time.LocalDate
import kotlin.math.roundToInt

fun newCardio(date: LocalDate = LocalDate.now()) =
    CardioEntry(date = date, type = CardioType.RUN, distanceKm = 0.0, durationMin = 0.0)

fun newRugby(kind: RugbyKind, date: LocalDate = LocalDate.now()) =
    RugbyEntry(date = date, kind = kind, durationMin = if (kind == RugbyKind.MATCH) 80 else 90, rpe = if (kind == RugbyKind.MATCH) 8 else 6)

/** A plain "rugby training" mark for the calendar: no minutes or RPE. Tap it later to add details. */
fun rugbyMark(date: LocalDate) = RugbyEntry(date = date, kind = RugbyKind.TRAINING, durationMin = 0, rpe = 0)

/** "Cardio / Rugby" tab. */
@Composable
fun FieldScreen(data: AppData) {
    var editCardio by remember { mutableStateOf<CardioEntry?>(null) }
    var editRugby by remember { mutableStateOf<RugbyEntry?>(null) }
    val today = LocalDate.now()
    val feed: List<Dated> = remember(data.cardio, data.rugby) {
        (data.cardio + data.rugby).sortedByDescending { it.date }
    }
    val upcoming = feed.filter { it.date.isAfter(today) }.sortedBy { it.date }
    val past = feed.filter { !it.date.isAfter(today) }

    ScreenScaffold("Cardio & Rugby") { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { editCardio = newCardio() }, modifier = Modifier.weight(1f)) { Text("+ Cardio") }
                    Button(
                        onClick = { Store.upsertRugby(rugbyMark(today)) },
                        colors = ButtonDefaults.buttonColors(containerColor = ActivityColors.Training),
                        modifier = Modifier.weight(1f),
                    ) { Text("+ Training") }
                    Button(
                        onClick = { editRugby = newRugby(RugbyKind.MATCH) },
                        colors = ButtonDefaults.buttonColors(containerColor = ActivityColors.Match),
                        modifier = Modifier.weight(1f),
                    ) { Text("+ Match") }
                }
            }
            item { FieldStats(data, today) }
            if (upcoming.isNotEmpty()) {
                item { SectionTitle("Coming up") }
                items(upcoming, key = { "u" + keyOf(it) }) { e -> FeedLine(e, { editCardio = it }, { editRugby = it }) }
            }
            item { SectionTitle("Recent") }
            if (past.isEmpty()) {
                item { Text("Log a run, training session or match and it shows up here.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(past.take(100), key = { "p" + keyOf(it) }) { e -> FeedLine(e, { editCardio = it }, { editRugby = it }) }
        }
    }

    editCardio?.let { e -> CardioDialog(e, isNew = data.cardio.none { it.id == e.id }) { editCardio = null } }
    editRugby?.let { e -> RugbyDialog(e, isNew = data.rugby.none { it.id == e.id }) { editRugby = null } }
}

private fun keyOf(e: Dated): Long = when (e) {
    is CardioEntry -> e.id
    is RugbyEntry -> e.id
    else -> e.hashCode().toLong()
}

@Composable
private fun FeedLine(e: Dated, onCardio: (CardioEntry) -> Unit, onRugby: (RugbyEntry) -> Unit) {
    when (e) {
        is CardioEntry -> ActivityLine("${e.date.nice()} · ${e.title()}", e.subtitle(), ActivityColors.Cardio) { onCardio(e) }
        is RugbyEntry -> ActivityLine("${e.date.nice()} · ${e.title()}", e.subtitle(), e.color()) { onRugby(e) }
    }
}

@Composable
private fun FieldStats(data: AppData, today: LocalDate) {
    val monthStart = today.withDayOfMonth(1)
    val monthCardio = data.cardio.filter { it.date.inRange(monthStart, today) }
    val season = rugbySeasonStart(today)
    val seasonRugby = data.rugby.filter { it.date.inRange(season, today) }
    val matches = seasonRugby.filter { it.kind == RugbyKind.MATCH }
    val w = matches.count { (it.scoreFor ?: -1) > (it.scoreAgainst ?: Int.MAX_VALUE) }
    val l = matches.count { it.scoreFor != null && it.scoreAgainst != null && it.scoreFor < it.scoreAgainst }
    val d = matches.count { it.scoreFor != null && it.scoreFor == it.scoreAgainst }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("This month", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                StatBox("${monthCardio.size}", "cardio sessions")
                StatBox(fmtKm(monthCardio.sumOf { it.distanceKm }), "km")
                StatBox(fmtMinutes(monthCardio.sumOf { it.durationMin }).replace(" min", "m"), "time")
            }
            HorizontalDivider()
            Text("Rugby season (since ${season.year} Aug)", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                StatBox("${seasonRugby.count { it.kind == RugbyKind.TRAINING }}", "trainings")
                StatBox("${matches.size}", "matches")
                StatBox("$w-$d-$l", "W-D-L")
            }
        }
    }
}

@Composable
fun CardioDialog(initial: CardioEntry, isNew: Boolean, onDismiss: () -> Unit) {
    var type by remember { mutableStateOf(initial.type) }
    var date by remember { mutableStateOf(initial.date) }
    var km by remember { mutableStateOf(if (initial.distanceKm > 0) fmtNum(initial.distanceKm) else "") }
    var time by remember { mutableStateOf(durationText(initial.durationMin)) }
    var notes by remember { mutableStateOf(initial.notes) }
    val kmVal = km.toDoubleOrNull() ?: 0.0
    val minVal = parseDuration(time) ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Log cardio" else "Edit cardio") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DateRow(date, { date = it })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CardioType.entries.forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text("${t.emoji} ${t.label}") })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(km, { km = it }, Modifier.weight(1f), label = "Distance km")
                    NumberField(time, { time = it }, Modifier.weight(1f), label = "Time (mm:ss)", allowColon = true)
                }
                pace(kmVal, minVal)?.let { Text("Pace: $it", color = MaterialTheme.colorScheme.primary) }
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                enabled = kmVal > 0 || minVal > 0,
                onClick = {
                    Store.upsertCardio(initial.copy(type = type, date = date, distanceKm = kmVal, durationMin = minVal, notes = notes.trim()))
                    onDismiss()
                },
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (!isNew) {
                    TextButton(onClick = { Store.deleteCardio(initial.id); onDismiss() }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
fun RugbyDialog(initial: RugbyEntry, isNew: Boolean, onDismiss: () -> Unit) {
    var kind by remember { mutableStateOf(initial.kind) }
    var date by remember { mutableStateOf(initial.date) }
    var minutes by remember { mutableStateOf(if (initial.durationMin > 0) initial.durationMin.toString() else "") }
    var rpe by remember { mutableFloatStateOf(initial.rpe.toFloat()) }
    var opponent by remember { mutableStateOf(initial.opponent) }
    var sf by remember { mutableStateOf(initial.scoreFor?.toString() ?: "") }
    var sa by remember { mutableStateOf(initial.scoreAgainst?.toString() ?: "") }
    var notes by remember { mutableStateOf(initial.notes) }
    val future = date.isAfter(LocalDate.now())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Log rugby" else "Edit rugby") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DateRow(date, { date = it }, allowFuture = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = kind == RugbyKind.TRAINING, onClick = { kind = RugbyKind.TRAINING }, label = { Text("Training") })
                    FilterChip(selected = kind == RugbyKind.MATCH, onClick = { kind = RugbyKind.MATCH }, label = { Text("Match") })
                }
                if (future) {
                    Text("Future date: this is saved as a planned session.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                NumberField(minutes, { minutes = it }, Modifier.fillMaxWidth(), label = if (kind == RugbyKind.MATCH) "Minutes played" else "Duration (min)", decimal = false)
                if (kind == RugbyKind.MATCH) {
                    OutlinedTextField(opponent, { opponent = it }, label = { Text("Opponent") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (!future) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            NumberField(sf, { sf = it }, Modifier.weight(1f), label = "Us", decimal = false)
                            Text("–", fontWeight = FontWeight.Bold)
                            NumberField(sa, { sa = it }, Modifier.weight(1f), label = "Them", decimal = false)
                        }
                    }
                }
                if (!future) {
                    Text("Effort (RPE): ${rpe.roundToInt()} / 10 · ${rpeLabel(rpe.roundToInt())}")
                    Slider(value = rpe, onValueChange = { rpe = it }, valueRange = 1f..10f, steps = 8)
                }
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Store.upsertRugby(
                    initial.copy(
                        kind = kind,
                        date = date,
                        durationMin = minutes.toIntOrNull() ?: 0,
                        rpe = rpe.roundToInt(),
                        opponent = if (kind == RugbyKind.MATCH) opponent.trim() else "",
                        scoreFor = if (kind == RugbyKind.MATCH) sf.toIntOrNull() else null,
                        scoreAgainst = if (kind == RugbyKind.MATCH) sa.toIntOrNull() else null,
                        notes = notes.trim(),
                    ),
                )
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (!isNew) {
                    TextButton(onClick = { Store.deleteRugby(initial.id); onDismiss() }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

private fun rpeLabel(v: Int) = when (v) {
    in 1..2 -> "very easy"
    in 3..4 -> "easy"
    in 5..6 -> "moderate"
    in 7..8 -> "hard"
    9 -> "very hard"
    else -> "max"
}
