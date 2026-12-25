package com.example.bamachat.service

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.room.Room
import com.example.bamachat.data.cloud.AuthenticatedUidProvider
import com.example.bamachat.data.local.ChatDatabase
import com.example.bamachat.data.local.ChatSessionScopeStore
import com.example.bamachat.data.repository.ChatRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class TaskRemindersTest {
    @Test
    fun onlyActiveOwnerReceivesOnePrivateNoticeForDueTasks() = runBlocking {
        kotlinx.coroutines.withTimeout(60_000L) {
            val app = RuntimeEnvironment.getApplication()
            shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
            val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val db = Room.inMemoryDatabaseBuilder(app, ChatDatabase::class.java).allowMainThreadQueries().build()
            try {
                val dao = db.chatDao()
                val repo = ChatRepository(dao)
                val sessions = ChatSessionScopeStore(app.getSharedPreferences("alarm-test", Context.MODE_PRIVATE))
                val owner = sessions.activateAccount("alice")
                val reminders = TaskReminders(app, sessions, AuthenticatedUidProvider { "alice" }, dao)
                repo.createConversation("source", ownerScope = owner)
                repo.saveTask(owner, "source", "Private task")
                val task = repo.observeTasks(owner).first().single()
                val today = LocalDate.now().toEpochDay()
                repo.planTask(task.copy(dueDay = today + 1, reminderMinute = 0))
                reminders.refresh()
                assertTrue(manager.activeNotifications.isEmpty())
                sessions.activateAccount("bob")
                repo.planTask(task.copy(dueDay = today, reminderMinute = 0))
                reminders.refresh()
                assertTrue(manager.activeNotifications.isEmpty())
                assertEquals(1, dao.reminders(owner).first().size)
                sessions.activateAccount("alice")
                reminders.refresh()
                val notice = manager.activeNotifications.single().notification
                assertEquals(Notification.VISIBILITY_PRIVATE, notice.visibility)
                assertFalse(notice.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains(task.text))
                manager.cancelAll()
                reminders.refresh()
                assertTrue(manager.activeNotifications.isEmpty())
                repo.planTask(task.copy(dueDay = today, reminderMinute = 0))
                repo.setTaskDone(owner, task.conversationId, task.text, true)
                reminders.refresh()
                assertTrue(manager.activeNotifications.isEmpty())
            } finally {
                db.close()
            }
        }
    }
}
