package com.example.sidequest.core

import java.util.concurrent.TimeUnit
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewPolicyTest {
    private val now = 1_765_200_000_000L
    private val day = TimeUnit.DAYS.toMillis(1)

    @Test
    fun waitsForTheSecondFinishedAdventure() {
        assertFalse(ReviewPolicy.shouldAsk(completedAdventures = 0, lastAskedAtMillis = null, nowMillis = now))
        assertFalse(ReviewPolicy.shouldAsk(completedAdventures = 1, lastAskedAtMillis = null, nowMillis = now))
        assertTrue(ReviewPolicy.shouldAsk(completedAdventures = 2, lastAskedAtMillis = null, nowMillis = now))
    }

    @Test
    fun asksAgainOnlyAfterTheCooldown() {
        assertFalse(ReviewPolicy.shouldAsk(5, lastAskedAtMillis = now - 119 * day, nowMillis = now))
        assertTrue(ReviewPolicy.shouldAsk(5, lastAskedAtMillis = now - 120 * day, nowMillis = now))
    }

    @Test
    fun aClockMovedBackwardsDoesNotAskAgain() {
        assertFalse(ReviewPolicy.shouldAsk(5, lastAskedAtMillis = now + day, nowMillis = now))
    }
}
