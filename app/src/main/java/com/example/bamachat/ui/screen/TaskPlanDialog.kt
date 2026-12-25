package com.example.bamachat.ui.screen

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.bamachat.data.local.*
import com.example.bamachat.service.taskNotificationsEnabled
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

internal val taskDateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
internal fun minuteLabel(minute: Int): String =
    LocalTime.of(minute / 60, minute % 60).format(DateTimeFormatter.ofPattern("HH:mm"))

@Composable
internal fun TaskPlanDialog(task: ChatTaskEntity, onSave: (ChatTaskEntity) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    var priority by remember { mutableIntStateOf(task.priority) }
    var day by remember { mutableStateOf(task.dueDay?.let { LocalDate.ofEpochDay(it) }) }
    var minute by remember { mutableStateOf(task.reminderMinute) }
    var warning by remember { mutableStateOf<String?>(null) }
    var blocked by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf<android.app.Dialog?>(null) }
    DisposableEffect(Unit) { onDispose { picker?.dismiss() } }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        blocked = !context.taskNotificationsEnabled()
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Aufgabe planen") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(task.text)
                Text("Priorität", style = MaterialTheme.typography.titleMedium)
                taskPriorities.forEachIndexed { index, label ->
                    FilterChip(selected = index == priority, onClick = { priority = index }, label = { Text(label) })
                }
                OutlinedButton(onClick = {
                    val initial = day ?: LocalDate.now()
                    picker = DatePickerDialog(context, { _, y, m, d ->
                        day = LocalDate.of(y, m + 1, d)
                        warning = null
                    }, initial.year, initial.monthValue - 1, initial.dayOfMonth).also { it.show() }
                }) { Text(day?.let { "Fällig am ${it.format(taskDateFormat)}" } ?: "Fälligkeit wählen") }
                if (day != null) {
                    TextButton(onClick = { day = null; minute = null; warning = null; blocked = false }) {
                        Text("Datum entfernen")
                    }
                    OutlinedButton(onClick = {
                        val initial = minute ?: 540
                        picker = TimePickerDialog(context, { _, h, m ->
                            minute = h * 60 + m
                            warning = null
                            if (!context.taskNotificationsEnabled()) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }, initial / 60, initial % 60, true).also { it.show() }
                    }) { Text(minute?.let { "Erinnerung um ${minuteLabel(it)}" } ?: "Erinnerungszeit wählen") }
                    if (minute != null) {
                        Text("Einmal am Fälligkeitstag, Ortszeit. Android kann die Zustellung verzögern.")
                        TextButton(onClick = { minute = null; warning = null; blocked = false }) {
                            Text("Erinnerung entfernen")
                        }
                        if (blocked) {
                            Text("Benachrichtigungen sind gesperrt. Aktiviere sie oder entferne die Erinnerung.")
                            TextButton(onClick = {
                                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                            }) { Text("Einstellungen öffnen") }
                        }
                    }
                }
                warning?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val date = day?.toEpochDay()
                val time = minute
                when {
                    time != null && (date == null || reminderTime(date, time) <= System.currentTimeMillis()) ->
                        warning = "Bitte wähle eine zukünftige Erinnerungszeit."
                    time != null && !context.taskNotificationsEnabled() -> blocked = true
                    else -> onSave(task.copy(priority = priority, dueDay = date, reminderMinute = time))
                }
            }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Abbrechen") } }
    )
}
