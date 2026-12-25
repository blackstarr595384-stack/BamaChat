package com.example.bamachat

import android.app.Application
import com.google.firebase.Firebase
import com.google.firebase.initialize
import com.example.bamachat.service.ServiceLocator
import com.example.bamachat.data.cloud.AuthenticatedUidProvider
import com.example.bamachat.data.local.AccountAuthTransitionRunner
import com.example.bamachat.data.local.PendingAccountConflictRecovery
import com.example.bamachat.data.local.PendingAccountUidConflictException
import dagger.hilt.android.HiltAndroidApp
import com.example.bamachat.util.AppTelemetry
import com.example.bamachat.util.LegalPolicy
import javax.inject.Inject
import kotlinx.coroutines.runBlocking

@HiltAndroidApp
class BamaChatApplication : Application() {
    @Inject lateinit var taskReminders: com.example.bamachat.service.TaskReminders
    @Inject lateinit var authenticatedUidProvider: AuthenticatedUidProvider
    @Inject lateinit var accountAuthTransitionRunner: AccountAuthTransitionRunner
    @Inject lateinit var pendingAccountConflictRecovery: PendingAccountConflictRecovery

    override fun onCreate() {
        super.onCreate()

        authenticatedUidProvider.currentUid()?.let { uid ->
            runCatching {
                runBlocking { accountAuthTransitionRunner.prepareAuthenticatedProcessResume(uid) }
            }.onFailure { error ->
                if (error is PendingAccountUidConflictException) {
                    pendingAccountConflictRecovery.recoverUidConflict(
                        signOut = { com.google.firebase.auth.FirebaseAuth.getInstance().signOut() },
                        currentUid = authenticatedUidProvider::currentUid
                    )
                }
                AppTelemetry.logError("auth_process_resume", error)
            }
        }

        ServiceLocator.init(this)
        taskReminders.start()

        try {
            Firebase.initialize(this)
            val settings = getSharedPreferences("settings", MODE_PRIVATE)
            val legalAccepted =
                settings.getInt(LegalPolicy.KEY_ACK_VERSION, 0) >= LegalPolicy.CURRENT_ACK_VERSION
            AppTelemetry.initialize(this, collectionEnabled = legalAccepted)
            if (legalAccepted) {
                AppTelemetry.logEvent("app_open")
            }
        } catch (e: Exception) {
            AppTelemetry.logError("firebase_init_failed", e)
        }
    }
}
