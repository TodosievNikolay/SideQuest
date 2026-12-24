package com.example.sidequest.core

import java.util.concurrent.TimeUnit

/**
 * When to ask for a Google Play rating: when the player leaves the ending of an adventure, once the player has finished
 * at least [MIN_COMPLETED_ADVENTURES], and not again for [COOLDOWN_DAYS]. Play applies its own quota on
 * top, so a request may show nothing; the app never learns whether a rating was left.
 */
object ReviewPolicy {
    const val MIN_COMPLETED_ADVENTURES = 2
    const val COOLDOWN_DAYS = 120L

    fun shouldAsk(completedAdventures: Int, lastAskedAtMillis: Long?, nowMillis: Long): Boolean {
        if (completedAdventures < MIN_COMPLETED_ADVENTURES) return false
        // A clock moved backwards counts as recent, so the player is not asked twice in a row.
        return lastAskedAtMillis == null || nowMillis - lastAskedAtMillis >= TimeUnit.DAYS.toMillis(COOLDOWN_DAYS)
    }
}
