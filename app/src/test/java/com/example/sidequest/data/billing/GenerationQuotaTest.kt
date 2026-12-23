package com.example.sidequest.data.billing

import com.example.sidequest.core.StoryLanguage
import com.example.sidequest.data.billing.GenerationQuota.Companion.DAY_MILLIS
import com.example.sidequest.data.billing.GenerationQuota.Companion.FREE_LIMIT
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
    private var stored = emptyList<Long>()
    private val quota = GenerationQuota(load = { stored }, save = { stored = it }, clock = { now })

    @Test
    fun freePlayerGetsThreeAdventuresPerRollingWeek() {
        assertEquals(FREE_LIMIT, quota.status(premium = false).remaining)
        assertNull(quota.status(premium = false).nextResetAtMillis)

        val first = now
        repeat(FREE_LIMIT) {
            quota.recordGeneration()
            now += DAY_MILLIS
        }
        val exhausted = quota.status(premium = false)
        assertFalse(exhausted.canGenerate)
        assertEquals(first + WEEK_MILLIS, exhausted.nextResetAtMillis)

        now = first + WEEK_MILLIS
        assertEquals(1, quota.status(premium = false).remaining)
    }

    @Test
    fun premiumUsesADailyFairUseCapInsteadOfTheWeeklyLimit() {
        repeat(FREE_LIMIT) { quota.recordGeneration() }
        assertFalse(quota.status(premium = false).canGenerate)

        val premium = quota.status(premium = true)
        assertTrue(premium.canGenerate)
        assertEquals(PREMIUM_DAILY_LIMIT - FREE_LIMIT, premium.remaining)

        repeat(PREMIUM_DAILY_LIMIT - FREE_LIMIT) { quota.recordGeneration() }
        assertFalse(quota.status(premium = true).canGenerate)

        now += DAY_MILLIS
        assertEquals(PREMIUM_DAILY_LIMIT, quota.status(premium = true).remaining)
    }

    @Test
    fun freeAllowanceAfterPremiumReturnsOnlyWhenEnoughGenerationsExpire() {
        val first = now
        repeat(FREE_LIMIT + 2) {
            quota.recordGeneration()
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
        stored = listOf(now - WEEK_MILLIS - 1, now - WEEK_MILLIS, now - 1, now + DAY_MILLIS)

        quota.recordGeneration()

        assertEquals(listOf(now - 1, now), stored)
    }

    @Test
    fun storyLanguageFollowsTheAppLocale() {
        assertEquals("Russian", StoryLanguage.current(Locale.forLanguageTag("ru-RU")))
        assertEquals("English", StoryLanguage.current(Locale.forLanguageTag("en-GB")))
        assertEquals("English", StoryLanguage.current(Locale.forLanguageTag("pl-PL")))
    }

    @Test
    fun unlimitedTestingQuotaAllowsEveryGenerationAndCountsNothing() {
        stored = List(FREE_LIMIT) { now - it }
        val unlimited = GenerationQuota(load = { stored }, save = { stored = it }, clock = { now }, unlimited = true)

        val status = unlimited.status(premium = false)
        assertTrue(status.unlimited)
        assertTrue(status.canGenerate)

        repeat(PREMIUM_DAILY_LIMIT + 1) { unlimited.recordGeneration() }
        assertEquals(FREE_LIMIT, stored.size)
        assertTrue(unlimited.status(premium = true).canGenerate)
        // The same stored history still counts once the limit is switched back on.
        assertFalse(quota.status(premium = false).canGenerate)
    }
}
