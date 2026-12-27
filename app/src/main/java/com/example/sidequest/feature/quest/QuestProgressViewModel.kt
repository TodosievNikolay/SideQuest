package com.example.sidequest.feature.quest

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.sidequest.core.AppServices
import com.example.sidequest.core.AppShortcuts
import com.example.sidequest.core.ReviewPolicy
import com.example.sidequest.data.ai.FirebaseChapterAdapter
import com.example.sidequest.data.ai.FirebaseArtifactAnalyzer
import com.example.sidequest.data.photo.ArtifactPhotoStore
import com.example.sidequest.data.places.PhotonPlacesService
import com.example.sidequest.data.quest.DiscoveryDraftStore
import com.example.sidequest.data.quest.RejectedPlaceStore
import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureResponseParser
import com.example.sidequest.domain.adventure.CityPlaces
import com.example.sidequest.domain.adventure.DiscoveryChoice
import com.example.sidequest.domain.adventure.ExplorerProfile
import com.example.sidequest.domain.adventure.OnDeviceAvailability
import com.example.sidequest.domain.adventure.PlayerProgress
import com.example.sidequest.domain.adventure.QuestProgress
import com.example.sidequest.domain.adventure.WalkConditions
import com.example.sidequest.domain.adventure.WalkLight
import com.example.sidequest.domain.adventure.stops
import com.example.sidequest.domain.adventure.visitedPlaces
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface QuestLoadState {
    data object Loading : QuestLoadState
    data object Failed : QuestLoadState
    data class Ready(val quest: QuestProgress?, val player: PlayerProgress) : QuestLoadState
}

enum class QuestWriteState { IDLE, SAVING, STARTED, FAILED }

enum class QuestAdaptationState { IDLE, UPDATING, FAILED }

/** Swapping the current chapter's stop for another one nearby. */
enum class PlaceChangeState { IDLE, CHANGING, CHANGED, NONE_NEARBY, FAILED }

/** Writing the ending of a finished adventure; whether it has one already is stored with the adventure. */
enum class EpilogueStatus { IDLE, WRITING, FAILED }

enum class PhotoOperation { IDLE, IMPORTING, ANALYZING }
enum class PhotoError { IMPORT_FAILED, ANALYSIS_FAILED }

data class PhotoUiState(
    val operation: PhotoOperation = PhotoOperation.IDLE,
    val error: PhotoError? = null,
    val availability: OnDeviceAvailability = OnDeviceAvailability.UNKNOWN,
    val modelDownloading: Boolean = false,
    val modelDownloadFailed: Boolean = false,
) {
    val savingPhoto: Boolean get() = operation == PhotoOperation.IMPORTING
}

sealed interface QuestJournalState {
    data object Loading : QuestJournalState
    data object Failed : QuestJournalState
    data class Ready(
        val quests: List<QuestProgress>,
        val profile: ExplorerProfile,
        val places: List<CityPlaces> = quests.visitedPlaces(),
    ) : QuestJournalState
}

class QuestProgressViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AppServices.quests
    private val drafts = DiscoveryDraftStore(application)
    private val rejectedPlaces = RejectedPlaceStore(application)
    private val places = PhotonPlacesService()
    private val chapterAdapter = FirebaseChapterAdapter()
    private val photoStore = ArtifactPhotoStore(application)
    private val artifactAnalyzer = FirebaseArtifactAnalyzer()
    private var adaptationJob: Job? = null
    private var placeChangeJob: Job? = null
    private val epilogueJobs = mutableMapOf<String, Job>()
    private var photoJob: Job? = null
    private var availabilityJob: Job? = null
    private var modelDownloadJob: Job? = null
    private val reloadRequests = MutableStateFlow(0)

    val journalState = reloadableState<QuestJournalState>(
        reloadRequests = reloadRequests,
        loading = QuestJournalState.Loading,
        failed = { error ->
            Log.w("QuestJournal", "Could not load the journal (${error.javaClass.simpleName})")
            QuestJournalState.Failed
        },
    ) {
        repository.journal.map { QuestJournalState.Ready(it, ExplorerProfile.fromQuests(it)) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, QuestJournalState.Loading)

    val questState = reloadableState<QuestLoadState>(
        reloadRequests = reloadRequests,
        loading = QuestLoadState.Loading,
        failed = { error ->
            Log.w("QuestProgress", "Could not load quest progress (${error.javaClass.simpleName})")
            QuestLoadState.Failed
        },
    ) {
        repository.latestQuest.combine(repository.playerProgress) { quest, player ->
            QuestLoadState.Ready(quest, player)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, QuestLoadState.Loading)

    private val mutableWriteState = MutableStateFlow(QuestWriteState.IDLE)
    val writeState = mutableWriteState.asStateFlow()

    private val mutableAdaptationState = MutableStateFlow(QuestAdaptationState.IDLE)
    val adaptationState = mutableAdaptationState.asStateFlow()

    private val mutablePlaceChangeState = MutableStateFlow(PlaceChangeState.IDLE)
    val placeChangeState = mutablePlaceChangeState.asStateFlow()

    private val mutableEpilogueStatuses = MutableStateFlow<Map<String, EpilogueStatus>>(emptyMap())
    /** By adventure ID, since an older adventure's ending can be written while another one is in progress. */
    val epilogueStatuses = mutableEpilogueStatuses.asStateFlow()

    private val mutablePhotoState = MutableStateFlow(PhotoUiState())
    val photoState = mutablePhotoState.asStateFlow()

    private val narrator = StoryNarrator(application)
    val narrationState = narrator.state

    private var deleteJob: Job? = null
    private val mutableDeleteFailed = MutableStateFlow(false)
    val deleteFailed = mutableDeleteFailed.asStateFlow()

    private var finishedAdventure = false
    private val mutableReviewRequested = MutableStateFlow(false)
    /** True after the player leaves a just finished adventure when it is time to ask for a Play rating ([ReviewPolicy]). */
    val reviewRequested = mutableReviewRequested.asStateFlow()

    init {
        refreshAiStatus()
        // The launcher's "Continue adventure" entry exists only while an adventure is in progress.
        viewModelScope.launch(Dispatchers.IO) {
            questState.filterIsInstance<QuestLoadState.Ready>()
                .map { ready -> ready.quest?.isActive == true }
                .distinctUntilChanged()
                .collect { inProgress -> AppShortcuts.showContinue(application, inProgress) }
        }
    }

    fun retryLoading() {
        reloadRequests.update { it + 1 }
    }

    fun startQuest(adventure: Adventure) = write {
        if (repository.start(adventure)) {
            adaptationJob?.cancel()
            cancelPlaceChange()
            cancelPhotoOperation()
            mutableAdaptationState.value = QuestAdaptationState.IDLE
            QuestWriteState.STARTED
        } else {
            QuestWriteState.FAILED
        }
    }

    fun completeChapter(
        questId: String,
        expectedCompletedChapters: Int,
        discovery: String,
        choice: DiscoveryChoice?,
    ) = write {
        if (photoState.value.savingPhoto || placeChangeState.value == PlaceChangeState.CHANGING) {
            return@write QuestWriteState.IDLE
        }
        cancelPlaceChange()
        cancelPhotoOperation()
        if (!repository.completeChapter(questId, expectedCompletedChapters, discovery, choice)) {
            return@write QuestWriteState.FAILED
        }
        drafts.discard(questId, expectedCompletedChapters)
        if (expectedCompletedChapters + 1 < AdventureResponseParser.CHAPTER_COUNT) {
            launchAdaptation(questId, expectedCompletedChapters + 1)
        } else {
            finishedAdventure = true
            writeEpilogue(questId)
        }
        QuestWriteState.IDLE
    }

    /** Called once the activity has asked Play for the rating prompt, so the cooldown starts. */
    fun reviewPromptHandled() {
        if (!mutableReviewRequested.value) return
        mutableReviewRequested.value = false
        AppServices.preferences.lastReviewPromptAt = System.currentTimeMillis()
    }

    private suspend fun considerReviewPrompt() {
        try {
            val completed = repository.journal.first().count(QuestProgress::isComplete)
            if (ReviewPolicy.shouldAsk(completed, AppServices.preferences.lastReviewPromptAt, System.currentTimeMillis())) {
                mutableReviewRequested.value = true
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("PlayReview", "Could not check the rating prompt (${error.javaClass.simpleName})")
        }
    }

    /** Has the ending of a finished adventure written from its discoveries and saves it with the adventure. */
    fun writeEpilogue(questId: String) {
        if (epilogueJobs[questId]?.isActive == true) return
        mutableEpilogueStatuses.update { it + (questId to EpilogueStatus.WRITING) }
        epilogueJobs[questId] = viewModelScope.launch {
            try {
                val quest = repository.journal.first().firstOrNull { it.adventure.id == questId }
                // Once saved, the ending replaces the status on the screen, so there is nothing to reset.
                if (quest != null && quest.isComplete && quest.epilogue == null) {
                    repository.saveEpilogue(questId, chapterAdapter.conclude(quest))
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                ensureActive()
                Log.w("QuestEnding", "Could not write the ending (${error.javaClass.simpleName})")
                mutableEpilogueStatuses.update { it + (questId to EpilogueStatus.FAILED) }
            }
        }
    }

    fun adaptStory(questId: String, expectedCompletedChapters: Int) {
        if (mutableWriteState.value == QuestWriteState.SAVING) return
        mutableWriteState.value = QuestWriteState.IDLE
        launchAdaptation(questId, expectedCompletedChapters)
    }

    fun keepOriginalChapter(questId: String, expectedCompletedChapters: Int) {
        if (mutableWriteState.value == QuestWriteState.SAVING) return
        adaptationJob?.cancel()
        adaptationJob = null
        mutableAdaptationState.value = QuestAdaptationState.IDLE
        write {
            val kept = repository.keepOriginalChapter(questId, expectedCompletedChapters)
            val current = repository.latestQuest.first()
            if (kept || !current.awaitingAdaptation(questId, expectedCompletedChapters)) {
                QuestWriteState.IDLE
            } else {
                QuestWriteState.FAILED
            }
        }
    }

    /**
     * Moves the current chapter to another park or square nearby and has the task rewritten for it. Nothing is
     * saved until both are ready, so a failure leaves the chapter as it was.
     */
    fun changePlace(questId: String, expectedCompletedChapters: Int) {
        if (mutableWriteState.value == QuestWriteState.SAVING || photoState.value.savingPhoto ||
            placeChangeJob?.isActive == true || adaptationJob?.isActive == true
        ) return
        narrator.stop()
        mutablePlaceChangeState.value = PlaceChangeState.CHANGING
        placeChangeJob = viewModelScope.launch {
            val result = try {
                moveCurrentChapter(questId, expectedCompletedChapters)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                ensureActive()
                Log.w("QuestPlace", "Could not change the stop (${error.javaClass.simpleName})")
                PlaceChangeState.FAILED
            }
            ensureActive()
            mutablePlaceChangeState.value = result
        }
    }

    private suspend fun moveCurrentChapter(questId: String, expectedCompletedChapters: Int): PlaceChangeState {
        val quest = repository.latestQuest.first()
        val current = quest?.currentChapter?.place
        if (quest == null || current == null || quest.adventure.id != questId ||
            quest.completedChapters != expectedCompletedChapters || quest.pendingDiscovery != null
        ) return PlaceChangeState.IDLE
        val stops = quest.adventure.chapters.stops
        val replacement = places.replacementPlace(
            unreachable = current,
            next = quest.adventure.chapters.drop(expectedCompletedChapters + 1).stops.firstOrNull { it.id != current.id },
            durationMinutes = quest.adventure.estimatedDurationMinutes,
            inAdventure = stops,
            rejectedIds = rejectedPlaces.read(questId),
            dark = WalkConditions.at(current.latitude, current.longitude).light != WalkLight.DAYLIGHT,
            earlierStops = repository.earlierStops(),
            survey = chapterAdapter::survey,
        ) ?: return PlaceChangeState.NONE_NEARBY
        val chapter = chapterAdapter.move(quest, replacement)
        return withContext(NonCancellable) {
            if (repository.moveChapter(questId, expectedCompletedChapters, chapter)) {
                rejectedPlaces.add(questId, current.id)
                PlaceChangeState.CHANGED
            } else {
                PlaceChangeState.FAILED
            }
        }
    }

    private fun cancelPlaceChange() {
        placeChangeJob?.cancel()
        mutablePlaceChangeState.value = PlaceChangeState.IDLE
    }

    fun clearWriteResult() {
        if (mutableWriteState.value != QuestWriteState.SAVING) {
            mutableWriteState.value = QuestWriteState.IDLE
        }
    }

    fun selectPhoto(questId: String, chapterIndex: Int, uri: Uri) {
        if (mutableWriteState.value == QuestWriteState.SAVING || photoState.value.savingPhoto) return
        val previousJob = photoJob
        previousJob?.cancel()
        mutablePhotoState.update { it.copy(operation = PhotoOperation.IMPORTING, error = null) }
        photoJob = viewModelScope.launch {
            previousJob?.join()
            var preparedPath: String? = null
            var attached = false
            try {
                val quest = repository.latestQuest.first()
                if (!quest.acceptsPhoto(questId, chapterIndex)) {
                    mutablePhotoState.update { it.copy(operation = PhotoOperation.IDLE) }
                    return@launch
                }
                val previous = quest?.artifacts?.firstOrNull { it.chapterIndex == chapterIndex }
                val prepared = photoStore.prepare(uri, chapterIndex)
                preparedPath = prepared.relativePath
                ensureActive()
                withContext(NonCancellable) {
                    attached = repository.attachArtifact(questId, chapterIndex, prepared)
                    if (attached && previous != null) photoStore.delete(previous.relativePath)
                }
                ensureActive()
                mutablePhotoState.update {
                    it.copy(operation = PhotoOperation.IDLE, error = if (attached) null else PhotoError.IMPORT_FAILED)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                ensureActive()
                Log.w("QuestPhoto", "Could not import a photo (${error.javaClass.simpleName})")
                mutablePhotoState.update { it.copy(operation = PhotoOperation.IDLE, error = PhotoError.IMPORT_FAILED) }
            } finally {
                withContext(NonCancellable) {
                    if (!attached && preparedPath != null) photoStore.delete(preparedPath)
                    photoStore.discardCapture(uri)
                }
            }
        }
    }

    fun analyzePhoto(questId: String, chapterIndex: Int, artifactId: String) {
        if (mutableWriteState.value == QuestWriteState.SAVING || photoJob?.isActive == true) return
        mutablePhotoState.update { it.copy(operation = PhotoOperation.ANALYZING, error = null) }
        photoJob = viewModelScope.launch {
            try {
                val quest = repository.latestQuest.first()
                val artifact = quest?.artifacts?.firstOrNull { it.chapterIndex == chapterIndex && it.id == artifactId }
                if (!quest.acceptsPhoto(questId, chapterIndex) || artifact == null) {
                    mutablePhotoState.update { it.copy(operation = PhotoOperation.IDLE) }
                    return@launch
                }
                val bitmap = checkNotNull(photoStore.loadBitmap(artifact.relativePath)) { "The saved photo is missing." }
                val interpretation = try {
                    artifactAnalyzer.analyze(bitmap)
                } finally {
                    bitmap.recycle()
                }
                ensureActive()
                val saved = repository.recordArtifactAnalysis(
                    questId, chapterIndex, artifactId, interpretation.description,
                    interpretation.inferenceSource, interpretation.modelVersion,
                )
                ensureActive()
                mutablePhotoState.update {
                    it.copy(operation = PhotoOperation.IDLE, error = if (saved) null else PhotoError.ANALYSIS_FAILED)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                ensureActive()
                Log.w("QuestPhoto", "Could not analyze a photo (${error.javaClass.simpleName})")
                mutablePhotoState.update { it.copy(operation = PhotoOperation.IDLE, error = PhotoError.ANALYSIS_FAILED) }
            }
        }
    }

    fun removePhoto(questId: String, chapterIndex: Int, artifactId: String) {
        if (mutableWriteState.value == QuestWriteState.SAVING || photoState.value.savingPhoto) return
        val previousJob = photoJob
        previousJob?.cancel()
        mutablePhotoState.update { it.copy(operation = PhotoOperation.IMPORTING, error = null) }
        photoJob = viewModelScope.launch {
            previousJob?.join()
            try {
                val artifact = repository.latestQuest.first()?.artifacts?.firstOrNull { it.id == artifactId }
                val removed = withContext(NonCancellable) {
                    val removed = repository.removeArtifact(questId, chapterIndex, artifactId)
                    if (removed && artifact != null) photoStore.delete(artifact.relativePath)
                    removed
                }
                ensureActive()
                mutablePhotoState.update {
                    it.copy(operation = PhotoOperation.IDLE, error = if (removed) null else PhotoError.IMPORT_FAILED)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                ensureActive()
                mutablePhotoState.update { it.copy(operation = PhotoOperation.IDLE, error = PhotoError.IMPORT_FAILED) }
            }
        }
    }

    fun onLeaveQuest() {
        // The result of a finished change is old news on the next visit; one in progress goes on.
        if (placeChangeState.value != PlaceChangeState.CHANGING) mutablePlaceChangeState.value = PlaceChangeState.IDLE
        // A local import or removal still belongs to the original quest and chapter after navigation.
        if (!photoState.value.savingPhoto) cancelPhotoOperation()
        // Not earlier: Play's sheet would cover the ending of the story.
        if (finishedAdventure) {
            finishedAdventure = false
            viewModelScope.launch { considerReviewPrompt() }
        }
    }

    private fun cancelPhotoOperation() {
        photoJob?.cancel()
        mutablePhotoState.update { it.copy(operation = PhotoOperation.IDLE, error = null) }
    }

    fun refreshAiStatus() {
        if (availabilityJob?.isActive == true) return
        availabilityJob = viewModelScope.launch {
            val availability = artifactAnalyzer.availability()
            mutablePhotoState.update { it.copy(availability = availability) }
        }
    }

    fun downloadOnDeviceModel() {
        if (modelDownloadJob?.isActive == true || photoState.value.availability != OnDeviceAvailability.DOWNLOADABLE) return
        mutablePhotoState.update { it.copy(modelDownloading = true, modelDownloadFailed = false) }
        modelDownloadJob = viewModelScope.launch {
            try {
                artifactAnalyzer.downloadModel()
                mutablePhotoState.update { it.copy(modelDownloading = false) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w("OnDeviceModel", "Could not download a model (${error.javaClass.simpleName})")
                mutablePhotoState.update { it.copy(modelDownloading = false, modelDownloadFailed = true) }
            }
            refreshAiStatus()
        }
    }

    fun abandonQuest(questId: String, expectedCompletedChapters: Int) {
        if (mutableWriteState.value == QuestWriteState.SAVING || photoState.value.savingPhoto) return
        adaptationJob?.cancel()
        cancelPlaceChange()
        cancelPhotoOperation()
        mutableAdaptationState.value = QuestAdaptationState.IDLE
        write {
            if (!repository.abandonQuest(questId, expectedCompletedChapters)) return@write QuestWriteState.FAILED
            drafts.discard(questId)
            QuestWriteState.IDLE
        }
    }

    /** Starts reading a chapter aloud, or stops if it is already being read. The ending follows the last chapter. */
    fun toggleNarration(quest: QuestProgress, chapterIndex: Int) {
        val key = narrationKey(quest.adventure.id, chapterIndex)
        if (narrator.state.value.isPlaying(key)) {
            narrator.stop()
            return
        }
        val parts = chapterNarration(quest, chapterIndex)
        narrator.speak(key, parts, narrationLocale(parts, adventure = quest.adventure))
    }

    fun stopNarration() {
        narrator.stop()
    }

    override fun onCleared() {
        narrator.shutdown()
        super.onCleared()
    }

    /** Deletes an adventure from the journal together with its photo files. */
    fun deleteQuest(questId: String, onDeleted: () -> Unit = {}) {
        if (deleteJob?.isActive == true) return
        mutableDeleteFailed.value = false
        epilogueJobs.remove(questId)?.cancel()
        mutableEpilogueStatuses.update { it - questId }
        val isLatest = (questState.value as? QuestLoadState.Ready)?.quest?.adventure?.id == questId
        if (isLatest) {
            // Nothing may keep writing to an adventure that is going away.
            adaptationJob?.cancel()
            cancelPlaceChange()
            cancelPhotoOperation()
            mutableAdaptationState.value = QuestAdaptationState.IDLE
        }
        deleteJob = viewModelScope.launch {
            val deleted = try {
                withContext(NonCancellable) {
                    val photoPaths = repository.deleteQuest(questId) ?: return@withContext false
                    drafts.discard(questId)
                    rejectedPlaces.discard(questId)
                    AdventurePostcard.discard(getApplication())
                    onDeleted()
                    photoPaths.forEach { path ->
                        try {
                            photoStore.delete(path)
                        } catch (_: IllegalArgumentException) {
                            // A path the store would not have written; there is no file of ours to remove.
                        } catch (_: SecurityException) {
                            Log.w("QuestJournal", "Could not remove a deleted adventure's photo")
                        }
                    }
                    true
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w("QuestJournal", "Could not delete an adventure (${error.javaClass.simpleName})")
                false
            }
            mutableDeleteFailed.value = !deleted
        }
    }

    fun clearDeleteError() {
        mutableDeleteFailed.value = false
    }

    private fun launchAdaptation(questId: String, expectedCompletedChapters: Int) {
        if (adaptationJob?.isActive == true) return

        mutableAdaptationState.value = QuestAdaptationState.UPDATING
        adaptationJob = viewModelScope.launch {
            try {
                val quest = repository.latestQuest.first()
                if (!quest.awaitingAdaptation(questId, expectedCompletedChapters)) {
                    mutableAdaptationState.value = QuestAdaptationState.IDLE
                    return@launch
                }
                val replacement = chapterAdapter.adapt(checkNotNull(quest))
                ensureActive()
                val applied = repository.applyAdaptation(questId, expectedCompletedChapters, replacement)
                ensureActive()
                val current = repository.latestQuest.first()
                mutableAdaptationState.value = if (applied ||
                    !current.awaitingAdaptation(questId, expectedCompletedChapters)
                ) {
                    QuestAdaptationState.IDLE
                } else {
                    QuestAdaptationState.FAILED
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                ensureActive()
                Log.w("QuestAdaptation", "Could not update the story (${error.javaClass.simpleName})")
                mutableAdaptationState.value = QuestAdaptationState.FAILED
            }
        }
    }

    private fun write(operation: suspend () -> QuestWriteState) {
        if (mutableWriteState.value == QuestWriteState.SAVING) return

        mutableWriteState.value = QuestWriteState.SAVING
        viewModelScope.launch {
            mutableWriteState.value = try {
                operation()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w("QuestProgress", "Could not save quest progress (${error.javaClass.simpleName})")
                QuestWriteState.FAILED
            }
        }
    }
}

private fun QuestProgress?.awaitingAdaptation(questId: String, completedChapters: Int): Boolean =
    this?.adventure?.id == questId && this.completedChapters == completedChapters && pendingDiscovery != null

private fun QuestProgress?.acceptsPhoto(questId: String, chapterIndex: Int): Boolean =
    this?.adventure?.id == questId && isActive && completedChapters == chapterIndex && pendingDiscovery == null
