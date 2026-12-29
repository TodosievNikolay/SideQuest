package com.example.sidequest.core

import android.app.Application
import android.content.Context
import com.example.sidequest.BuildConfig
import com.example.sidequest.data.billing.BillingRepository
import com.example.sidequest.data.billing.GenerationQuota
import com.example.sidequest.data.billing.QuotaUsage
import com.example.sidequest.data.location.DeviceLocator
import com.example.sidequest.data.photo.PlacePhotoStore
import com.example.sidequest.data.quest.QuestRepository
import com.example.sidequest.data.report.ReportSender
import com.google.firebase.FirebaseApp
import com.google.firebase.crashlytics.FirebaseCrashlytics

/** Process-wide services shared by the ViewModels. */
object AppServices {
    lateinit var preferences: AppPreferences
        private set
    lateinit var billing: BillingRepository
        private set
    lateinit var quota: GenerationQuota
        private set
    lateinit var locator: DeviceLocator
        private set
    lateinit var quests: QuestRepository
        private set
    lateinit var placePhotos: PlacePhotoStore
        private set
    val reports: ReportSender by lazy { ReportSender() }

    @Volatile private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = AppPreferences(context)
            preferences = prefs
            billing = BillingRepository(context, prefs)
            quota = GenerationQuota(
                load = { QuotaUsage(prefs.generationTimestamps, prefs.giftAdventuresUsed) },
                save = {
                    prefs.generationTimestamps = it.times
                    prefs.giftAdventuresUsed = it.giftsUsed
                },
                unlimited = BuildConfig.UNLIMITED_GENERATIONS,
            )
            locator = DeviceLocator(context)
            quests = QuestRepository(context)
            placePhotos = PlacePhotoStore(context)
            initialized = true
        }
    }

    /** Crash reports are sent only after the player has seen the onboarding disclosure and left them on. */
    fun applyCrashReportingConsent(context: Context) {
        if (FirebaseApp.getApps(context).isEmpty()) return
        FirebaseCrashlytics.getInstance().isCrashlyticsCollectionEnabled =
            preferences.onboardingCompleted.value && preferences.crashReportsEnabled.value
    }
}

/** Debug and release builds extend this to install their App Check provider. */
abstract class SideQuestApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        installAppCheck()
        AppServices.init(this)
        AppServices.applyCrashReportingConsent(this)
        AppServices.billing.connect()
    }

    protected abstract fun installAppCheck()
}
