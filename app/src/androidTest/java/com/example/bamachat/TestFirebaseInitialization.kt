package com.example.bamachat

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

internal fun ensureFirebaseInitialized(context: Context) {
    val defaultAppExists = FirebaseApp.getApps(context)
        .any { it.name == FirebaseApp.DEFAULT_APP_NAME }

    if (!defaultAppExists) {
        val options = FirebaseOptions.Builder()
            .setApplicationId("1:000000000000:android:0000000000000000")
            .setProjectId("bamachat-screenshot-test")
            .setApiKey("bamachat-screenshot-test-api-key")
            .build()

        checkNotNull(FirebaseApp.initializeApp(context, options)) {
            "Firebase-Testinitialisierung fehlgeschlagen"
        }
    }
}
