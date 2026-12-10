package com.trainlog.app.ui

import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.trainlog.app.data.AppData
import com.trainlog.app.data.Store
import com.trainlog.app.data.TemplateExercise
import com.trainlog.app.data.WorkoutTemplate
import com.trainlog.app.data.muscleOf
import com.trainlog.app.data.newId

private class EditRow(val id: Long, val name: String, sets: String, reps: String, weight: String) {
    var sets by mutableStateOf(sets)
    var reps by mutableStateOf(reps)
    var weight by mutableStateOf(weight)
}

@Composable
fun TemplateEditor(data: AppData, id: Long?, nav: Nav) {
    val existing = remember(id) { data.templates.find { it.id == id } }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    val rows = remember {
        mutableStateListOf<EditRow>().apply {
            existing?.exercises?.forEach {
                add(EditRow(newId(), it.name, it.sets.toString(), it.reps.toString(), if (it.weight == 0.0) "" else fmtNum(it.weight)))
            }
        }
    }
    var picker by remember { mutableStateOf(false) }
    var swapIndex by remember { mutableStateOf<Int?>(null) }
    var viewing by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    // Exercise page shown on top of the editor so unsaved edits are kept.
    viewing?.let { n ->
        BackHandler { viewing = null }
        ExerciseScreen(data, n, Nav(push = {}, pop = { viewing = null }))
        return
    }

    ScreenScaffold(
        title = if (existing == null) "New template" else "Edit template",
        onBack = nav.pop,
        actions = {
            TextButton(
                enabled = name.isNotBlank() && rows.isNotEmpty(),
                onClick = {
                    Store.saveTemplate(
                        WorkoutTemplate(
                            id = existing?.id ?: newId(),
                            name = name.trim(),
                            exercises = rows.map {
                                TemplateExercise(
                                    name = it.name,
                                    sets = it.sets.toIntOrNull()?.coerceIn(1, 20) ?: 3,
                                    reps = it.reps.toIntOrNull()?.coerceAtLeast(1) ?: 8,
                                    weight = it.weight.toDoubleOrNull() ?: 0.0,
                                )
                            },
                        ),
                    )
                    nav.pop()
                },
            ) { Text("Save") }
        },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize().imePadding(),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column {
                    TitleField(name, { name = it }, "Template name (e.g. Upper A)")
                    StatStrip(listOf(
                        Stat("Exercises", "${rows.size}"),
                        Stat("Sets", "${rows.sumOf { it.sets.toIntOrNull() ?: 0 }}"),
                    ))
                }
            }
            itemsIndexed(rows, key = { _, r -> r.id }) { i, r ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                r.name,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Palette.Blue,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).clickable { viewing = r.name },
                            )
                            IconBox("⇄", { swapIndex = i })
                            if (i > 0) IconBox("↑", { rows.add(i - 1, rows.removeAt(i)) })
                            if (i < rows.lastIndex) IconBox("↓", { rows.add(i + 1, rows.removeAt(i)) })
                            IconBox("✕", { rows.removeAt(i) }, Palette.Grey)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumberField(r.sets, { r.sets = it }, Modifier.weight(1f), label = "Sets", decimal = false)
                            NumberField(r.reps, { r.reps = it }, Modifier.weight(1f), label = "Reps", decimal = false)
                            NumberField(r.weight, { r.weight = it }, Modifier.weight(1f), label = "kg")
                        }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 12.dp)) {
                    SlimButton("+  Add Exercise", { picker = true })
                    Text(
                        "Leave kg blank for bodyweight. When you start the workout, each exercise is pre-filled with what you lifted last time.",
                        fontSize = 12.sp,
                        color = Palette.Grey,
                        modifier = Modifier.padding(top = 8.dp, start = 2.dp),
                    )
                }
            }
            if (existing != null) {
                item {
                    TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Delete template", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    if (picker) {
        ExercisePicker(
            data,
            onPick = { n -> rows.add(EditRow(newId(), n, "3", "8", "")); picker = false },
            onDismiss = { picker = false },
        )
    }
    swapIndex?.let { i ->
        val old = rows.getOrNull(i)
        if (old != null) {
            ExercisePicker(
                data,
                onPick = { n -> rows[i] = EditRow(newId(), n, old.sets, old.reps, ""); swapIndex = null },
                onDismiss = { swapIndex = null },
                initialGroup = muscleOf(data, old.name),
                title = "Swap ${old.name}",
            )
        }
    }
    if (confirmDelete && existing != null) {
        ConfirmDialog(
            title = "Delete template?",
            text = "\"${existing.name}\" will be removed. Your workout history is kept.",
            confirm = "Delete",
            onConfirm = { Store.deleteTemplate(existing.id); nav.pop() },
            onDismiss = { confirmDelete = false },
        )
    }
}
