package com.example.bamachat.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bamachat.ui.component.settings.SettingsInfoCard
import com.example.bamachat.ui.component.settings.SettingsNavigationRow
import com.example.bamachat.ui.component.settings.SettingsSectionTitle
import com.example.bamachat.ui.component.settings.SettingsTopBar
import com.example.bamachat.ui.component.settings.settingsScreenContentPadding
import com.example.bamachat.data.provider.chat.LegacyOllamaGuard
import com.example.bamachat.ui.viewmodel.SettingsViewModel
import com.example.bamachat.ui.viewmodel.ChatProviderSelectionViewModel
import com.example.bamachat.util.STANDARD_PROVIDER_SETTINGS_PATH

@Composable
fun AiModelSettingsScreen(
    settingsViewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenChatProviderSelection: () -> Unit,
    onOpenProviderManagement: () -> Unit,
    onOpenLegacySettings: () -> Unit,
    chatProviderViewModel: ChatProviderSelectionViewModel = androidx.hilt.navigation.compose.hiltViewModel()
) {
    val provider by settingsViewModel.aiProvider.collectAsStateWithLifecycle()
    val multiProvider by settingsViewModel.multiProviderEnabled.collectAsStateWithLifecycle()
    val openRouterModel by settingsViewModel.selectedOpenRouterModel.collectAsStateWithLifecycle()
    val openCodeModel by settingsViewModel.openCodeModel.collectAsStateWithLifecycle()
    val chatProviderState by chatProviderViewModel.uiState.collectAsStateWithLifecycle()
    val model = when (provider) {
        "OpenRouter" -> openRouterModel
        "OpenCode" -> openCodeModel
        "Ollama" -> "Noch nicht eingerichtet"
        else -> "Vom Anbieter vorgegeben"
    }

    Scaffold(
        modifier = Modifier.testTag("ai_models_screen"),
        topBar = { SettingsTopBar(title = "KI und Modelle", onBack = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding).imePadding(),
            contentPadding = settingsScreenContentPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { SettingsSectionTitle("IM CHAT VERWENDETER ANBIETER") }
            item {
                SettingsNavigationRow(
                    modifier = Modifier.testTag("open_chat_provider_selection"),
                    title = "Anbieter für Chat auswählen",
                    description = chatProviderState.summary,
                    icon = Icons.Default.Chat,
                    onClick = onOpenChatProviderSelection
                )
            }
            chatProviderState.warning?.let { warning ->
                item { SettingsInfoCard(warning, accent = MaterialTheme.colorScheme.error) }
            }
            item {
                SettingsInfoCard(
                    text = if (chatProviderState.legacySelected && provider == "Ollama") {
                        LegacyOllamaGuard.MESSAGE
                    } else if (chatProviderState.legacySelected) {
                        if (multiProvider) {
                            "BamaFlow Standard: automatischer Anbieterwechsel aktiv. Anbieter und Modell richten sich nach den eingerichteten Zugängen. Verbindung nicht geprüft."
                        } else {
                            "Standard-Konfiguration: $provider\nHinterlegtes Modell: $model\nVerbindung nicht geprüft."
                        }
                    } else {
                        "Chat-Auswahl: ${chatProviderState.summary}\nVerbindung nicht geprüft."
                    }
                )
            }
            item {
                SettingsInfoCard(
                    text = "API-Schlüssel für BamaFlow Standard hinterlegst du unter $STANDARD_PROVIDER_SETTINGS_PATH. Eigene Anbieter verwenden die ausdrücklich ausgewählte Verbindung und das gewählte Modell.",
                    accent = MaterialTheme.colorScheme.tertiary
                )
            }
            item { SettingsSectionTitle("ANBIETER") }
            item {
                SettingsNavigationRow(
                    modifier = Modifier.testTag("open_provider_management"),
                    title = "Anbieter verwalten",
                    description = "Integrierte und eigene OpenAI-kompatible Anbieter verwalten",
                    icon = Icons.Default.Cloud,
                    onClick = onOpenProviderManagement
                )
            }
            item {
                SettingsNavigationRow(
                    title = "Erweiterte Standard-Einstellungen",
                    description = "API-Schlüssel, Standard-Anbieter und automatischen Wechsel verwalten",
                    icon = Icons.Default.Settings,
                    onClick = onOpenLegacySettings
                )
            }
            item {
                SettingsInfoCard(
                    text = "Cloud-Anbieter benötigen in der Regel Internet und einen eigenen Schlüssel. Lokale Anbieter können im Heimnetz betrieben werden."
                )
            }
        }
    }
}
