package com.example.sidequest.data.quest

import android.content.Context
import android.util.Log
import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureChapter
import com.example.sidequest.domain.adventure.AdventureResponseParser
import com.example.sidequest.domain.adventure.AiInferenceSource
import com.example.sidequest.domain.adventure.DiscoveryAdaptationState
import com.example.sidequest.domain.adventure.DiscoveryChoice
import com.example.sidequest.domain.adventure.EpilogueParser
import com.example.sidequest.domain.adventure.ExplorerProfile
import com.example.sidequest.domain.adventure.PlayerProgress
import com.example.sidequest.domain.adventure.QuestDiscovery
import com.example.sidequest.domain.adventure.QuestArtifact
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.QuestProgress
import com.example.sidequest.domain.adventure.stops
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class QuestRepository internal constructor(database: QuestDatabase) {
    constructor(context: Context) : this(QuestDatabase.getInstance(context))

    private val quests = database.quests()

    val playerProgress: Flow<PlayerProgress> = quests.observeCompletedChapterCount().map { completedChapters ->
        PlayerProgress.fromCompletedChapters(completedChapters)
    }

    val latestQuest: Flow<QuestProgress?> = quests.observeLatestQuest().map { it?.toProgress() }

    val journal: Flow<List<QuestProgress>> = quests.observeJournal().map { stored -> stored.map { it.toProgress() } }

    val profile: Flow<ExplorerProfile> = journal.map { ExplorerProfile.fromQuests(it) }

    /**
     * Every place an adventure in the journal led to, once per adventure. New places are a bonus, so a journal that
     * can't be read only means that none are known.
     */
    suspend fun earlierStops(): List<QuestPlace> = try {
        journal.first().flatMap { quest -> quest.adventure.chapters.stops.distinctBy { it.id } }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Log.w("QuestRepository", "Could not read earlier stops (${error.javaClass.simpleName})")
        emptyList()
    }

    suspend fun start(adventure: Adventure): Boolean {
        val chapterCount = AdventureResponseParser.CHAPTER_COUNT
        if (adventure.id.isBlank() || adventure.chapters.size != chapterCount) return false

        val quest = QuestEntity(
            id = adventure.id,
            title = adventure.title,
            introduction = adventure.introduction,
            estimatedDurationMinutes = adventure.estimatedDurationMinutes,
            estimatedCostPln = adventure.estimatedCostPln,
            cityName = adventure.cityName,
            startedAtEpochMillis = System.currentTimeMillis(),
        )
        val chapters = adventure.chapters.mapIndexed { position, chapter ->
            QuestChapterEntity(
                questId = adventure.id,
                position = position,
                title = chapter.title,
                mission = chapter.mission,
                completionCriteria = chapter.completionCriteria,
                storyContext = chapter.storyContext,
                place = chapter.place,
            )
        }
        return quests.start(quest, chapters, chapterCount)
    }

    suspend fun completeChapter(
        questId: String,
        expectedCompletedChapters: Int,
        text: String,
        choice: DiscoveryChoice?,
    ): Boolean {
        val chapterCount = AdventureResponseParser.CHAPTER_COUNT
        if (expectedCompletedChapters !in 0 until chapterCount) return false
        val trimmedText = text.trim()
        if (trimmedText.isBlank() || trimmedText.length > QuestDiscovery.MAX_TEXT_LENGTH) return false
        val hasNextChapter = expectedCompletedChapters < chapterCount - 1
        if (hasNextChapter != (choice != null)) return false

        return quests.completeChapter(
            questId,
            expectedCompletedChapters,
            chapterCount,
            QuestDiscoveryEntity(
                questId = questId,
                chapterIndex = expectedCompletedChapters,
                text = trimmedText,
                choice = choice?.name,
                adaptationState = if (hasNextChapter) "PENDING" else "KEPT_ORIGINAL",
            ),
        )
    }

    suspend fun applyAdaptation(
        questId: String,
        expectedCompletedChapters: Int,
        replacement: AdventureChapter,
    ): Boolean {
        if (expectedCompletedChapters !in 1 until AdventureResponseParser.CHAPTER_COUNT) return false
        val text = replacement.validText() ?: return false
        return quests.applyAdaptation(
            questId, expectedCompletedChapters, text.title, text.mission, text.completionCriteria, text.storyContext.orEmpty(),
        )
    }

    /** Moves the chapter being played to [replacement]'s place, together with later chapters set at the old one. */
    suspend fun moveChapter(
        questId: String,
        expectedCompletedChapters: Int,
        replacement: AdventureChapter,
    ): Boolean {
        val chapterCount = AdventureResponseParser.CHAPTER_COUNT
        if (expectedCompletedChapters !in 0 until chapterCount) return false
        val place = replacement.place ?: return false
        val text = replacement.validText() ?: return false
        return quests.moveChapter(
            QuestChapterEntity(
                questId = questId,
                position = expectedCompletedChapters,
                title = text.title,
                mission = text.mission,
                completionCriteria = text.completionCriteria,
                storyContext = text.storyContext,
                place = place,
            ),
            chapterCount,
        )
    }

    private fun AdventureChapter.validText(): AdventureChapter? = copy(
        title = title.trim(),
        mission = mission.trim(),
        completionCriteria = completionCriteria.trim(),
        storyContext = storyContext?.trim().orEmpty(),
    ).takeIf {
        it.title.fits(AdventureResponseParser.MAX_TITLE_LENGTH) &&
            it.mission.fits(AdventureResponseParser.MAX_MISSION_LENGTH) &&
            it.completionCriteria.fits(AdventureResponseParser.MAX_COMPLETION_LENGTH) &&
            it.storyContext.orEmpty().fits(AdventureResponseParser.MAX_STORY_CONTEXT_LENGTH)
    }

    suspend fun keepOriginalChapter(questId: String, expectedCompletedChapters: Int): Boolean {
        if (expectedCompletedChapters !in 1 until AdventureResponseParser.CHAPTER_COUNT) return false
        return quests.keepOriginalChapter(questId, expectedCompletedChapters)
    }

    suspend fun abandonQuest(questId: String, expectedCompletedChapters: Int): Boolean {
        val chapterCount = AdventureResponseParser.CHAPTER_COUNT
        if (expectedCompletedChapters !in 0 until chapterCount) return false
        return quests.abandonQuest(questId, expectedCompletedChapters, chapterCount)
    }

    /** Saves the ending of a finished adventure; false when it isn't finished or already has one. */
    suspend fun saveEpilogue(questId: String, epilogue: String): Boolean {
        val text = epilogue.trim()
        return text.fits(EpilogueParser.MAX_LENGTH) &&
            quests.saveEpilogue(questId, text, AdventureResponseParser.CHAPTER_COUNT) == 1
    }

    suspend fun attachArtifact(questId: String, expectedChapterIndex: Int, artifact: QuestArtifact): Boolean {
        val chapterCount = AdventureResponseParser.CHAPTER_COUNT
        if (expectedChapterIndex !in 0 until chapterCount || artifact.chapterIndex != expectedChapterIndex ||
            !artifact.relativePath.matches(ARTIFACT_PATH) || artifact.relativePath != "artifacts/${artifact.id}.jpg" ||
            artifact.createdAtEpochMillis <= 0 ||
            (artifact.analysis == null) != (artifact.inferenceSource == null) ||
            artifact.analysis?.fits(QuestArtifact.MAX_ANALYSIS_LENGTH) == false ||
            artifact.modelVersion?.fits(QuestArtifact.MAX_MODEL_VERSION_LENGTH) == false ||
            (artifact.modelVersion != null && artifact.analysis == null)
        ) return false

        return quests.attachArtifact(
            QuestArtifactEntity(
                questId = questId,
                chapterIndex = artifact.chapterIndex,
                id = artifact.id,
                relativePath = artifact.relativePath,
                analysis = artifact.analysis?.trim(),
                inferenceSource = artifact.inferenceSource?.name,
                createdAtEpochMillis = artifact.createdAtEpochMillis,
                modelVersion = artifact.modelVersion?.trim(),
            ),
            chapterCount,
        )
    }

    suspend fun removeArtifact(questId: String, expectedChapterIndex: Int, artifactId: String): Boolean {
        val chapterCount = AdventureResponseParser.CHAPTER_COUNT
        if (expectedChapterIndex !in 0 until chapterCount) return false
        return quests.removeArtifact(questId, expectedChapterIndex, artifactId, chapterCount)
    }

    suspend fun recordArtifactAnalysis(
        questId: String,
        expectedChapterIndex: Int,
        artifactId: String,
        analysis: String,
        source: AiInferenceSource,
        modelVersion: String? = null,
    ): Boolean {
        val chapterCount = AdventureResponseParser.CHAPTER_COUNT
        val trimmed = analysis.trim()
        val version = modelVersion?.trim()
        if (expectedChapterIndex !in 0 until chapterCount || !trimmed.fits(QuestArtifact.MAX_ANALYSIS_LENGTH) ||
            version?.fits(QuestArtifact.MAX_MODEL_VERSION_LENGTH) == false
        ) return false
        return quests.recordArtifactAnalysis(questId, expectedChapterIndex, artifactId, trimmed, source.name, version, chapterCount)
    }

    /**
     * Deletes an adventure with its chapters, discoveries and photo records; its XP leaves the totals too.
     * Returns the stored photo paths to remove from disk, or null when nothing was deleted.
     */
    suspend fun deleteQuest(questId: String): List<String>? =
        if (questId.isBlank()) null else quests.deleteQuest(questId)

    private fun String.fits(maxLength: Int): Boolean = isNotBlank() && length <= maxLength

    companion object {
        private val ARTIFACT_PATH = Regex("artifacts/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\.jpg")
    }
}

private fun QuestWithChapters.toProgress() = QuestProgress(
    adventure = Adventure(
        id = quest.id,
        title = quest.title,
        introduction = quest.introduction,
        estimatedDurationMinutes = quest.estimatedDurationMinutes,
        estimatedCostPln = quest.estimatedCostPln,
        chapters = chapters.sortedBy(QuestChapterEntity::position).map { chapter ->
            AdventureChapter(
                title = chapter.title,
                mission = chapter.mission,
                completionCriteria = chapter.completionCriteria,
                storyContext = chapter.storyContext,
                place = chapter.place,
            )
        },
        cityName = quest.cityName,
    ),
    completedChapters = quest.completedChapters,
    discoveries = discoveries.sortedBy(QuestDiscoveryEntity::chapterIndex).map { discovery ->
        QuestDiscovery(
            chapterIndex = discovery.chapterIndex,
            text = discovery.text,
            choice = discovery.choice?.let(DiscoveryChoice::valueOf),
            adaptationState = DiscoveryAdaptationState.valueOf(discovery.adaptationState),
        )
    },
    artifacts = artifacts.sortedBy(QuestArtifactEntity::chapterIndex).map { artifact ->
        QuestArtifact(
            id = artifact.id,
            chapterIndex = artifact.chapterIndex,
            relativePath = artifact.relativePath,
            analysis = artifact.analysis,
            inferenceSource = artifact.inferenceSource?.let(AiInferenceSource::valueOf),
            createdAtEpochMillis = artifact.createdAtEpochMillis,
            modelVersion = artifact.modelVersion,
        )
    },
    startedAtEpochMillis = quest.startedAtEpochMillis,
    completedAtEpochMillis = quest.completedAtEpochMillis,
    abandonedAtEpochMillis = quest.abandonedAtEpochMillis,
    epilogue = quest.epilogue,
)
