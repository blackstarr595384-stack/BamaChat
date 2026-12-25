package com.example.bamachat.shared.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickActionInterpreterTest {

    @Test
    fun suggestReturnsCodeReviewForCodeRequest() {
        val suggestion = QuickActionInterpreter.suggest("Bitte code review fuer diesen Kotlin Stacktrace")
        assertEquals(QuickActionSuggestion.CODE_REVIEW, suggestion)
    }

    @Test
    fun suggestReturnsPlanForPlanningRequest() {
        val suggestion = QuickActionInterpreter.suggest("Erstelle einen Sprint plan mit milestones")
        assertEquals(QuickActionSuggestion.PLAN, suggestion)
    }

    @Test
    fun suggestReturnsPlanForOptimizationRequest() {
        val suggestion = QuickActionInterpreter.suggest("Bitte optimiere die App und entferne doppelte Buttons")
        assertEquals(QuickActionSuggestion.PLAN, suggestion)
    }

    @Test
    fun researchDetectorFindsResearchTerms() {
        assertTrue(QuickActionInterpreter.isResearchCentricQuery("Was ist die aktuelle version?"))
    }

    @Test
    fun draftHintsRecognizePastedCodeBeforeOtherTopics() {
        for (text in listOf("fun add(a: Int) = a", "def add(a):", "const value = 42;",
            "Roadmap\n```kotlin\nprintln(42)\n```", "Bitte prüfe meinen Code")) {
            assertEquals(text, QuickActionSuggestion.CODE_REVIEW, QuickActionInterpreter.suggestForDraft(text))
        }
    }

    @Test
    fun draftHintsRecognizeExplicitRequests() {
        assertEquals(QuickActionSuggestion.PLAN, QuickActionInterpreter.suggestForDraft("Erstelle einen Plan"))
        assertEquals(QuickActionSuggestion.RESEARCH, QuickActionInterpreter.suggestForDraft("Recherchiere das bitte"))
    }

    @Test
    fun ordinaryDraftsRemainQuiet() {
        for (text in listOf("", "Wie geht es dir?", "Heute zusammen essen?", "Mein Postleitzahlencode",
            "Der Planet", "Ein Fehler", "```", "a".repeat(5000) + "\nfun add()")) {
            assertEquals(text, null, QuickActionInterpreter.suggestForDraft(text))
        }
    }
}
