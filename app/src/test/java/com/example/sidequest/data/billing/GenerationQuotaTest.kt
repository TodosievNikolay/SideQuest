package com.example.sidequest.data.billing

import com.example.sidequest.core.StoryLanguage
import com.example.sidequest.data.billing.GenerationQuota.Companion.DAY_MILLIS
import com.example.sidequest.data.billing.GenerationQuota.Companion.FREE_WEEKLY_LIMIT
import com.example.sidequest.data.billing.GenerationQuota.Companion.GIFT_ADVENTURES
import com.example.sidequest.data.billing.GenerationQuota.Companion.PREMIUM_DAILY_LIMIT
import com.example.sidequest.data.billing.GenerationQuota.Companion.WEEK_MILLIS
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GenerationQuotaTest {
    private var now = 1_000L * WEEK_MILLIS
    private var stored = QuotaUsage()
    private val quota = GenerationQuota(load = { stored }, save = { stored = it }, clock = { now })

    @Test
    fun aNewPlayerGetsTheGiftAndThenOneAdventureAWeek() {
        repeat(GIFT_ADVENTURES) { used ->
            val status = quota.status(premium = false)
            assertTrue(status.gift)
            assertEquals(GIFT_ADVENTURES - used, status.remaining)
            assertNull(status.nextResetAtMillis)
            quota.recordGeneration(premium = false)
            now += DAY_MILLIS
        }
        // The week runs from the last adventure, not from the first.
        repeat(3) {
            val opensAt = now - DAY_MILLIS + WEEK_MILLIS
            val waiting = quota.status(premium = false)
            assertFalse(waiting.gift)
            assertFalse(waiting.canGenerate)
            assertEquals(opensAt, waiting.nextResetAtMillis)

            now = opensAt - 1
            assertFalse(quota.status(premium = false).canGenerate)
            now = opensAt
            assertEquals(FREE_WEEKLY_LIMIT, quota.status(premium = false).remaining)
            quota.recordGeneration(premium = false)
            now += DAY_MILLIS
        }
    }

    @Test
    fun theGiftDoesNotExpireOrGrow() {
        quota.recordGeneration(premium = false)
        now += 52 * WEEK_MILLIS
        val status = quota.status(premium = false)
        assertTrue(status.gift)
        assertEquals(GIFT_ADVENTURES - 1, status.remaining)
    }

    @Test
    fun premiumLeavesTheGiftUntouched() {
        repeat(PREMIUM_DAILY_LIMIT) { quota.recordGeneration(premium = true) }
        assertFalse(quota.status(premium = true).canGenerate)

        val afterPremium = quota.status(premium = false)
        assertTrue(afterPremium.gift)
        assertEquals(GIFT_ADVENTURES, afterPremium.remaining)
    }

    @Test
    fun premiumUsesADailyFairUseCapInsteadOfTheWeeklyLimit() {
        repeat(GIFT_ADVENTURES) { quota.recordGeneration(premium = false) }
        assertFalse(quota.status(premium = false).canGenerate)

        val premium = quota.status(premium = true)
        assertTrue(premium.canGenerate)
        assertEquals(PREMIUM_DAILY_LIMIT - GIFT_ADVENTURES, premium.remaining)

        repeat(PREMIUM_DAILY_LIMIT - GIFT_ADVENTURES) { quota.recordGeneration(premium = true) }
        assertFalse(quota.status(premium = true).canGenerate)

        now += DAY_MILLIS
        assertEquals(PREMIUM_DAILY_LIMIT, quota.status(premium = true).remaining)
    }

    @Test
    fun weeklyAdventureAfterPremiumOpensAWeekAfterTheLastOne() {
        stored = QuotaUsage(giftsUsed = GIFT_ADVENTURES)
        val first = now
        repeat(3) {
            quota.recordGeneration(premium = true)
            now += DAY_MILLIS
        }
        val opensAt = first + 2 * DAY_MILLIS + WEEK_MILLIS
        assertTrue(quota.status(premium = true).canGenerate)
        assertEquals(opensAt, quota.status(premium = false).nextResetAtMillis)
        now = opensAt - 1
        assertFalse(quota.status(premium = false).canGenerate)
        now = opensAt
        assertEquals(1, quota.status(premium = false).remaining)
    }

    @Test
    fun storageKeepsOnlyTimestampsInsideTheWeeklyWindow() {
        stored = QuotaUsage(listOf(now - WEEK_MILLIS - 1, now - WEEK_MILLIS, now - 1, now + DAY_MILLIS), GIFT_ADVENTURES)

        quota.recordGeneration(premium = false)

        assertEquals(QuotaUsage(listOf(now - 1, now), GIFT_ADVENTURES), stored)
    }

    @Test
    fun storyLanguageFollowsTheAppLocale() {
        assertEquals("Russian", StoryLanguage.current(Locale.forLanguageTag("ru-RU")))
        assertEquals("English", StoryLanguage.current(Locale.forLanguageTag("en-GB")))
        assertEquals("English", StoryLanguage.current(Locale.forLanguageTag("pl-PL")))
    }

    @Test
    fun unlimitedTestingQuotaAllowsEveryGenerationAndCountsNothing() {
        val history = QuotaUsage(List(GIFT_ADVENTURES) { now - it }, GIFT_ADVENTURES)
        stored = history
        val unlimited = GenerationQuota(load = { stored }, save = { stored = it }, clock = { now }, unlimited = true)

        val status = unlimited.status(premium = false)
        assertTrue(status.unlimited)
        assertTrue(status.canGenerate)

        repeat(PREMIUM_DAILY_LIMIT + 1) { unlimited.recordGeneration(premium = false) }
        assertEquals(history, stored)
        assertTrue(unlimited.status(premium = true).canGenerate)
        // The same stored history still counts once the limit is switched back on.
        assertFalse(quota.status(premium = false).canGenerate)
    }
}
