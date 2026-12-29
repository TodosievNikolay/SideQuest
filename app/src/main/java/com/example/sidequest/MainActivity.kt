package com.example.sidequest

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.sidequest.core.AppServices
import com.example.sidequest.core.AppShortcut
import com.example.sidequest.core.ui.SideQuestTheme
import com.example.sidequest.core.ui.ThemeMode
import com.example.sidequest.core.ui.applyWindowTheme
import com.example.sidequest.data.billing.SubscriptionPlan
import com.example.sidequest.domain.adventure.AdventureRewards
import com.example.sidequest.domain.adventure.earlierNoteHere
import com.example.sidequest.domain.adventure.isWalkAfterSunset
import com.example.sidequest.feature.onboarding.OnboardingScreen
import com.example.sidequest.feature.paywall.PaywallScreen
import com.example.sidequest.feature.generator.AdventureGenerationState
import com.example.sidequest.feature.generator.AdventureGenerationViewModel
import com.example.sidequest.feature.generator.AdventurePreviewScreen
import com.example.sidequest.feature.generator.AdventureSetupScreen
import com.example.sidequest.feature.home.HomeScreen
import com.example.sidequest.feature.journal.JournalScreen
import com.example.sidequest.feature.places.PlacesScreen
import com.example.sidequest.feature.profile.ProfileScreen
import com.example.sidequest.feature.quest.EpilogueStatus
import com.example.sidequest.feature.quest.QuestJournalState
import com.example.sidequest.feature.quest.QuestLoadState
import com.example.sidequest.feature.quest.QuestProgressViewModel
import com.example.sidequest.feature.quest.QuestScreen
import com.example.sidequest.feature.quest.QuestWriteState
import com.google.android.play.core.ktx.launchReview
import com.google.android.play.core.ktx.requestReview
import com.google.android.play.core.review.ReviewManagerFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val adventureViewModel by viewModels<AdventureGenerationViewModel>()
    private val questViewModel by viewModels<QuestProgressViewModel>()

    // A launcher shortcut waiting to open its screen; not re-applied when the activity is restored.
    private val shortcutRequest = MutableStateFlow<AppShortcut?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shortcutRequest.value = if (savedInstanceState == null) AppShortcut.fromIntent(intent)
        else savedInstanceState.getString(PENDING_SHORTCUT)?.let { action ->
            AppShortcut.entries.firstOrNull { it.action == action }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                questViewModel.reviewRequested.filter { it }.collect {
                    // Lets the next screen appear before Play's sheet slides over it.
                    delay(REVIEW_PROMPT_DELAY_MS)
                    questViewModel.reviewPromptHandled()
                    requestPlayReview()
                }
            }
        }
        val systemInDark =
            resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        with(AppServices.preferences.themeMode.value) {
            // The choice may have moved here from an old phone, but Android's own copy of it stays there.
            applyToLaunchScreen(this@MainActivity)
            applyWindowTheme(isDark(systemInDark))
        }
        setContent {
            val themeMode by AppServices.preferences.themeMode.collectAsStateWithLifecycle()
            val dark = themeMode.isDark(isSystemInDarkTheme())
            LaunchedEffect(dark) { applyWindowTheme(dark) }
            SideQuestTheme(dark) {
                val shortcut by shortcutRequest.collectAsStateWithLifecycle()
                SideQuestApp(
                    adventureViewModel,
                    questViewModel,
                    onSubscribe = { AppServices.billing.launchPurchase(this, it) },
                    shortcut = shortcut,
                    onShortcutHandled = { shortcutRequest.value = null },
                )
            }
        }
    }

    /** Play decides whether to show its rating sheet; the app learns nothing about the outcome. */
    private suspend fun requestPlayReview() {
        val manager = ReviewManagerFactory.create(this)
        try {
            manager.launchReview(this, manager.requestReview())
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // E.g. no Play Store, or a build not installed from Play.
            Log.w("PlayReview", "Rating prompt unavailable (${error.javaClass.simpleName})")
        }
    }

    private companion object {
        const val PENDING_SHORTCUT = "pendingShortcut"
        const val REVIEW_PROMPT_DELAY_MS = 1_500L
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(PENDING_SHORTCUT, shortcutRequest.value?.action)
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        AppShortcut.fromIntent(intent)?.let { shortcutRequest.value = it }
    }

    override fun onResume() {
        super.onResume()
        // Picks up renewals, cancellations, and purchases completed outside the app.
        AppServices.billing.refresh()
        adventureViewModel.refreshQuota()
    }
}

private enum class Destination { HOME, SETUP, QUEST, JOURNAL, PLACES, PROFILE, PAYWALL }

@Composable
private fun SideQuestApp(
    adventureViewModel: AdventureGenerationViewModel,
    questViewModel: QuestProgressViewModel,
    onSubscribe: (SubscriptionPlan) -> Unit,
    shortcut: AppShortcut?,
    onShortcutHandled: () -> Unit,
) {
    var destination by rememberSaveable { mutableStateOf(Destination.HOME) }
    var selectedQuestId by rememberSaveable { mutableStateOf<String?>(null) }
    /** Where an adventure was opened from: home, the journal or the places. */
    var questReturn by rememberSaveable { mutableStateOf(Destination.HOME) }
    var paywallReturn by rememberSaveable { mutableStateOf(Destination.HOME) }
    var pendingActiveQuestId by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val onboardingCompleted by AppServices.preferences.onboardingCompleted.collectAsStateWithLifecycle()
    val crashReportsEnabled by AppServices.preferences.crashReportsEnabled.collectAsStateWithLifecycle()
    val premium by AppServices.billing.premium.collectAsStateWithLifecycle()
    val themeMode by AppServices.preferences.themeMode.collectAsStateWithLifecycle()
    val storeState by AppServices.billing.storeState.collectAsStateWithLifecycle()
    val purchaseState by AppServices.billing.purchaseState.collectAsStateWithLifecycle()
    val quotaStatus by adventureViewModel.quotaStatus.collectAsStateWithLifecycle()
    val setCrashReports = { enabled: Boolean ->
        AppServices.preferences.setCrashReportsEnabled(enabled)
        AppServices.applyCrashReportingConsent(context)
    }
    val setThemeMode = { mode: ThemeMode ->
        AppServices.preferences.setThemeMode(mode)
        mode.applyToLaunchScreen(context)
    }
    val openPremium = {
        if (destination != Destination.PAYWALL) paywallReturn = destination
        AppServices.billing.clearPurchaseState()
        AppServices.billing.refresh()
        destination = Destination.PAYWALL
    }
    val saveableStateHolder = rememberSaveableStateHolder()
    val generationState by adventureViewModel.state.collectAsStateWithLifecycle()
    val citySearchState by adventureViewModel.citySearchState.collectAsStateWithLifecycle()
    val selectedCity by adventureViewModel.selectedCity.collectAsStateWithLifecycle()
    val questState by questViewModel.questState.collectAsStateWithLifecycle()
    val questWriteState by questViewModel.writeState.collectAsStateWithLifecycle()
    val adaptationState by questViewModel.adaptationState.collectAsStateWithLifecycle()
    val placeChangeState by questViewModel.placeChangeState.collectAsStateWithLifecycle()
    val epilogueStatuses by questViewModel.epilogueStatuses.collectAsStateWithLifecycle()
    val photoState by questViewModel.photoState.collectAsStateWithLifecycle()
    val journalState by questViewModel.journalState.collectAsStateWithLifecycle()
    val deleteFailed by questViewModel.deleteFailed.collectAsStateWithLifecycle()
    val narrationState by questViewModel.narrationState.collectAsStateWithLifecycle()
    val previewState = generationState as? AdventureGenerationState.Ready
    val preview = previewState?.adventure
    val savedQuest = (questState as? QuestLoadState.Ready)?.quest
    // Re-enable generation even if the player leaves setup open across a quota reset.
    LaunchedEffect(quotaStatus, destination) {
        val reset = quotaStatus.nextResetAtMillis ?: return@LaunchedEffect
        if (destination == Destination.SETUP && !quotaStatus.unlimited) {
            delay((reset - System.currentTimeMillis()).coerceAtLeast(1L))
            adventureViewModel.refreshQuota()
        }
    }
    val savingQuest = questWriteState == QuestWriteState.SAVING || questWriteState == QuestWriteState.STARTED
    val displayedQuestState = if (selectedQuestId == null) questState else when (val journal = journalState) {
        QuestJournalState.Loading -> QuestLoadState.Loading
        QuestJournalState.Failed -> QuestLoadState.Failed
        is QuestJournalState.Ready -> QuestLoadState.Ready(
            journal.quests.firstOrNull { it.adventure.id == selectedQuestId }, journal.profile.player,
        )
    }
    val displayedQuest = (displayedQuestState as? QuestLoadState.Ready)?.quest
    // Only for the latest adventure: an old one opened from the journal has nothing new to announce.
    val rewards = remember(displayedQuest, journalState, selectedQuestId) {
        val journal = (journalState as? QuestJournalState.Ready)?.quests
        if (displayedQuest == null || journal == null || selectedQuestId != null) null
        else AdventureRewards.of(displayedQuest, journal)
    }
    val earlierNote = remember(displayedQuest, journalState) {
        displayedQuest?.earlierNoteHere((journalState as? QuestJournalState.Ready)?.quests.orEmpty())
    }
    // Room loads asynchronously; its loading screen must not consume a restored quest draft.
    val questUiStateKey = when (displayedQuestState) {
        QuestLoadState.Loading -> "quest:loading"
        QuestLoadState.Failed -> "quest:failed"
        is QuestLoadState.Ready -> displayedQuest?.let { "quest:ready:${it.adventure.id}" } ?: "quest:empty"
    }
    val clearFinishedQuestUiState = {
        displayedQuest?.takeUnless { it.isActive }?.let {
            saveableStateHolder.removeState("quest:ready:${it.adventure.id}")
        }
    }

    val goHome = {
        clearFinishedQuestUiState()
        if (destination == Destination.JOURNAL) saveableStateHolder.removeState("journal")
        if (destination == Destination.PLACES) saveableStateHolder.removeState("places")
        if (destination == Destination.PROFILE) saveableStateHolder.removeState("profile")
        questViewModel.clearWriteResult()
        if (destination == Destination.QUEST) questViewModel.onLeaveQuest()
        adventureViewModel.reset()
        selectedQuestId = null
        questReturn = Destination.HOME
        destination = Destination.HOME
    }
    val leaveQuest = {
        if (questReturn == Destination.HOME) {
            goHome()
        } else {
            clearFinishedQuestUiState()
            questViewModel.clearWriteResult()
            questViewModel.onLeaveQuest()
            selectedQuestId = null
            destination = questReturn
        }
    }
    // From an adventure that has just ended to the places it added.
    val openPlaces = {
        goHome()
        destination = Destination.PLACES
    }
    val openQuest = { questId: String ->
        selectedQuestId = questId
        questReturn = destination
        destination = Destination.QUEST
    }
    val editAdventure = {
        questViewModel.clearWriteResult()
        adventureViewModel.reset()
    }
    BackHandler(enabled = destination != Destination.HOME && onboardingCompleted) {
        if (!savingQuest) {
            if (destination == Destination.PAYWALL) {
                adventureViewModel.refreshQuota()
                destination = paywallReturn
            } else if (destination == Destination.SETUP && generationState is AdventureGenerationState.Loading) {
                adventureViewModel.cancelGeneration()
            } else if (destination == Destination.SETUP && preview != null) {
                editAdventure()
            } else if (destination == Destination.QUEST) {
                leaveQuest()
            } else {
                goHome()
            }
        }
    }

    // Opens the screen a launcher shortcut asked for, once onboarding is done and the latest quest has loaded.
    LaunchedEffect(shortcut, onboardingCompleted, questState, savingQuest) {
        val request = shortcut ?: return@LaunchedEffect
        if (!onboardingCompleted || savingQuest || questState == QuestLoadState.Loading) return@LaunchedEffect
        if (destination == Destination.QUEST) {
            clearFinishedQuestUiState()
            questViewModel.onLeaveQuest()
        }
        questViewModel.clearWriteResult()
        selectedQuestId = null
        questReturn = Destination.HOME
        pendingActiveQuestId = null
        destination = when (request) {
            AppShortcut.NEW_ADVENTURE -> {
                // Room only allows one active quest. Don't spend a generation the player can't start.
                if (questState !is QuestLoadState.Ready || savedQuest?.isActive == true) {
                    pendingActiveQuestId = savedQuest?.adventure?.id
                    Destination.HOME
                } else {
                    adventureViewModel.refreshQuota()
                    Destination.SETUP
                }
            }
            AppShortcut.JOURNAL -> Destination.JOURNAL
            // The adventure may have been finished or deleted since the launcher last updated.
            AppShortcut.CONTINUE_ADVENTURE -> if (savedQuest?.isActive == true) Destination.QUEST else Destination.HOME
        }
        if (destination != Destination.SETUP) adventureViewModel.reset()
        onShortcutHandled()
    }

    if (pendingActiveQuestId != null && pendingActiveQuestId == savedQuest?.adventure?.id &&
        savedQuest?.isActive == true && destination == Destination.HOME
    ) {
        AlertDialog(
            onDismissRequest = { pendingActiveQuestId = null },
            title = { Text(stringResource(R.string.active_quest)) },
            text = { Text(stringResource(R.string.finish_before_starting, savedQuest.adventure.title)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingActiveQuestId = null
                    destination = Destination.QUEST
                }) { Text(stringResource(R.string.continue_adventure)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingActiveQuestId = null }) { Text(stringResource(R.string.back)) }
            },
        )
    }

    // A failed delete is reported only on the journal it happened in.
    LaunchedEffect(destination) {
        if (destination != Destination.JOURNAL) questViewModel.clearDeleteError()
    }

    LaunchedEffect(questWriteState, questState, destination, preview?.id) {
        val started = questWriteState == QuestWriteState.STARTED &&
            (savedQuest?.isActive == true || questState == QuestLoadState.Failed)
        // Android may restore setup just after the transaction succeeded but before navigation ran.
        val resumedQuest = destination == Destination.SETUP && savedQuest?.isActive == true &&
            questWriteState == QuestWriteState.IDLE
        if (started || resumedQuest) {
            selectedQuestId = null
            questReturn = Destination.HOME
            destination = Destination.QUEST
            adventureViewModel.reset()
            questViewModel.clearWriteResult()
        }
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            val contentModifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()
            when {
                !onboardingCompleted -> OnboardingScreen(
                    crashReportsEnabled = crashReportsEnabled,
                    onCrashReportsChange = setCrashReports,
                    onContinue = {
                        AppServices.preferences.completeOnboarding()
                        AppServices.applyCrashReportingConsent(context)
                    },
                    modifier = contentModifier,
                )
                destination == Destination.PAYWALL -> PaywallScreen(
                    premium = premium,
                    storeState = storeState,
                    purchaseState = purchaseState,
                    onSubscribe = onSubscribe,
                    onRestore = AppServices.billing::refresh,
                    onBack = {
                        adventureViewModel.refreshQuota()
                        destination = paywallReturn
                    },
                    modifier = contentModifier,
                )
                destination == Destination.HOME -> HomeScreen(
                    onStartAdventure = {
                        adventureViewModel.refreshQuota()
                        destination = Destination.SETUP
                    },
                    onContinueAdventure = {
                        selectedQuestId = null
                        questReturn = Destination.HOME
                        destination = Destination.QUEST
                    },
                    questState = questState,
                    onRetryLoading = questViewModel::retryLoading,
                    onOpenJournal = { destination = Destination.JOURNAL },
                    places = (journalState as? QuestJournalState.Ready)?.places.orEmpty(),
                    onOpenPlaces = { destination = Destination.PLACES },
                    onOpenProfile = {
                        questViewModel.refreshAiStatus()
                        destination = Destination.PROFILE
                    },
                    modifier = contentModifier,
                )
                destination == Destination.JOURNAL -> saveableStateHolder.SaveableStateProvider("journal") {
                    JournalScreen(
                        journalState = journalState,
                        onRetryLoading = questViewModel::retryLoading,
                        onOpenQuest = openQuest,
                        onDeleteQuest = { questId ->
                            questViewModel.deleteQuest(questId) {
                                saveableStateHolder.removeState("quest:ready:$questId")
                            }
                        },
                        deleteFailed = deleteFailed,
                        onBack = goHome,
                        modifier = contentModifier,
                    )
                }
                destination == Destination.PLACES -> saveableStateHolder.SaveableStateProvider("places") {
                    PlacesScreen(
                        journalState = journalState,
                        onOpenQuest = openQuest,
                        onBack = goHome,
                        onRetryLoading = questViewModel::retryLoading,
                        modifier = contentModifier,
                    )
                }
                destination == Destination.PROFILE -> saveableStateHolder.SaveableStateProvider("profile") {
                    ProfileScreen(
                        journalState = journalState,
                        onRetryLoading = questViewModel::retryLoading,
                        photoState = photoState,
                        onRefreshAiStatus = questViewModel::refreshAiStatus,
                        onDownloadModel = questViewModel::downloadOnDeviceModel,
                        premium = premium,
                        crashReportsEnabled = crashReportsEnabled,
                        onCrashReportsChange = setCrashReports,
                        themeMode = themeMode,
                        onThemeModeChange = setThemeMode,
                        onOpenPremium = openPremium,
                        onBack = goHome,
                        modifier = contentModifier,
                    )
                }
                destination == Destination.QUEST -> saveableStateHolder.SaveableStateProvider(questUiStateKey) {
                    QuestScreen(
                        questState = displayedQuestState,
                        saving = savingQuest,
                        saveFailed = questWriteState == QuestWriteState.FAILED,
                        adaptationState = adaptationState,
                        placeChangeState = placeChangeState,
                        epilogueStatus = epilogueStatuses[displayedQuest?.adventure?.id] ?: EpilogueStatus.IDLE,
                        rewards = rewards,
                        earlierNote = earlierNote,
                        photoState = photoState,
                        narrationState = narrationState,
                        onToggleNarration = questViewModel::toggleNarration,
                        onStopNarration = questViewModel::stopNarration,
                        onCompleteMission = questViewModel::completeChapter,
                        onAdaptStory = questViewModel::adaptStory,
                        onKeepOriginalChapter = questViewModel::keepOriginalChapter,
                        onChangePlace = questViewModel::changePlace,
                        onWriteEpilogue = questViewModel::writeEpilogue,
                        onPhotoSelected = questViewModel::selectPhoto,
                        onAnalyzePhoto = questViewModel::analyzePhoto,
                        onRemovePhoto = questViewModel::removePhoto,
                        onAbandonQuest = questViewModel::abandonQuest,
                        onRetryLoading = questViewModel::retryLoading,
                        onBack = leaveQuest,
                        onOpenPlaces = openPlaces,
                        modifier = contentModifier,
                    )
                }
                // Kept while Premium is open; another adventure starts at the top again.
                preview != null -> saveableStateHolder.SaveableStateProvider("preview:${preview.id}") {
                    AdventurePreviewScreen(
                        adventure = preview,
                        onBack = editAdventure,
                        onStartQuest = { questViewModel.startQuest(preview) },
                        startingQuest = savingQuest,
                        startFailed = questWriteState == QuestWriteState.FAILED,
                        quota = quotaStatus,
                        onGenerateAnother = if (adventureViewModel.canGenerateAnother) {
                            {
                                questViewModel.clearWriteResult()
                                adventureViewModel.generateAnother()
                            }
                        } else {
                            null
                        },
                        regenerating = previewState.regenerating,
                        regenerationError = previewState.regenerationError,
                        onCancelRegeneration = adventureViewModel::cancelGeneration,
                        onOpenPremium = openPremium,
                        modifier = contentModifier,
                        afterSunset = remember(preview.id) { preview.isWalkAfterSunset() },
                    )
                }
                else -> saveableStateHolder.SaveableStateProvider("adventureSetup") {
                    AdventureSetupScreen(
                        state = generationState,
                        onGenerate = adventureViewModel::generate,
                        onCancelGeneration = adventureViewModel::cancelGeneration,
                        onBack = goHome,
                        citySearchState = citySearchState,
                        selectedCity = selectedCity,
                        onSearchCity = adventureViewModel::searchCities,
                        onSelectCity = adventureViewModel::selectCity,
                        onCityQueryChanged = adventureViewModel::clearCitySelection,
                        onUseLocation = adventureViewModel::useDeviceLocation,
                        onLocationDenied = adventureViewModel::locationPermissionDenied,
                        quota = quotaStatus,
                        onOpenPremium = openPremium,
                        modifier = contentModifier,
                        savedSetup = adventureViewModel.savedSetup,
                    )
                }
            }
        }
    }
}
