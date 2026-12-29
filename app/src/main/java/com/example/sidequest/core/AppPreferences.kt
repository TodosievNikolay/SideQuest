package com.example.sidequest.core

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.example.sidequest.core.ui.ThemeMode
import com.example.sidequest.domain.adventure.QuestCity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Small app settings that live outside the quest database. */
class AppPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("sidequest_settings", Context.MODE_PRIVATE)

    private val mutableOnboardingCompleted = MutableStateFlow(prefs.getBoolean(KEY_ONBOARDING, false))
    val onboardingCompleted: StateFlow<Boolean> = mutableOnboardingCompleted.asStateFlow()

    private val mutableCrashReportsEnabled = MutableStateFlow(prefs.getBoolean(KEY_CRASH_REPORTS, true))
    val crashReportsEnabled: StateFlow<Boolean> = mutableCrashReportsEnabled.asStateFlow()

    private val mutableThemeMode = MutableStateFlow(
        prefs.getString(KEY_THEME, null).let { saved -> ThemeMode.entries.firstOrNull { it.name == saved } } ?: ThemeMode.SYSTEM,
    )
    val themeMode: StateFlow<ThemeMode> = mutableThemeMode.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit { putString(KEY_THEME, mode.name) }
        mutableThemeMode.value = mode
    }

    fun completeOnboarding() {
        prefs.edit { putBoolean(KEY_ONBOARDING, true) }
        mutableOnboardingCompleted.value = true
    }

    fun setCrashReportsEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_CRASH_REPORTS, enabled) }
        mutableCrashReportsEnabled.value = enabled
    }

    var cachedPremium: Boolean
        get() = prefs.getBoolean(KEY_CACHED_PREMIUM, false)
        set(value) = prefs.edit { putBoolean(KEY_CACHED_PREMIUM, value) }

    /** Epoch-millisecond timestamps of recent successful adventure generations. */
    var generationTimestamps: List<Long>
        get() = prefs.getString(KEY_GENERATIONS, null)
            ?.split(',')
            ?.mapNotNull(String::toLongOrNull)
            .orEmpty()
        set(value) = prefs.edit { putString(KEY_GENERATIONS, value.joinToString(",")) }

    /** How many of the gift adventures are used up; see GenerationQuota. */
    var giftAdventuresUsed: Int
        get() = prefs.getInt(KEY_GIFTS_USED, 0)
        set(value) = prefs.edit { putInt(KEY_GIFTS_USED, value) }

    /** When the app last asked Google Play for a rating prompt, or null if it never did. */
    var lastReviewPromptAt: Long?
        get() = prefs.getLong(KEY_LAST_REVIEW_PROMPT, 0L).takeIf { it > 0L }
        set(value) = prefs.edit {
            if (value == null) remove(KEY_LAST_REVIEW_PROMPT) else putLong(KEY_LAST_REVIEW_PROMPT, value)
        }

    /** The settlement the player chose most recently, preselected for the next adventure. */
    var lastCity: QuestCity?
        get() = prefs.getString(KEY_LAST_CITY, null)?.let(SetupMemoryCodec::decodeCity)
        set(value) = prefs.edit {
            if (value == null) remove(KEY_LAST_CITY) else putString(KEY_LAST_CITY, SetupMemoryCodec.encodeCity(value))
        }

    /** Time, mood, companions and interests from the most recent generation. */
    var lastSetup: SavedSetup?
        get() = prefs.getString(KEY_LAST_SETUP, null)?.let(SetupMemoryCodec::decodeSetup)
        set(value) = prefs.edit {
            if (value == null) remove(KEY_LAST_SETUP) else putString(KEY_LAST_SETUP, SetupMemoryCodec.encodeSetup(value))
        }

    /** Ideas of the latest stories, newest first; see StoryIdeas. */
    var recentStoryIdeas: List<String>
        get() = prefs.getString(KEY_STORY_IDEAS, null)?.lines().orEmpty()
        set(value) = prefs.edit { putString(KEY_STORY_IDEAS, value.joinToString("\n")) }

    private companion object {
        const val KEY_STORY_IDEAS = "recent_story_ideas"
        const val KEY_LAST_CITY = "last_city_v1"
        const val KEY_LAST_SETUP = "last_setup_v1"
        const val KEY_ONBOARDING = "onboarding_completed_v1"
        const val KEY_CRASH_REPORTS = "crash_reports_enabled"
        const val KEY_CACHED_PREMIUM = "cached_premium"
        const val KEY_GENERATIONS = "generation_timestamps"
        const val KEY_GIFTS_USED = "gift_adventures_used"
        const val KEY_THEME = "theme_mode"
        const val KEY_LAST_REVIEW_PROMPT = "last_review_prompt_at"
    }
}
