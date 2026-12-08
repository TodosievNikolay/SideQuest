package com.example.sidequest.data.quest

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.sidequest.domain.adventure.Achievement
import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureChapter
import com.example.sidequest.domain.adventure.AiInferenceSource
import com.example.sidequest.domain.adventure.DiscoveryAdaptationState
import com.example.sidequest.domain.adventure.DiscoveryChoice
import com.example.sidequest.domain.adventure.QuestArtifact
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuestArtifactRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun artifactIdentityAndAnalysisSurviveReopenWithoutChangingProgress(): Unit = runBlocking {
        val name = "sidequest-artifacts-${UUID.randomUUID()}.db"
        val quest = adventure("artifact-quest")
        val first = artifact(0)
        val replacement = artifact(0)
        try {
            val initialDatabase = Room.databaseBuilder(context, QuestDatabase::class.java, name).build()
            try {
                val repository = QuestRepository(initialDatabase)
                assertTrue(repository.start(quest))
                assertFalse(repository.attachArtifact(quest.id, 0, first.copy(relativePath = "../outside.jpg")))
                assertFalse(repository.attachArtifact(quest.id, 0, first.copy(chapterIndex = 1)))
                assertFalse(repository.attachArtifact(quest.id, 1, artifact(1)))
                assertTrue(repository.attachArtifact(quest.id, 0, first))
                assertFalse(repository.recordArtifactAnalysis(quest.id, 0, "stale", "A blue curve.", AiInferenceSource.CLOUD))
                assertTrue(repository.recordArtifactAnalysis(quest.id, 0, first.id, "  A turquoise crescent.  ", AiInferenceSource.CLOUD))
                assertEquals("A turquoise crescent.", repository.latestQuest.first()?.artifacts?.single()?.analysis)
                assertTrue(repository.attachArtifact(quest.id, 0, replacement))
                assertFalse(repository.recordArtifactAnalysis(quest.id, 0, first.id, "A late old result.", AiInferenceSource.CLOUD))
                assertFalse(repository.removeArtifact(quest.id, 0, first.id))
                assertEquals(replacement, repository.latestQuest.first()?.artifacts?.single())
                assertFalse(repository.recordArtifactAnalysis(quest.id, 0, replacement.id, "A turquoise crescent.", AiInferenceSource.ON_DEVICE, "x".repeat(161)))
                assertTrue(repository.recordArtifactAnalysis(quest.id, 0, replacement.id, "A turquoise crescent.", AiInferenceSource.ON_DEVICE, "local-fixture-v1"))
                assertEquals(0L, repository.playerProgress.first().totalXp)
                assertEquals(0, repository.profile.first().artifacts)
                assertTrue(repository.completeChapter(quest.id, 0, "A turquoise crescent.", DiscoveryChoice.EXAMINE))
                assertFalse(repository.removeArtifact(quest.id, 0, replacement.id))
                assertFalse(repository.recordArtifactAnalysis(quest.id, 0, replacement.id, "A late rewrite.", AiInferenceSource.CLOUD))
                assertFalse(repository.attachArtifact(quest.id, 1, artifact(1)))
            } finally {
                initialDatabase.close()
            }
            val reopenedDatabase = Room.databaseBuilder(context, QuestDatabase::class.java, name).build()
            try {
                val repository = QuestRepository(reopenedDatabase)
                val saved = requireNotNull(repository.latestQuest.first())
                assertEquals(quest, saved.adventure)
                assertEquals(1, saved.completedChapters)
                assertEquals("A turquoise crescent.", saved.pendingDiscovery?.text)
                assertEquals(replacement.copy(analysis = "A turquoise crescent.", inferenceSource = AiInferenceSource.ON_DEVICE, modelVersion = "local-fixture-v1"), saved.artifacts.single())
                assertNotNull(saved.startedAtEpochMillis)
                assertNull(saved.completedAtEpochMillis)
                assertEquals(50L, repository.playerProgress.first().totalXp)
                assertEquals(1, repository.profile.first().artifacts)
                assertTrue(Achievement.FIRST_PHOTO in repository.profile.first().achievements)
            } finally {
                reopenedDatabase.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun abandonmentPreservesEarnedXpAndNotesWhileRejectingLateWrites(): Unit = runBlocking {
        withMemoryRepository { repository ->
            val quest = adventure("abandoned")
            val photo = artifact(0)
            assertTrue(repository.start(quest))
            assertTrue(repository.attachArtifact(quest.id, 0, photo))
            assertTrue(repository.completeChapter(quest.id, 0, "A blue spiral.", DiscoveryChoice.CONNECT))
            assertFalse(repository.abandonQuest(quest.id, 0))
            assertTrue(repository.abandonQuest(quest.id, 1))
            assertFalse(repository.abandonQuest(quest.id, 1))
            val abandoned = requireNotNull(repository.latestQuest.first())
            assertTrue(abandoned.isAbandoned)
            assertFalse(abandoned.isActive)
            assertFalse(abandoned.isComplete)
            assertNull(abandoned.currentChapter)
            assertNull(abandoned.pendingDiscovery)
            assertNotNull(abandoned.abandonedAtEpochMillis)
            assertNull(abandoned.completedAtEpochMillis)
            assertEquals(listOf(photo), abandoned.artifacts)
            assertEquals(DiscoveryAdaptationState.KEPT_ORIGINAL, abandoned.discoveries.single().adaptationState)
            assertFalse(repository.completeChapter(quest.id, 1, "Another clue.", DiscoveryChoice.EXAMINE))
            assertFalse(repository.keepOriginalChapter(quest.id, 1))
            assertFalse(repository.applyAdaptation(quest.id, 1, quest.chapters[1].copy(title = "Late story")))
            assertFalse(repository.attachArtifact(quest.id, 1, artifact(1)))
            assertFalse(repository.removeArtifact(quest.id, 0, photo.id))
            assertFalse(repository.recordArtifactAnalysis(quest.id, 0, photo.id, "Late interpretation.", AiInferenceSource.CLOUD))
            assertEquals(50L, repository.playerProgress.first().totalXp)
            assertTrue(repository.start(adventure("next")))
            assertFalse(repository.attachArtifact("next", 0, photo))
            assertEquals(listOf("next", "abandoned"), repository.journal.first().map { it.adventure.id })
            assertEquals(1, repository.profile.first().completedMissions)
            assertEquals(0, repository.profile.first().completedQuests)
            assertEquals(2, repository.profile.first().totalAdventures)
            assertEquals(50L, repository.profile.first().player.totalXp)
        }
    }

    @Test
    fun completionAndAbandonCompeteWithoutAwardingDuplicateXp(): Unit = runBlocking {
        withMemoryRepository { repository ->
            val quest = adventure("racing")
            assertTrue(repository.start(quest))
            val complete = async { repository.completeChapter(quest.id, 0, "A crescent.", DiscoveryChoice.EXAMINE) }
            val abandon = async { repository.abandonQuest(quest.id, 0) }
            val completed = complete.await()
            assertTrue(completed xor abandon.await())
            val saved = requireNotNull(repository.latestQuest.first())
            assertEquals(if (completed) 1 else 0, saved.completedChapters)
            assertEquals(if (completed) 50L else 0L, repository.playerProgress.first().totalXp)
            assertEquals(if (completed) 1 else 0, saved.discoveries.size)
        }
    }

    @Test
    fun journalAndAchievementsUsePersistedGameplayTotals(): Unit = runBlocking {
        withMemoryRepository { repository ->
            for (number in 1..3) {
                val quest = adventure("completed-$number")
                assertTrue(repository.start(quest))
                if (number == 1) assertTrue(repository.attachArtifact(quest.id, 0, artifact(0)))
                for (chapter in 0..2) {
                    assertTrue(repository.completeChapter(quest.id, chapter, "Recorded clue $chapter.", if (chapter < 2) DiscoveryChoice.CONNECT else null))
                    if (chapter < 2) assertTrue(repository.keepOriginalChapter(quest.id, chapter + 1))
                }
                val completed = requireNotNull(repository.latestQuest.first())
                assertNotNull(completed.completedAtEpochMillis)
                assertNotNull(completed.startedAtEpochMillis)
                assertFalse(repository.abandonQuest(quest.id, 2))
            }
            assertTrue(repository.start(adventure("stopped")))
            assertTrue(repository.completeChapter("stopped", 0, "A final saved detail.", DiscoveryChoice.EXAMINE))
            assertTrue(repository.abandonQuest("stopped", 1))
            assertTrue(repository.start(adventure("active")))
            val profile = repository.profile.first()
            assertEquals(3, profile.completedQuests)
            assertEquals(5, profile.totalAdventures)
            assertEquals(10, profile.completedMissions)
            assertEquals(10, profile.discoveries)
            assertEquals(1, profile.artifacts)
            assertEquals(500L, profile.player.totalXp)
            assertEquals(
                setOf(Achievement.FIRST_QUEST, Achievement.THREE_QUESTS, Achievement.FIVE_DISCOVERIES, Achievement.FIRST_PHOTO),
                profile.achievements,
            )
            assertEquals(1, profile.weeklyStreak)
            assertEquals(listOf("active", "stopped", "completed-3", "completed-2", "completed-1"), repository.journal.first().map { it.adventure.id })
        }
    }

    @Test
    fun deletingAnAdventureRemovesItsRowsXpAndReturnsItsPhotoPaths(): Unit = runBlocking {
        withMemoryRepository { repository ->
            val kept = adventure("kept")
            assertTrue(repository.start(kept))
            assertTrue(repository.completeChapter(kept.id, 0, "A kept clue.", DiscoveryChoice.EXAMINE))
            assertTrue(repository.abandonQuest(kept.id, 1))

            val deleted = adventure("deleted")
            val photo = artifact(0)
            assertTrue(repository.start(deleted))
            assertTrue(repository.attachArtifact(deleted.id, 0, photo))
            assertTrue(repository.completeChapter(deleted.id, 0, "A deleted clue.", DiscoveryChoice.CONNECT))
            assertEquals(100L, repository.playerProgress.first().totalXp)

            assertNull(repository.deleteQuest(""))
            assertNull(repository.deleteQuest("missing"))
            assertEquals(listOf(photo.relativePath), repository.deleteQuest(deleted.id))
            assertNull(repository.deleteQuest(deleted.id))

            assertEquals(listOf("kept"), repository.journal.first().map { it.adventure.id })
            assertEquals("kept", repository.latestQuest.first()?.adventure?.id)
            assertEquals(50L, repository.playerProgress.first().totalXp)
            val profile = repository.profile.first()
            assertEquals(1, profile.totalAdventures)
            assertEquals(1, profile.discoveries)
            assertEquals(0, profile.artifacts)
            // The photo path is free again, so the cascade removed the artifact row as well.
            assertTrue(repository.start(adventure("after")))
            assertTrue(repository.attachArtifact("after", 0, photo))
        }
    }

    private suspend fun withMemoryRepository(block: suspend (QuestRepository) -> Unit) {
        val database = Room.inMemoryDatabaseBuilder(context, QuestDatabase::class.java).build()
        try {
            block(QuestRepository(database))
        } finally {
            database.close()
        }
    }

    private fun artifact(chapterIndex: Int): QuestArtifact {
        val id = UUID.randomUUID().toString()
        return QuestArtifact(id, chapterIndex, "artifacts/$id.jpg", createdAtEpochMillis = System.currentTimeMillis())
    }

    private fun adventure(id: String) = Adventure(
        id = id,
        title = "The Quiet Signal",
        introduction = "Use three clues to record a signal.",
        estimatedDurationMinutes = 30,
        estimatedCostPln = 0,
        chapters = (1..3).map { number ->
            AdventureChapter("Signal $number", "Observe detail $number.", "Record clue $number.", "The signal grows with clue $number.")
        },
    )
}
