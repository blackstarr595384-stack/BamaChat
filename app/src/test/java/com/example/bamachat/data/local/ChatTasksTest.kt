package com.example.bamachat.data.local

import androidx.room.Room
import com.example.bamachat.data.repository.ChatRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class ChatTasksTest {
    @Test
    fun scopedTasksSurviveReopenAndFollowSourceDeletion() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val name = "personal-chat-tasks-test.db"
        fun open() = Room.databaseBuilder(context, ChatDatabase::class.java, name)
            .allowMainThreadQueries().build()
        val account = ChatOwnerScope.account("alice")
        val other = ChatOwnerScope.account("bob")
        val guest = ChatOwnerScope.guest("temp")
        context.deleteDatabase(name)
        var db = open()
        try {
            val repo = ChatRepository(db.chatDao())
            repo.createConversation("one", ownerScope = account)
            repo.createConversation("two", ownerScope = account)
            repo.createConversation("three", ownerScope = guest)
            repo.saveTask(account, "one", "Testen")
            repo.saveTask(account, "two", "Testen")
            repo.saveTask(guest, "three", "Gast")
            val tasks = repo.observeTasks(account).first()
            tasks.forEach { repo.planTask(it.copy(priority = 2, dueDay = 25000, reminderMinute = 540)) }
            assertEquals(2, db.chatDao().reminders(account).first().size)
            assertEquals(0, db.chatDao().consumeReminders(other, 25000, 540))
            repo.setTaskDone(account, "one", "Testen", true)
            repo.saveTask(account, "one", "Testen")
            repo.setTaskDone(other, "one", "Testen", false)
            repo.removeTask(other, "two", "Testen")
            assertTrue(repo.observeTasks(other).first().isEmpty())
            assertTrue(runCatching { repo.saveTask(other, "one", "Fremd") }.isFailure)
            assertTrue(runCatching { repo.observeTasks(ChatOwnerScope.NO_ACTIVE_SESSION) }.isFailure)
            db.close()
            db = open()
            val reopened = ChatRepository(db.chatDao())
            val items = reopened.observeTasks(account).first()
            assertEquals(listOf("two", "one"), items.map { it.conversationId })
            assertTrue(items.last().done)
            assertNull(items.last().reminderMinute)
            assertEquals(2, items.first().priority)
            assertEquals("two", db.chatDao().reminders(account).first().single().conversationId)
            assertEquals(1, db.chatDao().consumeReminders(account, 25000, 540))
            assertEquals(0, db.chatDao().consumeReminders(account, 25000, 540))
            reopened.setTaskDone(account, "one", "Testen", false)
            assertTrue(reopened.observeTasks(account).first().none { it.done })
            reopened.deleteConversation("one", account)
            assertEquals("two", reopened.observeTasks(account).first().single().conversationId)
            reopened.removeTask(account, "two", "Testen")
            assertTrue(reopened.observeTasks(account).first().isEmpty())
            assertEquals("Gast", reopened.observeTasks(guest).first().single().text)
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }
}
