package com.example.sidequest.data.ai

import com.example.sidequest.domain.adventure.InvalidAdventureResponseException
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import java.net.SocketTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

internal const val PRIMARY_ADVENTURE_MODEL = "gemini-3.5-flash-lite"
internal const val BACKUP_ADVENTURE_MODEL = "gemini-3.1-flash-lite"

internal class AdventureGenerationTimeoutException : Exception("Adventure generation timed out.")

internal fun Throwable.isAdventureGenerationTimeout(): Boolean =
    generateSequence(this) { it.cause }.take(8).any {
        it is AdventureGenerationTimeoutException || it is RequestTimeoutException || it is SocketTimeoutException
    }

internal fun Throwable.isAdventureServiceBusy(): Boolean = this is ServerException && isBusyMessage(message)

/** Google words a temporary overload differently for one model and for the whole Gemini Developer API. */
internal fun isBusyMessage(message: String?): Boolean =
    message != null && listOf("experiencing high demand", "is overloaded").any { message.contains(it, ignoreCase = true) }

/**
 * Asks the main model and, when that fails in a way another model may not, the backup one.
 *
 * Most answers take 2–8 seconds, so a main model that is still silent after [backupAfterMillis] is probably
 * stuck. The backup then starts next to it and the first valid answer wins: the player neither waits out
 * the full deadline nor loses a slow answer that was about to arrive.
 */
internal suspend fun <T : Any> requestAdventureWithFallback(
    prompt: String,
    backupAfterMillis: Long = 8_000L,
    timeoutMillis: Long = 28_000L,
    request: suspend (modelName: String, timeoutMillis: Long, prompt: String) -> T,
): T = coroutineScope {
    // Failures are values here: a failed attempt must not cancel the other one that is still running.
    fun attempt(modelName: String, message: String): Deferred<Result<T>> = async {
        try {
            Result.success(
                withTimeoutOrNull(timeoutMillis) { request(modelName, timeoutMillis, message) }
                    ?: throw AdventureGenerationTimeoutException(),
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // A cancelled request can surface as a transport error.
            ensureActive()
            Result.failure(error)
        }
    }

    val primary = attempt(PRIMARY_ADVENTURE_MODEL, prompt)
    val early = withTimeoutOrNull(backupAfterMillis) { primary.await() }
    if (early != null) {
        val error = early.exceptionOrNull() ?: return@coroutineScope early.getOrThrow()
        val backupPrompt = when {
            error is InvalidAdventureResponseException ->
                "$prompt\nUse shorter sentences, write in the requested language only, " +
                    "and include every required field, including storyContext."
            // Google counts the quota separately for each model.
            error is QuotaExceededException || error.isAdventureGenerationTimeout() || error.isAdventureServiceBusy() -> prompt
            else -> throw error
        }
        return@coroutineScope attempt(BACKUP_ADVENTURE_MODEL, backupPrompt).await().getOrThrow()
    }

    val backup = attempt(BACKUP_ADVENTURE_MODEL, prompt)
    val (first, other) = select {
        primary.onAwait { it to backup }
        backup.onAwait { it to primary }
    }
    first.onSuccess {
        other.cancel()
        return@coroutineScope it
    }
    val second = other.await()
    // A timeout says the least about what went wrong, so report the other failure when there is one.
    second.getOrElse { secondError ->
        val firstError = checkNotNull(first.exceptionOrNull())
        throw if (firstError.isAdventureGenerationTimeout()) secondError else firstError
    }
}
