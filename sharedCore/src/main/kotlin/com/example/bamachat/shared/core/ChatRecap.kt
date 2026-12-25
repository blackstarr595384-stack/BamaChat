package com.example.bamachat.shared.core

data class RecapTurn(val fromUser: Boolean, val text: String)

data class ChatRecap(
    val highlights: List<RecapTurn>,
    val tasks: List<String>,
    val prompts: List<String>
)

private val taskPrefix = Regex(
    """^(?:[-*] +)?(?:\[ ]|to-?do:|aufgabe:|offen:|nächster schritt:|wir müssen|ich muss|bitte)\s+""",
    RegexOption.IGNORE_CASE
)
private val completed = Regex("""\b(erledigt|abgeschlossen|fertig|entfällt|nicht mehr)\b""", RegexOption.IGNORE_CASE)
private val decision = Regex("""^(entschieden|ergebnis|beschluss|wir haben uns|wir nehmen)\b""", RegexOption.IGNORE_CASE)

private fun excerpt(line: String): String =
    if (line.length <= 160) line else line.take(159).dropLastWhile { it.isHighSurrogate() } + "…"

fun buildChatRecap(turns: List<RecapTurn>): ChatRecap {
    val tasks = linkedSetOf<String>()
    val points = turns.takeLast(40).mapNotNull { turn ->
        var fenced = false
        val lines = turn.text.take(4096).lineSequence().map { it.trim() }.filter { line ->
            if (line.startsWith("```")) {
                fenced = !fenced
                false
            } else !fenced && line.isNotEmpty() && !line.startsWith(">")
        }.toList()
        for (line in lines) {
            val prefix = taskPrefix.find(line) ?: continue
            val task = line.drop(prefix.value.length).trim()
            if (task.isNotEmpty() && !completed.containsMatchIn(task)) tasks.add(excerpt(task))
        }
        val point = lines.firstOrNull { decision.containsMatchIn(it) } ?: lines.firstOrNull()
        point?.let { RecapTurn(turn.fromUser, excerpt(it.substringBefore(". "))) }
    }
    val highlights = listOfNotNull(
        points.firstOrNull { it.fromUser },
        points.lastOrNull { decision.containsMatchIn(it.text) },
        points.lastOrNull { it.fromUser },
        points.lastOrNull { !it.fromUser }
    )
    val recent = tasks.toList().takeLast(4).reversed()
    val prompts = buildList {
        if (points.isEmpty()) return@buildList
        recent.firstOrNull()?.let { add("Wie gehen wir diese Aufgabe an? „$it“") }
        if (points.last().text.endsWith("?")) add("Welche Optionen gibt es für die letzte Frage?")
        add("Was ist der nächste sinnvolle Schritt in diesem Gespräch?")
    }
    return ChatRecap(points.filter { it in highlights }.distinct(), recent, prompts)
}
