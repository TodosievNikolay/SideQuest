package com.example.sidequest.data.billing

/** What the player may generate right now. */
data class QuotaStatus(
    val premium: Boolean,
    val remaining: Int,
    val limit: Int,
    /** When another slot actually opens, or null when nothing is counted. */
    val nextResetAtMillis: Long?,
    /** True in testing builds where the limit is switched off; nothing is counted. */
    val unlimited: Boolean = false,
) {
    val canGenerate: Boolean get() = unlimited || remaining > 0
}

/**
 * Limits AI adventure generations: free players get [FREE_LIMIT] per rolling week, premium players a
 * fair-use cap of [PREMIUM_DAILY_LIMIT] per rolling day. Only successful generations are counted.
 *
 * The count is kept on the device, so clearing app data resets it. Server-side enforcement would
 * need a backend; Firebase App Check and the Gemini quota still bound abuse of the API itself.
 *
 * With [unlimited] (the `sidequest.unlimitedGenerations` Gradle switch, for testing) every status allows
 * generating and nothing is recorded, so turning the limit back on starts from a clean count.
 */
class GenerationQuota(
    private val load: () -> List<Long>,
    private val save: (List<Long>) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
    val unlimited: Boolean = false,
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
            // After Premium expires, more than the weekly allowance may still be in the window.
            nextResetAtMillis = counted.getOrNull((counted.size - limit).coerceAtLeast(0))?.plus(window),
            unlimited = unlimited,
        )
    }

    fun recordGeneration() {
        if (unlimited) return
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
