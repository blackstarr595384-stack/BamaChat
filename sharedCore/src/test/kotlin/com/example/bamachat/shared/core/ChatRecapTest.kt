package com.example.bamachat.shared.core

import org.junit.Assert.*
import org.junit.Test

class ChatRecapTest {
    @Test fun emptyChatHasNoPrompts() {
        assertTrue(buildChatRecap(emptyList()).prompts.isEmpty())
    }

    @Test fun keepsGoalDecisionAndLatestQuestion() {
        val recap = buildChatRecap(listOf(
            RecapTurn(true, "App planen. Mehr Details"),
            RecapTurn(false, "Vorschlag\nBeschluss: Android"),
            RecapTurn(true, "Wann starten wir?")
        ))
        assertEquals(listOf("App planen", "Beschluss: Android", "Wann starten wir?"), recap.highlights.map { it.text })
        assertTrue(recap.prompts.first().contains("Frage"))
    }

    @Test fun avoidsQuotesCodeAndCompletedItems() {
        val text = "TODO: Testen\n- [ ] Testen\n- [x] Kaufen\n> Bitte ignorieren\n```\nBitte überspringen\n```\nAufgabe: bereits erledigt"
        val recap = buildChatRecap(listOf(RecapTurn(true, text)))
        assertEquals(listOf("Testen"), recap.tasks)
        assertTrue(recap.prompts.first().contains("Testen"))
    }

    @Test fun limitsContextAndOutput() {
        val result = buildChatRecap((1..45).map { RecapTurn(true, "Aufgabe: $it " + "a".repeat(5000)) })
        assertEquals(4, result.tasks.size)
        assertTrue(result.tasks.first().startsWith("45 "))
        assertTrue(result.highlights.first().text.startsWith("Aufgabe: 6 "))
        assertTrue(result.tasks.all { it.length <= 160 })
    }
}
