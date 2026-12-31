package com.example.bamachat.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.bamachat.data.local.*
import java.time.LocalDate
import kotlinx.coroutines.delay

@Composable
internal fun PersonalTasksDialog(
    tasks: List<ChatTaskEntity>,
    titles: Map<String, String>,
    currentId: String?,
    canSwitch: Boolean,
    onPlan: (ChatTaskEntity) -> Unit,
    onDone: (ChatTaskEntity, Boolean) -> Unit,
    onRemove: (ChatTaskEntity) -> Unit,
    onOpen: (String) -> Unit,
    onClose: () -> Unit
) {
    var byDate by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ChatTaskEntity?>(null) }
    val today by produceState(LocalDate.now().toEpochDay()) {
        while (true) {
            delay(60_000)
            value = LocalDate.now().toEpochDay()
        }
    }
    val sorted = remember(tasks, byDate) { tasks.sortedWith(taskOrder(byDate)) }
    val edit = editing?.takeIf { it in tasks }
    if (edit != null) {
        TaskPlanDialog(edit, onSave = { editing = null; onPlan(it) }, onClose = { editing = null })
        return
    }
    var removing by remember { mutableStateOf<ChatTaskEntity?>(null) }
    val target = removing?.takeIf { it in tasks }
    if (target != null) {
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Aufgabe entfernen?") },
            text = { Text(target.text) },
            confirmButton = {
                TextButton(onClick = { removing = null; onRemove(target) }) { Text("Entfernen") }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Abbrechen") } }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Meine Aufgaben") },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                if (tasks.isEmpty()) {
                    item { Text("Öffne im Chat das Menü „Mehr“ und speichere eine Aufgabe aus dem Chat-Rückblick.") }
                } else {
                    item {
                        TextButton(onClick = { byDate = !byDate }) {
                            Text(if (byDate) "Sortiert nach Datum · Wechseln" else "Sortiert nach Priorität · Wechseln")
                        }
                    }
                    if (!canSwitch) item {
                        Text("Beende die laufende Antwort oder sende bzw. leere deinen Entwurf vor dem Chatwechsel.")
                    }
                    for (done in listOf(false, true)) {
                        val group = sorted.filter { it.done == done }
                        if (group.isEmpty()) continue
                        item {
                            val label = if (done) "Erledigt" else "Offen"
                            Text("$label (${group.size})", Modifier.padding(vertical = 8.dp),
                                style = MaterialTheme.typography.titleMedium)
                        }
                        items(group) { task ->
                            val id = task.conversationId
                            Column(Modifier.fillMaxWidth()) {
                                Row(
                                    Modifier.fillMaxWidth().toggleable(
                                        value = done,
                                        role = Role.Checkbox,
                                        onValueChange = { onDone(task, it) }
                                    ).heightIn(min = 48.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(checked = done, onCheckedChange = null)
                                    Text(task.text, Modifier.padding(start = 12.dp))
                                }
                                val late = task.overdue(today)
                                Text(
                                    listOfNotNull(
                                        taskPriorities[task.priority],
                                        task.dueDay?.let {
                                            val date = LocalDate.ofEpochDay(it).format(taskDateFormat)
                                            if (late) "Überfällig seit $date" else "Fällig am $date"
                                        },
                                        task.reminderMinute?.let { "Erinnerung ${minuteLabel(it)}" }
                                    ).joinToString(" · "),
                                    color = if (late) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                if (!done) {
                                    TextButton(onClick = { editing = task }) { Text("Planen") }
                                }
                                Text(titles[id] ?: "Chat nicht verfügbar", style = MaterialTheme.typography.bodySmall)
                                TextButton(
                                    onClick = { onOpen(id) },
                                    enabled = id in titles && (canSwitch || id == currentId)
                                ) { Text(if (id == currentId) "Zurück zum Chat" else "Chat öffnen") }
                                TextButton(onClick = { removing = task }) { Text("Entfernen") }
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Schließen") } }
    )
}
