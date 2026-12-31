package com.example.bamachat.data.local

import java.time.LocalDate
import java.time.ZoneId

internal val taskPriorities = listOf("Niedrig", "Mittel", "Hoch")

internal fun ChatTaskEntity.overdue(today: Long) = !done && dueDay != null && dueDay < today

internal fun taskOrder(byDate: Boolean): Comparator<ChatTaskEntity> {
    val date = compareBy<ChatTaskEntity> { it.dueDay ?: Long.MAX_VALUE }
    val priority = compareByDescending<ChatTaskEntity> { it.priority }
    return if (byDate) date.then(priority) else priority.then(date)
}

internal fun reminderTime(day: Long, minute: Int, zone: ZoneId = ZoneId.systemDefault()): Long =
    LocalDate.ofEpochDay(day).atTime(minute / 60, minute % 60).atZone(zone).toInstant().toEpochMilli()
