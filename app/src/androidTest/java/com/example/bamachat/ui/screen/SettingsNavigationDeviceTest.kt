package com.example.bamachat.ui.screen

import android.util.Log
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText as hasTextMatcher
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.example.bamachat.MainActivity
import com.example.bamachat.ensureFirebaseInitialized
import com.example.bamachat.ui.viewmodel.BamaVoiceViewModel
import com.example.bamachat.voice.VoiceSessionState
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsNavigationDeviceTest {
    private val composeRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val testRules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            ensureFirebaseInitialized(ApplicationProvider.getApplicationContext())
        }
    }).around(composeRule)

    @Before
    fun checkDisplayConfiguration() {
        val config = composeRule.activity.resources.configuration
        Log.i("SettingsNavigationTest", "widthDp=${config.screenWidthDp} fontScale=${config.fontScale}")
        if (InstrumentationRegistry.getArguments().getString("verifyNarrowDisplay") == "true") {
            assertEquals("Displaybreite aus der Activity-Konfiguration", 320, config.screenWidthDp)
            assertEquals("Schriftfaktor aus der Activity-Konfiguration", 1.45f, config.fontScale, 0f)
        }
    }

    @Test
    fun chatAndSettingsNavigationRemainsStableAcrossAllEntrypoints() {
        enterApp()
        openBottomDestination("bottom_nav_chat", "chat_screen")
        assertBottomDestinationSelected("bottom_nav_chat")
        assertVoiceIdle()

        openBottomDestination("bottom_nav_settings", "settings_overview_screen")
        assertBottomDestinationSelected("bottom_nav_settings")
        openBottomDestination("bottom_nav_chat", "chat_screen")
        assertBottomDestinationSelected("bottom_nav_chat")

        openSettingsFromChatMenu()
        checkSettingsDetails()
        openBottomDestination("bottom_nav_chat", "chat_screen")
        assertBottomDestinationSelected("bottom_nav_chat")

        openVoiceAudioSettings()
        openBottomDestination("bottom_nav_chat", "chat_screen")
        assertBottomDestinationSelected("bottom_nav_chat")

        openVoiceAudioSettings()
        checkVoiceSettingsDetails()
        pressBack()
        waitForTag("settings_overview_screen")
        pressBack()
        waitForTag("chat_screen")

        repeat(5) {
            openBottomDestination("bottom_nav_settings", "settings_overview_screen")
            assertBottomDestinationSelected("bottom_nav_settings")
            openBottomDestination("bottom_nav_chat", "chat_screen")
            assertBottomDestinationSelected("bottom_nav_chat")
        }

        assertVoiceIdle()
    }

    @Test
    fun billingActionsStayReadableOnNarrowDisplay() {
        enterApp()
        openBottomDestination("bottom_nav_settings", "settings_overview_screen")
        composeRule.onNodeWithTag("settings_overview_list", useUnmergedTree = true)
            .performScrollToNode(hasTestTag("settings_category_ai"))
        composeRule.onNodeWithText("KI und Modelle").performClick()
        composeRule.onNode(hasScrollToNodeAction(), useUnmergedTree = true)
            .performScrollToNode(hasTextMatcher("Erweiterte Standard-Einstellungen"))
        composeRule.onNodeWithText("Erweiterte Standard-Einstellungen").performClick()
        waitForTag("settings_detail_screen")
        val refresh = composeRule.onNodeWithText("Billing aktualisieren").performScrollTo()
        refresh.assertIsDisplayed()
        val labels = listOf("Pro 7,99€", "Expert 19,99€", "100 Credits", "300 Credits", "1000 Credits")
        val bounds = labels.associateWith {
            composeRule.onNodeWithText(it, useUnmergedTree = true).getUnclippedBoundsInRoot()
        }
        val config = composeRule.activity.resources.configuration
        val status = listOf("Play Billing noch nicht verbunden", "Play Billing verbunden").single(::hasText)
        val statusBounds = composeRule.onNodeWithText(status).getUnclippedBoundsInRoot()
        val gap = refresh.getUnclippedBoundsInRoot().top - statusBounds.bottom
        android.util.Log.i("BillingLayout", "width=${config.screenWidthDp} font=${config.fontScale} status=$status gap=$gap labels=$bounds")

        // A collapsed label can grow even when the overall row still fits the screen.
        bounds.forEach { (label, box) ->
            assertTrue("$label needs visible width", box.right > box.left)
            assertTrue("$label must fit within two lines", box.bottom - box.top <= 48.dp * config.fontScale)
            composeRule.onNodeWithText(label, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        }
        listOf("Plan:", "Credits:").forEach { label ->
            composeRule.onNodeWithText(label, substring = true).performScrollTo().assertIsDisplayed()
        }
        refresh.performScrollTo().assertIsDisplayed()
    }

    private fun checkSettingsDetails() {
        composeRule.onNodeWithTag("settings_overview_list", useUnmergedTree = true)
            .performScrollToNode(hasTestTag("settings_category_general"))
        composeRule.onNodeWithTag("settings_category_general", useUnmergedTree = true).performClick()
        waitForTag("settings_detail_screen")
        composeRule.onNodeWithTag("settings_overview_screen").assertDoesNotExist()
        assertOnlySettingsSection("general", "Allgemein")
        composeRule.onNodeWithText("Fingerabdruck-Sperre").assertIsDisplayed()
        composeRule.onNodeWithText("Schnellüberblick").assertDoesNotExist()
        composeRule.waitForIdle()
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        device.executeShellCommand("mkdir -p /sdcard/Download/bamachat-screenshots")
        device.executeShellCommand("screencap -p /sdcard/Download/bamachat-screenshots/03_settings_details.png")
        composeRule.onNodeWithTag("settings_detail_back").performClick()
        waitForTag("settings_overview_screen")

        composeRule.onNodeWithTag("settings_overview_list", useUnmergedTree = true)
            .performScrollToNode(hasTestTag("settings_category_privacy"))
        composeRule.onNodeWithTag("settings_category_privacy", useUnmergedTree = true).performClick()
        waitForTag("settings_detail_screen")
        composeRule.waitForIdle()
        assertOnlySettingsSection("data", "Datenschutz & Daten")
        val legalActions = composeRule.onNodeWithTag("privacy_legal_actions")
            .performScrollTo()
        val legalBounds = legalActions.getUnclippedBoundsInRoot()
        assertTrue(
            "Rechtsaktionen dürfen keine überhohe Leerfläche erzeugen",
            legalBounds.bottom - legalBounds.top <= 240.dp
        )
        composeRule.onNodeWithText("Datenschutz & Rechtliches").assertIsDisplayed()
        listOf("Datenschutz", "AGB", "Löschung", "Support").forEach { label ->
            composeRule.onNodeWithText(label).assertIsDisplayed()
        }
        composeRule.waitForIdle()
        device.executeShellCommand("screencap -p /sdcard/Download/bamachat-screenshots/04_privacy_actions.png")
        pressBack()
        waitForTag("settings_overview_screen")
        listOf(
            Triple("appearance", "chat", "Darstellung"),
            Triple("agents", "agents", "Agenten"),
            Triple("automation", "workspaces", "Arbeitsbereiche & Automationen"),
            Triple("advanced", "ai", "Erweitert")
        ).forEach { (category, section, title) ->
            composeRule.onNodeWithTag("settings_overview_list", useUnmergedTree = true)
                .performScrollToNode(hasTestTag("settings_category_$category"))
            composeRule.onNodeWithTag("settings_category_$category", useUnmergedTree = true).performClick()
            waitForTag("settings_detail_screen")
            assertOnlySettingsSection(section, title)
            composeRule.onNodeWithTag("settings_detail_back").performClick()
            waitForTag("settings_overview_screen")
        }
        assertVoiceIdle()
    }

    private fun assertOnlySettingsSection(section: String, title: String) {
        composeRule.onNodeWithText(title).assertIsDisplayed()
        composeRule.onNodeWithTag("settings_section_$section").assertExists()
        listOf("general", "chat", "voice", "workspaces", "ai", "agents", "data")
            .filter { it != section }
            .forEach { other ->
                composeRule.onNodeWithTag("settings_section_$other").assertDoesNotExist()
            }
    }

    private fun checkVoiceSettingsDetails() {
        composeRule.onNodeWithTag("voice_audio_settings_list", useUnmergedTree = true)
            .performScrollToNode(hasTextMatcher("Erweiterte Einstellungen"))
        composeRule.onNodeWithText("Erweiterte Einstellungen").performClick()
        composeRule.onNodeWithTag("voice_audio_settings_list", useUnmergedTree = true)
            .performScrollToNode(hasTextMatcher("Providerkonten und technische Stimmen"))
        // The lazy item can be visible while this row inside it is still off-screen.
        composeRule.onNodeWithText("Providerkonten und technische Stimmen")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        waitForTag("settings_detail_screen")
        composeRule.onNodeWithTag("voice_audio_settings_screen").assertDoesNotExist()
        composeRule.waitForIdle()
        assertOnlySettingsSection("voice", "Sprache & Unterhaltung")
        pressBack()
        waitForTag("voice_audio_settings_screen")
        assertVoiceIdle()
    }

    private fun enterApp() {
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            hasText("Überspringen") ||
                hasText("Akzeptieren & Fortfahren") ||
                hasWelcomeEntry() ||
                hasTag("bottom_nav_hub")
        }
        if (hasText("Überspringen")) {
            composeRule.onNodeWithText("Überspringen", useUnmergedTree = true).performClick()
            composeRule.waitUntil(timeoutMillis = 10_000L) {
                hasText("Akzeptieren & Fortfahren") || hasWelcomeEntry()
            }
        }
        if (hasText("Akzeptieren & Fortfahren")) {
            val agreements = composeRule.onAllNodes(isToggleable(), useUnmergedTree = true)
            agreements[0].performClick()
            agreements[1].performClick()
            composeRule.onNodeWithText("Akzeptieren & Fortfahren", useUnmergedTree = true)
                .performClick()
            composeRule.waitUntil(timeoutMillis = 10_000L) { hasWelcomeEntry() }
        }
        val welcomeEntry = listOf("Zum BamaHub", "Als Gast starten", "Als Gast fortfahren")
            .firstOrNull(::hasText)
        if (welcomeEntry != null) {
            composeRule.onNodeWithText(welcomeEntry, useUnmergedTree = true)
                .performScrollTo()
                .performClick()
        }
        waitForTag("bottom_nav_hub")
    }

    private fun openSettingsFromChatMenu() {
        composeRule.onNodeWithTag("chat_more_button", useUnmergedTree = true).performClick()
        waitForTag("chat_settings_button")
        composeRule.onNodeWithTag("chat_settings_button", useUnmergedTree = true).performClick()
        waitForTag("settings_overview_screen")
        assertBottomDestinationSelected("bottom_nav_settings")
    }

    private fun openVoiceAudioSettings() {
        openBottomDestination("bottom_nav_settings", "settings_overview_screen")
        waitForTag("settings_overview_list")
        composeRule.onNodeWithTag("settings_overview_list", useUnmergedTree = true)
            .performScrollToNode(hasTestTag("settings_category_voice"))
        composeRule.onNodeWithTag("settings_category_voice", useUnmergedTree = true)
            .performClick()
        waitForTag("voice_audio_settings_screen")
        assertBottomDestinationSelected("bottom_nav_settings")
    }

    private fun openBottomDestination(tag: String, destinationTag: String) {
        composeRule.onNodeWithTag(tag, useUnmergedTree = true).performClick()
        waitForTag(destinationTag)
    }

    private fun assertBottomDestinationSelected(tag: String) {
        composeRule.onNodeWithTag(tag, useUnmergedTree = true).assertIsSelected()
    }

    private fun waitForTag(tag: String) {
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodesWithTag(tag, useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeRule.onNode(hasTestTag(tag), useUnmergedTree = true)
    }

    private fun hasTag(tag: String): Boolean =
        composeRule.onAllNodesWithTag(tag, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .isNotEmpty()

    private fun hasText(text: String): Boolean =
        composeRule.onAllNodesWithText(text, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .isNotEmpty()

    private fun hasWelcomeEntry(): Boolean =
        listOf("Zum BamaHub", "Als Gast starten", "Als Gast fortfahren").any(::hasText)

    private fun assertVoiceIdle() {
        var voiceState: VoiceSessionState? = null
        composeRule.activityRule.scenario.onActivity { activity ->
            voiceState = ViewModelProvider(activity)[BamaVoiceViewModel::class.java]
                .uiState
                .value
                .state
        }
        assertTrue("Settings-Navigation darf keine Voice-Sitzung starten", voiceState is VoiceSessionState.Idle)
    }
}
