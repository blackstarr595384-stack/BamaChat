package com.example.bamachat.shared.core

enum class QuickActionSuggestion {
    AUTO,
    RESEARCH,
    CODE_REVIEW,
    PLAN
}

object QuickActionInterpreter {
    // Draft hints require stronger signals than routing a submitted message.
    private val codeDraft = Regex(
        """(?m)^[ \t]*(?:(?:private |public |suspend |async )*(?:fun|def|function)\s+\w+\s*\(|(?:val|var|const|let)\s+\w+\s*=\s*\S|```[\w+#.-]*[ \t]*\r?\n\s*\S)"""
    )
    private val reviewDraft = Regex("""\b(code[ -]?review|prüfe (den |meinen )?code)\b""")
    private val planDraft = Regex("""\b(roadmap|schritt für schritt|nächste schritte|(?:einen |projekt|sprint)plan)\b""")
    private val researchDraft = Regex("""\b(recherchiere|faktencheck|aktuelle (news|nachrichten|preise|version)|neueste (version|meldungen))\b""")

    fun suggestForDraft(text: String): QuickActionSuggestion? {
        val sample = text.take(4096)
        val lower = sample.lowercase()
        return when {
            codeDraft.containsMatchIn(sample) || reviewDraft.containsMatchIn(lower) -> QuickActionSuggestion.CODE_REVIEW
            planDraft.containsMatchIn(lower) -> QuickActionSuggestion.PLAN
            researchDraft.containsMatchIn(lower) -> QuickActionSuggestion.RESEARCH
            else -> null
        }
    }

    private val researchKeywords = listOf(
        "aktuell", "heute", "latest", "news", "update", "release", "version",
        "vergleich", "faktencheck", "quelle", "research", "analyse"
    )

    private val codeKeywords = listOf(
        "code", "kotlin", "java", "python", "swift", "api", "bug",
        "fehler", "exception", "stacktrace", "refactor", "unit test", "gradle"
    )

    private val planningKeywords = listOf(
        "plan", "roadmap", "todo", "to-do", "aufgabe", "nächste schritte",
        "naechste schritte", "sprint", "milestone", "deadline", "release plan"
    )

    private val optimizationKeywords = listOf(
        "optimier", "optimierung", "vereinfach", "vereinfachen", "redundant",
        "redundanz", "aufräum", "aufräumen", "cleanup", "refactor",
        "konsolid", "duplikat", "self-config", "autonom", "autopilot"
    )

    private val collabKeywords = listOf(
        "team", "meeting", "collab", "workspace", "stakeholder",
        "session", "abstimmung", "zusammen"
    )

    private val briefingKeywords = listOf(
        "briefing", "zusammenfassung", "summary", "audio", "voice", "sprech"
    )

    fun isResearchCentricQuery(text: String): Boolean {
        val lower = text.trim().lowercase()
        return lower.contains("?") || researchKeywords.any { lower.contains(it) }
    }

    fun looksLikeCodeRequest(text: String): Boolean {
        val normalized = text.trim()
        val lower = normalized.lowercase()
        return normalized.contains("```") ||
            normalized.contains("{") ||
            normalized.contains("}") ||
            codeKeywords.any { lower.contains(it) }
    }

    fun looksLikePlanningRequest(text: String): Boolean {
        val lower = text.trim().lowercase()
        return planningKeywords.any { lower.contains(it) } || looksLikeOptimizationRequest(text)
    }

    fun looksLikeOptimizationRequest(text: String): Boolean {
        val lower = text.trim().lowercase()
        return optimizationKeywords.any { lower.contains(it) }
    }

    fun looksLikeCollabRequest(text: String): Boolean {
        val lower = text.trim().lowercase()
        return collabKeywords.any { lower.contains(it) }
    }

    fun looksLikeBriefingRequest(text: String): Boolean {
        val lower = text.trim().lowercase()
        return briefingKeywords.any { lower.contains(it) }
    }

    fun suggest(text: String): QuickActionSuggestion {
        val normalized = text.trim()
        if (normalized.isEmpty()) return QuickActionSuggestion.AUTO
        return when {
            looksLikeCodeRequest(normalized) -> QuickActionSuggestion.CODE_REVIEW
            looksLikePlanningRequest(normalized) || looksLikeCollabRequest(normalized) ->
                QuickActionSuggestion.PLAN
            isResearchCentricQuery(normalized) -> QuickActionSuggestion.RESEARCH
            else -> QuickActionSuggestion.AUTO
        }
    }
}
