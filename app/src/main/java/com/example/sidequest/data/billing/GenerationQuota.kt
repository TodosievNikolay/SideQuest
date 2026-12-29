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
    /** True while [remaining] counts the adventures every new player gets as a gift. */
    val gift: Boolean = false,
) {
    val canGenerate: Boolean get() = unlimited || remaining > 0
}

/** What the device remembers about earlier generations. */
data class QuotaUsage(
    /** Epoch-millisecond times of the generations that a limit may still count. */
    val times: List<Long> = emptyList(),
    val giftsUsed: Int = 0,
)

/**
 * Limits AI adventure generations. Free players start with [GIFT_ADVENTURES], which never expire, and then
 * get [FREE_WEEKLY_LIMIT] per rolling week. Premium players have a fair-use cap of [PREMIUM_DAILY_LIMIT] per
 * rolling day and keep the gifts they haven't used. Only successful generations are counted.
 *
 * The count is kept on the device, so clearing app data resets it. Server-side enforcement would
 * need a backend; Firebase App Check and the Gemini quota still bound abuse of the API itself.
 *
 * With [unlimited] (the `sidequest.unlimitedGenerations` Gradle switch, for testing) every status allows
 * generating and nothing is recorded, so turning the limit back on starts from a clean count.
 */
class GenerationQuota(
    private val load: () -> QuotaUsage,
    private val save: (QuotaUsage) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
    val unlimited: Boolean = false,
) {
    fun status(premium: Boolean): QuotaStatus {
        val now = clock()
        val usage = load()
        val gifts = GIFT_ADVENTURES - usage.giftsUsed
        if (!premium && gifts > 0) {
            return QuotaStatus(
                premium = false,
                remaining = gifts,
                limit = GIFT_ADVENTURES,
                nextResetAtMillis = null,
                unlimited = unlimited,
                gift = true,
            )
        }
        val window = if (premium) DAY_MILLIS else WEEK_MILLIS
        val limit = if (premium) PREMIUM_DAILY_LIMIT else FREE_WEEKLY_LIMIT
        val counted = usage.times.filter { it in (now - window + 1)..now }.sorted()
        return QuotaStatus(
            premium = premium,
            remaining = (limit - counted.size).coerceAtLeast(0),
            limit = limit,
            // After the gifts or Premium, more than the weekly allowance may still be in the window.
            nextResetAtMillis = counted.getOrNull((counted.size - limit).coerceAtLeast(0))?.plus(window),
            unlimited = unlimited,
        )
    }

    fun recordGeneration(premium: Boolean) {
        if (unlimited) return
        val now = clock()
        val usage = load()
        save(
            QuotaUsage(
                // Keep only what either window can still count; ignore times from a clock set into the future.
                times = usage.times.filter { it in (now - WEEK_MILLIS + 1)..now } + now,
                giftsUsed = if (premium) usage.giftsUsed else (usage.giftsUsed + 1).coerceAtMost(GIFT_ADVENTURES),
            ),
        )
    }

    companion object {
        /** The texts about the limits name "one a week" in words: change them together with [FREE_WEEKLY_LIMIT]. */
        const val GIFT_ADVENTURES = 3
        const val FREE_WEEKLY_LIMIT = 1
        const val PREMIUM_DAILY_LIMIT = 5
        const val DAY_MILLIS = 24L * 60 * 60 * 1000
        const val WEEK_MILLIS = 7 * DAY_MILLIS
    }
}
