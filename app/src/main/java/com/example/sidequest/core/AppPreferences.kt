package com.example.sidequest.core

import android.content.Context
import android.content.SharedPreferences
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

    fun completeOnboarding() {
        prefs.edit().putBoolean(KEY_ONBOARDING, true).apply()
        mutableOnboardingCompleted.value = true
    }

    fun setCrashReportsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CRASH_REPORTS, enabled).apply()
        mutableCrashReportsEnabled.value = enabled
    }

    var cachedPremium: Boolean
        get() = prefs.getBoolean(KEY_CACHED_PREMIUM, false)
        set(value) = prefs.edit().putBoolean(KEY_CACHED_PREMIUM, value).apply()

    /** Epoch-millisecond timestamps of recent successful adventure generations. */
    var generationTimestamps: List<Long>
        get() = prefs.getString(KEY_GENERATIONS, null)
            ?.split(',')
            ?.mapNotNull(String::toLongOrNull)
            .orEmpty()
        set(value) = prefs.edit().putString(KEY_GENERATIONS, value.joinToString(",")).apply()

    private companion object {
        const val KEY_ONBOARDING = "onboarding_completed_v1"
        const val KEY_CRASH_REPORTS = "crash_reports_enabled"
        const val KEY_CACHED_PREMIUM = "cached_premium"
        const val KEY_GENERATIONS = "generation_timestamps"
    }
}
