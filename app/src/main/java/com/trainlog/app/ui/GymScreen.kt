package com.trainlog.app.ui

import kotlin.math.roundToLong
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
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
    Surface(
        onClick = onResume,
        color = Palette.Blue.copy(alpha = 0.16f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Workout in progress", color = Palette.Blue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("${a.title} · started ${timeOf(a.startMillis)}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            Surface(onClick = onResume, color = Palette.Blue, shape = RoundedCornerShape(10.dp), modifier = Modifier.height(38.dp)) {
                Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    Text("Resume", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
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
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                val a = data.active
                if (a != null) {
                    ActiveBanner(a) { nav.push(Route.Workout) }
                } else {
                    SlimButton("+  Start empty workout", { Store.startWorkout(null); nav.push(Route.Workout) })
                }
            }
            val today = LocalDate.now()
            val todayPlan = if (data.active == null && data.sessions.none { it.date == today }) plannedTemplate(data, today) else null
            if (todayPlan != null) {
                item { TodayPlanCard(todayPlan, canStart = true) { Store.startWorkout(todayPlan); nav.push(Route.Workout) } }
            }
            item {
                SectionTitle("Templates") {
                    Text("+ New", color = Palette.Blue, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { nav.push(Route.Template(null)) }.padding(horizontal = 8.dp, vertical = 6.dp))
                }
            }
            if (data.templates.isEmpty()) {
                item { Text("No templates yet. Make one, or save a finished workout as a template.", color = Palette.Grey, fontSize = 13.sp) }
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
            item { SectionTitle("Weekly plan", Modifier.padding(top = 6.dp)) }
            item { WeeklyPlanCard(data) }
            item { SectionTitle("History", Modifier.padding(top = 6.dp)) }
            if (sessions.isEmpty()) {
                item { Text("Finished workouts show up here.", color = Palette.Grey, fontSize = 13.sp) }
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
    // Tap the card to edit; the pill starts it.
    Surface(onClick = onEdit, color = Color(0xFF161618), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false))
                    if (days.isNotEmpty()) Text("  ·  Every $days", color = Palette.Blue, fontSize = 13.sp, maxLines = 1)
                }
                Text(
                    t.exercises.joinToString(" · ") { "${it.name} ${it.sets}×${it.reps}" },
                    color = Palette.Grey,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Surface(
                onClick = onStart,
                enabled = canStart,
                color = if (canStart) Palette.Blue else Palette.Raised,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(36.dp),
            ) {
                Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    Text("Start", color = if (canStart) Color.White else Palette.Grey, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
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
    var editTime by remember { mutableStateOf(false) }
    if (editTime) {
        DurationDialog(
            title = "Workout time",
            initialMin = s.durationMin,
            onSave = { Store.setSessionDuration(s.id, it); editTime = false },
            onDismiss = { editTime = false },
        )
    }
    ScreenScaffold(s.title, onBack = nav.pop, actions = {
        TextButton(onClick = { confirmDelete = true }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
    }) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column {
                    Text(
                        "${s.date.format(longDate)} · ${timeOf(s.startMillis)}–${timeOf(s.endMillis)}",
                        color = Palette.Grey, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp),
                    )
                    StatStrip(listOf(
                        Stat("Duration ✎", if (s.durationMin > 0) fmtMinutes(s.durationMin.toDouble()) else "<1 min", highlight = true, onClick = { editTime = true }),
                        Stat("Volume", "${fmtNum(s.exercises.sumOf { e -> e.sets.sumOf { it.w * it.r } }.roundToLong().toDouble())} kg"),
                        Stat("Sets", "${s.totalSets}"),
                    ))
                }
            }
            items(s.exercises, key = { it.id }) { e ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(e.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Palette.Blue, modifier = Modifier.clickable { nav.push(Route.Exercise(e.name)) })
                    Row(Modifier.padding(top = 2.dp)) {
                        Text("SET", Modifier.width(44.dp), color = Palette.Grey, fontSize = 12.sp)
                        Text("WEIGHT × REPS", Modifier.weight(1f), color = Palette.Grey, fontSize = 12.sp)
                        Text("RPE", color = Palette.Grey, fontSize = 12.sp)
                    }
                    e.sets.forEachIndexed { i, set ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                .background(if (i % 2 == 0) Palette.Raised.copy(alpha = 0.55f) else Color.Transparent)
                                .padding(vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${i + 1}", Modifier.width(44.dp).padding(start = 10.dp), color = Palette.Grey, fontWeight = FontWeight.SemiBold)
                            Text((if (set.w == 0.0) "Bodyweight" else "${fmtNum(set.w)} kg") + " × ${set.r}", Modifier.weight(1f), color = Color.White, fontSize = 15.sp)
                            Text(set.rpe?.let { fmtNum(it) } ?: "–", Modifier.padding(end = 10.dp), color = Palette.Grey, fontSize = 15.sp)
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
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(44.dp),
                    shape = RoundedCornerShape(10.dp),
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
