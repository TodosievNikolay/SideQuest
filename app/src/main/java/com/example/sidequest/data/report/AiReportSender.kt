package com.example.sidequest.data.report

import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Adds a report to the project's Firestore collection `aiReports`, which the developer reads in the
 * Firebase console. firestore.rules let the app create reports but never read them back, and App Check
 * keeps other clients out. One write doesn't justify the Firestore SDK, so this uses its REST API.
 */
class AiReportSender internal constructor(
    private val projectId: () -> String?,
    private val appCheckToken: suspend () -> String,
    private val post: suspend (url: String, appCheckToken: String, body: String) -> Int,
    private val now: () -> Instant = Instant::now,
    private val warn: (String) -> Unit = { Log.w("AiReport", it) },
) {
    constructor() : this(::firebaseProjectId, ::firebaseAppCheckToken, ::postJson)

    /** True once the report is stored. False means the player should try again. */
    suspend fun send(report: AiReport): Boolean = try {
        val project = projectId()
        if (project.isNullOrBlank()) {
            warn("Firebase is not configured")
            false
        } else {
            val status = withTimeoutOrNull(TIMEOUT_MILLIS) {
                post(
                    "https://firestore.googleapis.com/v1/projects/$project/databases/(default)/documents/$COLLECTION",
                    appCheckToken(),
                    report.toFirestoreDocument(now().toString()).toString(),
                )
            }
            if (status != HttpURLConnection.HTTP_OK) warn("Report not accepted (${status ?: "timeout"})")
            status == HttpURLConnection.HTTP_OK
        }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        warn("Report not sent (${error.javaClass.simpleName})")
        false
    }

    private companion object {
        const val COLLECTION = "aiReports"
        const val TIMEOUT_MILLIS = 20_000L
    }
}

private fun firebaseProjectId(): String? = try {
    FirebaseApp.getInstance().options.projectId
} catch (_: IllegalStateException) {
    null
}

private suspend fun firebaseAppCheckToken(): String = suspendCancellableCoroutine { continuation ->
    FirebaseAppCheck.getInstance().getAppCheckToken(false)
        .addOnSuccessListener { continuation.resume(it.token) }
        .addOnFailureListener { continuation.resumeWithException(it) }
        .addOnCanceledListener { continuation.resumeWithException(IOException("App Check was cancelled.")) }
}

@Throws(IOException::class)
private suspend fun postJson(url: String, appCheckToken: String, body: String): Int = withContext(Dispatchers.IO) {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.requestMethod = "POST"
        connection.connectTimeout = 8_000
        connection.readTimeout = 10_000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        connection.setRequestProperty("X-Firebase-AppCheck", appCheckToken)
        connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        connection.responseCode
    } finally {
        connection.disconnect()
    }
}
