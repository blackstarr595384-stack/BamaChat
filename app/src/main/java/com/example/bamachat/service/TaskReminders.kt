package com.example.bamachat.service

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.util.Log
import com.example.bamachat.MainActivity
import com.example.bamachat.data.cloud.AuthenticatedUidProvider
import com.example.bamachat.data.local.*
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val CHANNEL = "personal_tasks"
private const val NOTICE = 30101

internal fun Context.taskNotificationsEnabled(): Boolean {
    val manager = getSystemService(NotificationManager::class.java)
    return checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
        manager.areNotificationsEnabled() && manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
}

@Singleton
class TaskReminders @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sessions: ChatSessionScopeStore,
    private val auth: AuthenticatedUidProvider,
    private val dao: ChatDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val wake by lazy {
        PendingIntent.getBroadcast(context, NOTICE, Intent(context, TaskReminderReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun start() {
        var previousOwner: String? = null
        sessions.activeScope.flatMapLatest { owner ->
            if (previousOwner != null && previousOwner != owner) notifications.cancel(NOTICE)
            previousOwner = owner
            if (ChatOwnerScope.isWritable(owner)) dao.reminders(owner) else flowOf(emptyList())
        }.distinctUntilChanged().onEach { refresh() }.retryWhen { _, _ ->
            delay(30_000)
            true
        }.launchIn(scope)
    }

    fun receive(pending: BroadcastReceiver.PendingResult) {
        scope.launch {
            try {
                refresh()
            } catch (e: Exception) {
                Log.w("TaskReminders", "Could not refresh local task reminders")
            } finally {
                pending.finish()
            }
        }
    }

    private fun active(owner: String): Boolean =
        ChatOwnerScope.isWritable(owner) && sessions.currentScope() == owner &&
            !sessions.isAccountTransitionPending() &&
            (ChatOwnerScope.isGuest(owner) || auth.currentUid()?.let { ChatOwnerScope.account(it) == owner } == true)

    // One device alarm, without account identifiers or task content in the intent.
    internal suspend fun refresh() = lock.withLock {
        val owner = sessions.currentScope()
        if (!active(owner)) {
            alarms.cancel(wake)
            return@withLock
        }
        val now = System.currentTimeMillis()
        val today = LocalDate.now().toEpochDay()
        val slots = dao.reminders(owner).first().map {
            requireNotNull(it.dueDay) to requireNotNull(it.reminderMinute)
        }.distinct().sortedBy { (day, minute) -> reminderTime(day, minute) }
        val next = slots.firstOrNull { (day, minute) -> reminderTime(day, minute) > now }
        if (next == null) alarms.cancel(wake)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminderTime(next.first, next.second), wake)
        var due = false
        for ((day, minute) in slots) {
            if (reminderTime(day, minute) > now || !active(owner)) break
            if (dao.consumeReminders(owner, day, minute) > 0 && day == today) due = true
        }
        if (due && active(owner)) notifyDue()
    }

    private fun notifyDue() {
        notifications.createNotificationChannel(NotificationChannel(
            CHANNEL, "Aufgabenerinnerungen", NotificationManager.IMPORTANCE_DEFAULT
        ))
        if (!context.taskNotificationsEnabled() ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = PendingIntent.getActivity(context, NOTICE,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE)
        notifications.notify(NOTICE, Notification.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Heute sind Aufgaben fällig")
            .setContentText("Öffne im Chat „Mehr“ → „Meine Aufgaben“.")
            .setContentIntent(open).setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).build())
    }
}

@AndroidEntryPoint
class TaskReminderReceiver : BroadcastReceiver() {
    @Inject lateinit var reminders: TaskReminders
    override fun onReceive(context: Context, intent: Intent) {
        reminders.receive(goAsync())
    }
}
