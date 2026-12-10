package com.trainlog.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trainlog.app.data.AppData
import com.trainlog.app.data.Store
import com.trainlog.app.data.WorkoutTemplate
import com.trainlog.app.data.plannedTemplate
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

fun dayName(dow: Int, short: Boolean = false): String =
    DayOfWeek.of(dow).getDisplayName(if (short) TextStyle.SHORT else TextStyle.FULL, Locale.UK)

/** Weekdays a template is on in the weekly plan, e.g. "Mon, Thu". */
fun weekdaysOf(d: AppData, templateId: Long): String =
    d.weeklyPlan.filterValues { it == templateId }.keys.sorted().joinToString(", ") { dayName(it, short = true) }

/** Radio list of templates plus "Nothing". */
@Composable
private fun TemplateChoices(templates: List<WorkoutTemplate>, selected: Long?, onSelect: (Long?) -> Unit) {
    Column {
        (templates.map { it.id to it.name } + (null to "Nothing planned")).forEach { (id, name) ->
            Row(
                Modifier.fillMaxWidth().clickable { onSelect(id) }.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = selected == id, onClick = { onSelect(id) })
                Text(name, color = if (id == null) Palette.Grey else Color.White, fontSize = 16.sp)
            }
        }
    }
}

/** Schedule a template on one date, optionally repeating every week on that weekday. */
@Composable
fun ScheduleDialog(data: AppData, date: LocalDate, onDismiss: () -> Unit) {
    val dow = date.dayOfWeek.value
    var choice by remember { mutableStateOf(plannedTemplate(data, date)?.id) }
    var repeat by remember { mutableStateOf(data.weeklyPlan[dow] != null && data.weeklyPlan[dow] == choice) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Plan ${date.nice()}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (data.templates.isEmpty()) {
                    Text("Make a template in the Gym tab first.", color = Palette.Grey)
                } else {
                    TemplateChoices(data.templates, choice) { choice = it }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Palette.Raised)
                    Row(
                        Modifier.fillMaxWidth().clickable { repeat = !repeat },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = repeat, onCheckedChange = { repeat = it })
                        Text("Repeat every ${dayName(dow)}")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = data.templates.isNotEmpty(), onClick = {
                if (repeat) Store.setWeeklyPlan(dow, choice)
                Store.planDate(date, choice)
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Gym tab: Monday–Sunday, each with its template. Tap a day to change it. */
@Composable
fun WeeklyPlanCard(data: AppData) {
    var editing by remember { mutableStateOf<Int?>(null) }
    val today = LocalDate.now().dayOfWeek.value
    // One row of seven day tiles; tap a day to pick its template.
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for (dow in 1..7) {
            val t = data.weeklyPlan[dow]?.let { id -> data.templates.find { it.id == id } }
            val isToday = dow == today
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (t != null) Palette.Blue.copy(alpha = 0.18f) else Color(0xFF161618))
                    .then(if (isToday) Modifier.border(1.5.dp, Palette.Blue, RoundedCornerShape(10.dp)) else Modifier)
                    .clickable { editing = dow }
                    .padding(vertical = 9.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    dayName(dow, short = true),
                    color = if (isToday) Palette.Blue else Palette.Grey,
                    fontSize = 12.sp,
                    fontWeight = if (isToday) FontWeight.Bold else null,
                )
                Text(
                    t?.name ?: "–",
                    color = if (t != null) Color.White else Palette.Grey,
                    fontSize = 12.sp,
                    fontWeight = if (t != null) FontWeight.SemiBold else null,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
    editing?.let { dow ->
        var choice by remember(dow) { mutableStateOf(data.weeklyPlan[dow]) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Every ${dayName(dow)}") },
            text = {
                if (data.templates.isEmpty()) Text("Make a template first.", color = Palette.Grey)
                else Column(Modifier.verticalScroll(rememberScrollState())) { TemplateChoices(data.templates, choice) { choice = it } }
            },
            confirmButton = { TextButton(onClick = { Store.setWeeklyPlan(dow, choice); editing = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }
}

/** "Today: Push" card with a Start button. */
@Composable
fun TodayPlanCard(t: WorkoutTemplate, canStart: Boolean, onStart: () -> Unit) {
    Surface(color = Palette.Blue.copy(alpha = 0.16f), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Planned for today", color = Palette.Blue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(t.name + "  ·  ${t.exercises.size} exercises", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            Surface(onClick = onStart, enabled = canStart, color = Palette.Blue, shape = RoundedCornerShape(10.dp), modifier = Modifier.height(38.dp)) {
                Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    Text("Start", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
