package com.example.firmly.core.appcheck

import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Header the backend reads the App Check token from. */
const val APP_CHECK_HEADER = "X-Firebase-AppCheck"

private const val TAG = "AppCheck"

/**
 * Firebase App Check proves to our backend that a request comes from the genuine Firmly app
 * (Play Integrity in release, a debug token in debug builds), so nobody else can spend the
 * shared CEIDG quota through it.
 */
object AppCheck {

    /**
     * Starts Firebase and App Check. Returns false when the app has no Firebase config
     * (app/google-services.json missing): then requests go out without a token.
     */
    fun install(context: Context): Boolean {
        val firebaseReady = FirebaseApp.getApps(context).isNotEmpty() || FirebaseApp.initializeApp(context) != null
        if (!firebaseReady) {
            Log.w(TAG, "No Firebase config (google-services.json); App Check is off")
            return false
        }
        FirebaseAppCheck.getInstance().apply {
            installAppCheckProviderFactory(appCheckProviderFactory())
            setTokenAutoRefreshEnabled(true)
        }
        return true
    }
}

/** Supplies the App Check token for each request to the backend; null when there is none. */
fun interface AppCheckTokenProvider {
    suspend fun token(): String?
}

class FirebaseAppCheckTokenProvider(private val context: Context) : AppCheckTokenProvider {
    override suspend fun token(): String? {
        if (FirebaseApp.getApps(context).isEmpty()) return null
        return try {
            // Firebase caches the token and refreshes it before it expires.
            FirebaseAppCheck.getInstance().getAppCheckToken(false).await().token
        } catch (e: Exception) {
            coroutineContext.ensureActive()
            Log.w(TAG, "Could not get App Check token: ${e.javaClass.simpleName}")
            null
        }
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}
