package com.trainlog.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.trainlog.app.data.AppData
import com.trainlog.app.data.ActiveWorkout
import com.trainlog.app.data.GymSession
import com.trainlog.app.data.Store
import com.trainlog.app.data.TemplateExercise
import com.trainlog.app.data.WorkoutTemplate
import com.trainlog.app.data.plannedTemplate
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

fun timeOf(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(timeFmt)

@Composable
fun ActiveBanner(a: ActiveWorkout, onResume: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Workout in progress", style = MaterialTheme.typography.labelLarge)
                Text("${a.title} · started ${timeOf(a.startMillis)}", fontWeight = FontWeight.SemiBold)
            }
            Button(onClick = onResume) { Text("Resume") }
        }
    }
}

@Composable
fun GymScreen(data: AppData, nav: Nav) {
    val sessions = remember(data.sessions) {
        data.sessions.sortedWith(compareByDescending<GymSession> { it.date }.thenByDescending { it.startMillis })
    }
    ScreenScaffold("Gym") { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                val a = data.active
                if (a != null) {
                    ActiveBanner(a) { nav.push(Route.Workout) }
                } else {
                    Button(
                        onClick = { Store.startWorkout(null); nav.push(Route.Workout) },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text("Start empty workout") }
                }
            }
            val today = LocalDate.now()
            val todayPlan = if (data.active == null && data.sessions.none { it.date == today }) plannedTemplate(data, today) else null
            if (todayPlan != null) {
                item { TodayPlanCard(todayPlan, canStart = true) { Store.startWorkout(todayPlan); nav.push(Route.Workout) } }
            }
            item {
                SectionTitle("Templates") {
                    TextButton(onClick = { nav.push(Route.Template(null)) }) { Text("+ New") }
                }
            }
            if (data.templates.isEmpty()) {
                item { Text("No templates yet. Make one, or save a finished workout as a template.") }
            }
            items(data.templates, key = { it.id }) { t ->
                TemplateCard(
                    t,
                    days = weekdaysOf(data, t.id),
                    canStart = data.active == null,
                    onStart = { Store.startWorkout(t); nav.push(Route.Workout) },
                    onEdit = { nav.push(Route.Template(t.id)) },
                )
            }
            item { SectionTitle("Weekly plan", Modifier.padding(top = 8.dp)) }
            item { WeeklyPlanCard(data) }
            item { SectionTitle("History", Modifier.padding(top = 8.dp)) }
            if (sessions.isEmpty()) {
                item { Text("Finished workouts show up here.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(sessions, key = { it.id }) { s ->
                ActivityLine("${s.date.nice()} · ${s.title}", s.subtitle(), ActivityColors.Gym) {
                    nav.push(Route.Session(s.id))
                }
            }
        }
    }
}

@Composable
private fun TemplateCard(t: WorkoutTemplate, days: String, canStart: Boolean, onStart: () -> Unit, onEdit: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(t.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (days.isNotEmpty()) Text("📅 Every $days", style = MaterialTheme.typography.bodySmall, color = Palette.Blue)
            Text(
                t.exercises.joinToString(" · ") { "${it.name} ${it.sets}×${it.reps}" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onStart, enabled = canStart) { Text("Start") }
                OutlinedButton(onClick = onEdit) { Text("Edit") }
            }
        }
    }
}

@Composable
fun SessionScreen(data: AppData, id: Long, nav: Nav) {
    val s = data.sessions.find { it.id == id }
    if (s == null) {
        LaunchedEffect(Unit) { nav.pop() }
        return
    }
    val ctx = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    ScreenScaffold(s.title, onBack = nav.pop, actions = {
        TextButton(onClick = { confirmDelete = true }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
    }) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column {
                    Text(s.date.format(longDate), style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${timeOf(s.startMillis)}–${timeOf(s.endMillis)} · ${s.subtitle()}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(s.exercises, key = { it.id }) { e ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(e.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Palette.Blue, modifier = Modifier.clickable { nav.push(Route.Exercise(e.name)) })
                        e.sets.forEachIndexed { i, set ->
                            Row {
                                Text("${i + 1}", Modifier.width(28.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(if (set.w == 0.0) "Bodyweight" else "${fmtNum(set.w)} kg", Modifier.weight(1f))
                                Text("× ${set.r}" + (set.rpe?.let { "  @ ${fmtNum(it)}" } ?: ""), Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            item {
                OutlinedButton(
                    onClick = {
                        Store.saveTemplate(
                            WorkoutTemplate(
                                name = s.title,
                                exercises = s.exercises.map { e ->
                                    TemplateExercise(
                                        name = e.name,
                                        sets = e.sets.size,
                                        reps = e.sets.firstOrNull()?.reps ?: 8,
                                        weight = e.sets.maxOfOrNull { it.w } ?: 0.0,
                                    )
                                },
                            ),
                        )
                        toast(ctx, "Saved as template \"${s.title}\"")
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Save as template") }
            }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete workout?",
            text = "This removes ${s.title} on ${s.date.nice()} from your history.",
            confirm = "Delete",
            onConfirm = { Store.deleteSession(s.id) },
            onDismiss = { confirmDelete = false },
        )
    }
}
