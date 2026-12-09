@file:OptIn(ExperimentalLayoutApi::class)

package com.trainlog.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trainlog.app.data.AppData
import com.trainlog.app.data.Defaults
import com.trainlog.app.data.Store
import com.trainlog.app.data.exerciseNotes
import com.trainlog.app.data.muscleGroups
import com.trainlog.app.data.muscleOf

private const val UNGROUPED = "No group yet"

/**
 * Step 1: list of muscle groups. Step 2: tap one to see its exercises and pick.
 * Typing in the search box searches every group. "+ Add exercise" makes a new one.
 * Tap ✎ on an exercise to change its group or notes.
 */
@Composable
fun ExercisePicker(data: AppData, onPick: (String) -> Unit, onDismiss: () -> Unit, initialGroup: String? = null, title: String = "Add exercise") {
    var query by remember { mutableStateOf("") }
    var openGroup by remember { mutableStateOf(initialGroup) }
    var editing by remember { mutableStateOf<String?>(null) }   // existing exercise being edited
    var adding by remember { mutableStateOf(false) }

    val all = remember(data) {
        (data.sessions.flatMap { s -> s.exercises.map { it.name } } +
            data.templates.flatMap { t -> t.exercises.map { it.name } } +
            data.customExercises + Defaults.exercises)
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
    }
    val byGroup = remember(data, all) { all.groupBy { muscleOf(data, it) ?: UNGROUPED } }
    val groups = muscleGroups(data) + (if (byGroup.containsKey(UNGROUPED)) listOf(UNGROUPED) else emptyList())
    val q = query.trim()

    AlertDialog(
        // Back steps out of a group before closing the picker.
        onDismissRequest = { if (openGroup != null && q.isEmpty()) openGroup = null else onDismiss() },
        title = {
            if (openGroup != null && q.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "←",
                        fontSize = 24.sp,
                        color = Palette.Blue,
                        modifier = Modifier.clickable { openGroup = null }.padding(end = 12.dp),
                    )
                    Text(openGroup!!)
                }
            } else {
                Text(title)
            }
        },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search all exercises") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.heightIn(max = 400.dp)) {
                    when {
                        // Searching: matching exercises from every group.
                        q.isNotEmpty() -> {
                            val hits = all.filter { it.contains(q, ignoreCase = true) }
                            items(hits, key = { "s_$it" }) { name ->
                                ExerciseRow(name, muscleOf(data, name) ?: UNGROUPED, exerciseNotes(data, name), { onPick(name) }, { editing = name })
                            }
                            if (hits.isEmpty()) {
                                item { Text("No match. Tap \"+ Add exercise\" to make \"$q\".", color = Palette.Grey, modifier = Modifier.padding(vertical = 12.dp)) }
                            }
                        }
                        // Step 1: muscle groups.
                        openGroup == null -> {
                            items(groups, key = { "g_$it" }) { g ->
                                val count = byGroup[g]?.size ?: 0
                                Row(
                                    Modifier.fillMaxWidth().clickable { openGroup = g }.padding(vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(g, Modifier.weight(1f), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                                    Text("$count", color = Palette.Grey, fontSize = 15.sp)
                                    Text("  ›", color = Palette.Grey, fontSize = 20.sp)
                                }
                                HorizontalDivider(color = Palette.Raised)
                            }
                        }
                        // Step 2: exercises in the chosen group.
                        else -> {
                            val names = byGroup[openGroup].orEmpty()
                            items(names, key = { "e_$it" }) { name ->
                                ExerciseRow(name, null, exerciseNotes(data, name), { onPick(name) }, { editing = name })
                            }
                            if (names.isEmpty()) {
                                item { Text("Nothing here yet. Tap \"+ Add exercise\".", color = Palette.Grey, modifier = Modifier.padding(vertical = 12.dp)) }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = { TextButton(onClick = { adding = true }) { Text("+ Add exercise") } },
    )

    editing?.let { name ->
        ExerciseEditDialog(
            data = data,
            existingName = name,
            initialGroup = muscleOf(data, name),
            onSaved = {},
            onDismiss = { editing = null },
        )
    }
    if (adding) {
        ExerciseEditDialog(
            data = data,
            existingName = null,
            initialName = q,
            initialGroup = openGroup?.takeIf { it != UNGROUPED },
            onSaved = { name -> onPick(name) },
            onDismiss = { adding = false },
        )
    }
}

@Composable
private fun ExerciseRow(name: String, group: String?, notes: String, onPick: () -> Unit, onEdit: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onPick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, color = Color.White, fontSize = 16.sp)
            val sub = listOfNotNull(group, notes.takeIf { it.isNotBlank() }).joinToString(" · ")
            if (sub.isNotEmpty()) {
                Text(sub, color = Palette.Grey, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text("✎", color = Palette.Grey, fontSize = 18.sp, modifier = Modifier.clickable(onClick = onEdit).padding(horizontal = 10.dp, vertical = 6.dp))
    }
}

/**
 * Add a new exercise (existingName = null) or edit an existing one's muscle group and notes.
 * [onSaved] gets the exercise name.
 */
@Composable
fun ExerciseEditDialog(
    data: AppData,
    existingName: String?,
    initialGroup: String?,
    onSaved: (String) -> Unit,
    onDismiss: () -> Unit,
    initialName: String = "",
) {
    val isNew = existingName == null
    var name by remember { mutableStateOf(existingName ?: initialName) }
    var group by remember { mutableStateOf(initialGroup) }
    var newGroup by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf(existingName?.let { exerciseNotes(data, it) } ?: "") }
    val groups = muscleGroups(data)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "New exercise" else existingName) },
        text = {
            Column(Modifier.heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isNew) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Exercise name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text("Muscle group", color = Palette.Grey, fontSize = 13.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    groups.forEach { g ->
                        FilterChip(
                            selected = group == g && newGroup.isBlank(),
                            onClick = { group = if (group == g) null else g; newGroup = "" },
                            label = { Text(g) },
                        )
                    }
                }
                OutlinedTextField(
                    value = newGroup,
                    onValueChange = { newGroup = it },
                    label = { Text("Or a new group") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (setup, cues…)") },
                    placeholder = { Text("e.g. seat on 4, pause at chest", fontStyle = FontStyle.Italic) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    val n = existingName ?: name.trim()
                    if (isNew) Store.addCustomExercise(n)
                    Store.setMuscle(n, newGroup.trim().ifBlank { group })
                    Store.setExerciseNotes(n, notes)
                    onSaved(n)
                    onDismiss()
                },
            ) { Text(if (isNew) "Add" else "Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
