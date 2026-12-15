package com.example.util

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

private val firebaseInitLock = Any()

@Volatile
private var appCheckInstalled = false

fun ensureFirebaseInitialized(context: Context): FirebaseApp {
    val appContext = context.applicationContext ?: context
    synchronized(firebaseInitLock) {
        FirebaseApp.getApps(appContext).firstOrNull()?.let { return it }

        FirebaseApp.initializeApp(appContext)?.let {
            Log.d(TAG, "FirebaseApp initialized via default resource options.")
            return it
        }

        // Fallback: explicitly look up google-services string resources across packageName and namespace
        val res = appContext.resources
        val packages = listOf(appContext.packageName, context.packageName, "com.example").distinct()
        fun readResString(name: String): String? {
            for (pkg in packages) {
                val id = res.getIdentifier(name, "string", pkg)
                if (id != 0) {
                    val value = runCatching { res.getString(id) }.getOrNull()
                    if (!value.isNullOrBlank()) return value
                }
            }
            return null
        }

        val appId = readResString("google_app_id")
        val apiKey = readResString("google_api_key")
        if (!appId.isNullOrBlank() && !apiKey.isNullOrBlank()) {
            val optionsBuilder = FirebaseOptions.Builder()
                .setApplicationId(appId)
                .setApiKey(apiKey)
            readResString("project_id")?.let { optionsBuilder.setProjectId(it) }
            readResString("gcm_defaultSenderId")?.let { optionsBuilder.setGcmSenderId(it) }
            readResString("google_storage_bucket")?.let { optionsBuilder.setStorageBucket(it) }

            val initialized = FirebaseApp.initializeApp(appContext, optionsBuilder.build())
            Log.d(TAG, "FirebaseApp initialized via explicit resource fallback.")
            return initialized
        }

        throw IllegalStateException(
            "Firebase configuration strings (google_app_id / google_api_key) were not packaged into this APK."
        )
    }
}

fun configureAppCheck(context: Context, intent: Intent?) {
    val appContext = context.applicationContext ?: context
    try {
        val firebaseApp = ensureFirebaseInitialized(appContext)
        val appCheck = FirebaseAppCheck.getInstance(firebaseApp)

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)

            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = firebaseApp.persistenceKey
                val prefs = appContext.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // Synchronous commit() ensures the secret is written before DebugAppCheckProviderFactory reads it.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            if (!appCheckInstalled) {
                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                appCheckInstalled = true
                Log.d(TAG, "DebugAppCheckProviderFactory installed.")
            }
        } else {
            if (!appCheckInstalled) {
                val resId = appContext.resources.getIdentifier(
                    RECAPTCHA_SITE_KEY_RES,
                    "string",
                    appContext.packageName
                )
                if (resId != 0) {
                    val siteKey = appContext.getString(resId)
                    if (siteKey.isNotBlank()) {
                        appCheck.installAppCheckProviderFactory(
                            RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                        )
                        appCheckInstalled = true
                        Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                    } else {
                        Log.e(TAG, "recaptcha_site_key resource string is blank.")
                    }
                } else {
                    Log.e(TAG, "recaptcha_site_key string resource not found in package.")
                }
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
