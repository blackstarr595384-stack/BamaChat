package com.example.bamachat.ui.screen

import androidx.activity.ComponentActivity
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
        val prompts = mutableListOf<String>()
        compose.setContent {
            BamaChatTheme {
                ChatRecapDialog(
                    messages = listOf(
                        ChatMessage(text = "Interner Kontext", isUser = false, role = "system"),
                        ChatMessage(text = "TODO: Navigation testen", isUser = true)
                    ),
                    onClose = {},
                    onInsert = { prompts.add(it) }
                )
            }
        }
        compose.onNodeWithText("Interner Kontext", substring = true).assertDoesNotExist()
        compose.onNodeWithText("• Navigation testen").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, prompts.size) }
        val question = "Wie gehen wir diese Aufgabe an? „Navigation testen“"
        compose.onNodeWithText(question).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(question), prompts) }
    }
}
