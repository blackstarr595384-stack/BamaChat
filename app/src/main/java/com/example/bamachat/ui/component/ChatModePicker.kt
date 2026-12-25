package com.example.bamachat.ui.component

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.Alignment
import com.example.bamachat.shared.core.QuickActionInterpreter
import com.example.bamachat.shared.core.QuickActionSuggestion
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.bamachat.ui.viewmodel.ChatViewModel.ExtensionQuickAction

private val ExtensionQuickAction.description: String
    get() = when (this) {
        ExtensionQuickAction.AUTO -> "Passt die Antwort an deine Frage an."
        ExtensionQuickAction.RESEARCH -> "Sucht im Web nach aktuellen Informationen."
        ExtensionQuickAction.CODE_REVIEW -> "Prüft Code auf Fehler und schlägt Tests vor."
        ExtensionQuickAction.PLAN -> "Ordnet die nächsten Schritte nach Priorität."
    }

@Composable
internal fun ChatModePicker(
    current: ExtensionQuickAction,
    onSelect: (ExtensionQuickAction) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.padding(4.dp)) {
        AssistChip(
            onClick = { expanded = true },
            label = { Text("Modus: ${current.label}") },
            leadingIcon = { Icon(Icons.Default.AutoAwesome, null, Modifier.size(18.dp)) }
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            Text(
                "Deine Auswahl bleibt aktiv, bis du sie änderst.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall
            )
            ExtensionQuickAction.entries.forEach { action ->
                DropdownMenuItem(
                    modifier = Modifier.semantics { selected = action == current },
                    text = {
                        Column(Modifier.padding(vertical = 8.dp)) {
                            Text(action.label, style = MaterialTheme.typography.titleSmall)
                            Text(
                                action.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    trailingIcon = {
                        if (action == current) Icon(Icons.Default.Check, null)
                    },
                    onClick = {
                        expanded = false
                        onSelect(action)
                    }
                )
            }
        }
    }
}

@Composable
internal fun DraftModeHint(draft: String, onSelect: (ExtensionQuickAction) -> Unit) {
    if (draft.isBlank()) return
    // Keep dismissal across edits, without retaining a copy of the draft.
    var dismissed by remember { mutableStateOf(false) }
    if (dismissed) return
    val action = remember(draft) {
        when (QuickActionInterpreter.suggestForDraft(draft)) {
            QuickActionSuggestion.CODE_REVIEW -> ExtensionQuickAction.CODE_REVIEW
            QuickActionSuggestion.PLAN -> ExtensionQuickAction.PLAN
            QuickActionSuggestion.RESEARCH -> ExtensionQuickAction.RESEARCH
            QuickActionSuggestion.AUTO, null -> null
        }
    } ?: return

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(
            onClick = { onSelect(action) },
            modifier = Modifier.weight(1f)
        ) {
            Text("${action.label} als Modus speichern")
        }
        IconButton(onClick = { dismissed = true }) {
            Icon(Icons.Default.Close, contentDescription = "Vorschlag ausblenden")
        }
    }
}
