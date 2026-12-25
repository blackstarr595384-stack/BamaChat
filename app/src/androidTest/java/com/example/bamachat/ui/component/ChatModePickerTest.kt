package com.example.bamachat.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.example.bamachat.ui.theme.BamaChatTheme
import com.example.bamachat.ui.viewmodel.ChatViewModel.ExtensionQuickAction
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class ChatModePickerTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun checkDisplayConfiguration() {
        if (InstrumentationRegistry.getArguments().getString("verifyNarrowDisplay") == "true") {
            val config = compose.activity.resources.configuration
            assertEquals(320, config.screenWidthDp)
            assertEquals(1.45f, config.fontScale, 0f)
        }
    }

    @Test
    fun modesExplainAndUpdateSelection() {
        val mode = mutableStateOf(ExtensionQuickAction.AUTO)
        compose.setContent {
            BamaChatTheme {
                ChatModePicker(mode.value) { mode.value = it }
            }
        }
        var previous = "Auto"
        for (next in listOf("Research", "Code Review", "Plan", "Auto")) {
            compose.onNodeWithText("Modus: $previous").assertIsDisplayed().performClick()
            compose.onNodeWithText(previous).assertIsSelected()
            compose.onNodeWithText("Prüft Code auf Fehler und schlägt Tests vor.")
                .performScrollTo().assertIsDisplayed()
            compose.onNodeWithText(next).performScrollTo().assertIsNotSelected().performClick()
            compose.onNodeWithText("Modus: $next").assertIsDisplayed()
            compose.onNodeWithText(previous).assertDoesNotExist()
            previous = next
        }
    }

    @Test
    fun draftHintRequiresConsentAndResetsAfterClearing() {
        val draft = mutableStateOf("fun add() = 42")
        val selections = mutableListOf<ExtensionQuickAction>()
        compose.setContent {
            BamaChatTheme {
                DraftModeHint(draft.value) { selections.add(it) }
            }
        }
        compose.onNodeWithText("Code Review als Modus speichern").assertIsDisplayed()
        compose.onNodeWithContentDescription("Vorschlag ausblenden").performClick()
        compose.runOnIdle { draft.value += " + 1" }
        compose.onNodeWithText("Code Review als Modus speichern").assertDoesNotExist()
        compose.runOnIdle { draft.value = "" }
        compose.runOnIdle { draft.value = "Erstelle einen Plan" }
        compose.runOnIdle { assertEquals(0, selections.size) }
        compose.onNodeWithText("Plan als Modus speichern").performClick()
        compose.runOnIdle { assertEquals(listOf(ExtensionQuickAction.PLAN), selections) }
    }
}
