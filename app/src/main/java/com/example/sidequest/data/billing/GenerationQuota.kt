package com.example.sidequest.data.billing

/** What the player may generate right now. */
data class QuotaStatus(
    val premium: Boolean,
    val remaining: Int,
    val limit: Int,
    /** When the oldest counted generation leaves the window, or null when nothing is counted. */
    val nextResetAtMillis: Long?,
) {
    val canGenerate: Boolean get() = remaining > 0
}

/**
 * Limits AI adventure generations: free players get [FREE_LIMIT] per rolling week, premium players a
 * fair-use cap of [PREMIUM_DAILY_LIMIT] per rolling day. Only successful generations are counted.
 *
 * The count is kept on the device, so clearing app data resets it. Server-side enforcement would
 * need a backend; Firebase App Check and the Gemini quota still bound abuse of the API itself.
 */
class GenerationQuota(
    private val load: () -> List<Long>,
    private val save: (List<Long>) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun status(premium: Boolean): QuotaStatus {
        val now = clock()
        val window = if (premium) DAY_MILLIS else WEEK_MILLIS
        val limit = if (premium) PREMIUM_DAILY_LIMIT else FREE_LIMIT
        val counted = load().filter { it in (now - window + 1)..now }.sorted()
        return QuotaStatus(
            premium = premium,
            remaining = (limit - counted.size).coerceAtLeast(0),
            limit = limit,
            nextResetAtMillis = counted.firstOrNull()?.plus(window),
        )
    }

    fun recordGeneration() {
        val now = clock()
        // Keep only what either window can still count; ignore timestamps from a clock set into the future.
        save(load().filter { it in (now - WEEK_MILLIS + 1)..now } + now)
    }

    companion object {
        const val FREE_LIMIT = 3
        const val PREMIUM_DAILY_LIMIT = 20
        const val DAY_MILLIS = 24L * 60 * 60 * 1000
        const val WEEK_MILLIS = 7 * DAY_MILLIS
    }
}
