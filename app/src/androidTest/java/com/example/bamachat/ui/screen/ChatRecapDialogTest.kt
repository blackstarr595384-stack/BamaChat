package com.example.bamachat.ui.screen

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import com.example.bamachat.data.local.ChatTaskEntity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.example.bamachat.data.model.ChatMessage
import com.example.bamachat.ui.theme.BamaChatTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ChatRecapDialogTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun onlyInsertsAfterTapAndOmitsSystemMessages() {
        val saved = mutableStateOf(emptySet<String>())
        val prompts = mutableListOf<String>()
        compose.setContent {
            BamaChatTheme {
                ChatRecapDialog(
                    messages = listOf(
                        ChatMessage(text = "Interner Kontext", isUser = false, role = "system"),
                        ChatMessage(text = "TODO: Navigation testen", isUser = true)
                    ),
                    onClose = {},
                    savedTasks = saved.value,
                    onSave = { saved.value = setOf(it) },
                    onInsert = { prompts.add(it) }
                )
            }
        }
        compose.onNodeWithText("Interner Kontext", substring = true).assertDoesNotExist()
        compose.onNodeWithText("• Navigation testen").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Aufgabe speichern").performScrollTo().performClick()
        compose.onNodeWithText("Bereits gespeichert").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, prompts.size) }
        val question = "Wie gehen wir diese Aufgabe an? „Navigation testen“"
        compose.onNodeWithText(question).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(question), prompts) }
    }

    @Test fun taskStatusAndSourceRespectDraftGuard() {
        val task = mutableStateOf(ChatTaskEntity("source", "guest:test", "Navigation testen", 1L))
        val canSwitch = mutableStateOf(false)
        var opened: String? = null
        compose.setContent {
            BamaChatTheme {
                PersonalTasksDialog(
                    tasks = listOf(task.value),
                    titles = mapOf("source" to "Entwicklung"),
                    currentId = "other",
                    canSwitch = canSwitch.value,
                    onPlan = { task.value = it },
                    onDone = { item, done -> task.value = item.copy(done = done) },
                    onRemove = {},
                    onOpen = { opened = it },
                    onClose = {}
                )
            }
        }
        compose.onNodeWithText("Planen").performClick()
        compose.onNodeWithText("Hoch").performScrollTo().performClick()
        compose.onNodeWithText("Speichern").performClick()
        compose.onNodeWithText("Hoch").assertIsDisplayed()
        compose.onNodeWithText("Sortiert nach Priorität · Wechseln").performClick()
        compose.onNodeWithText("Sortiert nach Datum · Wechseln").assertIsDisplayed()
        compose.onNodeWithText("Chat öffnen").assertIsNotEnabled()
        compose.onNodeWithText("Navigation testen").performClick()
        compose.onNodeWithText("Erledigt (1)").assertIsDisplayed()
        compose.onNodeWithText("Navigation testen").performClick()
        compose.onNodeWithText("Offen (1)").assertIsDisplayed()
        compose.runOnIdle { canSwitch.value = true }
        compose.onNodeWithText("Chat öffnen").performClick()
        compose.runOnIdle { assertEquals("source", opened) }
    }
}
