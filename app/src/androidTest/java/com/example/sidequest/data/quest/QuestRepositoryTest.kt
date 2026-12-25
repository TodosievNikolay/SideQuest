package com.example.sidequest.data.quest

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureChapter
import com.example.sidequest.domain.adventure.AdventureResponseParser
import com.example.sidequest.domain.adventure.DiscoveryAdaptationState
import com.example.sidequest.domain.adventure.DiscoveryChoice
import com.example.sidequest.domain.adventure.EpilogueParser
import com.example.sidequest.domain.adventure.QuestDiscovery
import com.example.sidequest.domain.adventure.QuestPlace
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuestRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun validatesChapterCountAndStartsOnlyOneConcurrentQuest() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, QuestDatabase::class.java).build()
        try {
            val repository = QuestRepository(database)
            val firstQuest = adventure("first")
            val secondQuest = adventure("second")

            assertFalse(repository.start(firstQuest.copy(chapters = firstQuest.chapters.dropLast(1))))
            assertNull(repository.latestQuest.first())
            assertPlayerProgress(repository, xp = 0, level = 1, xpToNextLevel = 100)

            val firstStart = async { repository.start(firstQuest) }
            val secondStart = async { repository.start(secondQuest) }
            val startedFirst = firstStart.await()
            val startedSecond = secondStart.await()
            assertTrue(startedFirst xor startedSecond)

            val saved = requireNotNull(repository.latestQuest.first())
            assertEquals(if (startedFirst) firstQuest else secondQuest, saved.adventure)
            assertEquals(0, saved.completedChapters)
            assertPlayerProgress(repository, xp = 0, level = 1, xpToNextLevel = 100)
        } finally {
            database.close()
        }
    }

    @Test
    fun onlyAFinishedAdventureKeepsItsFirstEnding() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, QuestDatabase::class.java).build()
        try {
            val repository = QuestRepository(database)
            val quest = adventure("ending")
            assertTrue(repository.start(quest))
            assertFalse(repository.saveEpilogue(quest.id, "Too early."))
            for (chapter in 0 until 3) {
                assertTrue(repository.completeChapter(quest.id, chapter, "Note $chapter", DiscoveryChoice.CONNECT.takeIf { chapter < 2 }))
                if (chapter < 2) assertTrue(repository.keepOriginalChapter(quest.id, chapter + 1))
            }

            assertFalse(repository.saveEpilogue(quest.id, " "))
            assertFalse(repository.saveEpilogue(quest.id, "a".repeat(EpilogueParser.MAX_LENGTH + 1)))
            assertFalse(repository.saveEpilogue("unknown", "The end."))
            assertTrue(repository.saveEpilogue(quest.id, " The end. "))
            assertFalse(repository.saveEpilogue(quest.id, "Another end."))
            assertEquals("The end.", repository.latestQuest.first()?.epilogue)
        } finally {
            database.close()
        }
    }

    @Test
    fun resumesProgressAfterReopeningAndRejectsDuplicateCompletion() = runBlocking {
        val databaseName = "sidequest-test-${UUID.randomUUID()}.db"
        val quest = adventure("first")
        try {
            val initialDatabase = Room.databaseBuilder(context, QuestDatabase::class.java, databaseName).build()
            try {
                val repository = QuestRepository(initialDatabase)
                assertTrue(repository.start(quest))

                val firstCompletion = async {
                    repository.completeChapter(quest.id, 0, "  A blue spiral on a public sign.  ", DiscoveryChoice.EXAMINE)
                }
                val duplicateCompletion = async {
                    repository.completeChapter(quest.id, 0, "A different observation.", DiscoveryChoice.CONNECT)
                }
                val firstWon = firstCompletion.await()
                assertTrue(firstWon xor duplicateCompletion.await())
                val saved = requireNotNull(repository.latestQuest.first())
                assertEquals(1, saved.discoveries.size)
                assertEquals(if (firstWon) "A blue spiral on a public sign." else "A different observation.", saved.discoveries.single().text)
            } finally {
                initialDatabase.close()
            }

            val reopenedDatabase = Room.databaseBuilder(context, QuestDatabase::class.java, databaseName).build()
            try {
                val repository = QuestRepository(reopenedDatabase)
                val resumed = requireNotNull(repository.latestQuest.first())
                assertEquals(quest, resumed.adventure)
                assertEquals(1, resumed.completedChapters)
                assertEquals(quest.chapters[1], resumed.currentChapter)
                assertEquals(1, resumed.discoveries.size)
                assertEquals(DiscoveryAdaptationState.PENDING, resumed.pendingDiscovery?.adaptationState)
                assertEquals(0, resumed.pendingDiscovery?.chapterIndex)
                assertPlayerProgress(repository, xp = 50, level = 1, xpToNextLevel = 50)

                assertFalse(repository.completeChapter(quest.id, 2, "Final result.", null))
                assertFalse(repository.completeChapter(quest.id, 1, "A related pattern.", DiscoveryChoice.CONNECT))
                assertPlayerProgress(repository, xp = 50, level = 1, xpToNextLevel = 50)
                assertTrue(repository.keepOriginalChapter(quest.id, 1))
                assertFalse(repository.keepOriginalChapter(quest.id, 1))
                assertFalse(repository.applyAdaptation(quest.id, 1, adaptedChapter(quest.chapters[1], 1)))
                assertEquals(quest.chapters[1], repository.latestQuest.first()?.currentChapter)
                assertTrue(repository.completeChapter(quest.id, 1, "A related pattern.", DiscoveryChoice.CONNECT))
                assertPlayerProgress(repository, xp = 100, level = 2, xpToNextLevel = 100)
                assertTrue(repository.keepOriginalChapter(quest.id, 2))
                assertTrue(repository.completeChapter(quest.id, 2, "The spiral and pattern form my symbol.", null))
                assertFalse(repository.completeChapter(quest.id, 2, "Duplicate final result.", null))
                assertFalse(repository.completeChapter(quest.id, 3, "Unexpected chapter.", null))
                assertPlayerProgress(repository, xp = 150, level = 2, xpToNextLevel = 50)

                val completed = requireNotNull(repository.latestQuest.first())
                assertTrue(completed.isComplete)
                assertNull(completed.currentChapter)
                assertNull(completed.pendingDiscovery)
                assertEquals(3, completed.discoveries.size)
                assertNull(completed.discoveries.last().choice)
                assertFalse(repository.start(quest))

                val nextQuest = adventure("second")
                assertTrue(repository.start(nextQuest))
                assertEquals(nextQuest, repository.latestQuest.first()?.adventure)
                assertPlayerProgress(repository, xp = 150, level = 2, xpToNextLevel = 50)
                assertTrue(repository.completeChapter(nextQuest.id, 0, "Another public detail.", DiscoveryChoice.EXAMINE))
                assertPlayerProgress(repository, xp = 200, level = 3, xpToNextLevel = 100)
            } finally {
                reopenedDatabase.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun validatesDiscoveryBeforeChangingProgress() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, QuestDatabase::class.java).build()
        try {
            val repository = QuestRepository(database)
            val quest = adventure("validated")
            assertTrue(repository.start(quest))

            assertFalse(repository.completeChapter(quest.id, 0, "   ", DiscoveryChoice.EXAMINE))
            assertFalse(repository.completeChapter(quest.id, 0, "a".repeat(QuestDiscovery.MAX_TEXT_LENGTH + 1), DiscoveryChoice.EXAMINE))
            assertFalse(repository.completeChapter(quest.id, 0, "A valid detail.", null))
            assertFalse(repository.completeChapter(quest.id, -1, "A valid detail.", DiscoveryChoice.EXAMINE))
            assertFalse(repository.completeChapter(quest.id, 3, "A valid detail.", null))
            assertFalse(repository.completeChapter("missing", 0, "A valid detail.", DiscoveryChoice.EXAMINE))
            assertFalse(repository.applyAdaptation(quest.id, 1, adaptedChapter(quest.chapters[1], 1)))
            assertFalse(repository.keepOriginalChapter(quest.id, 1))

            val saved = requireNotNull(repository.latestQuest.first())
            assertEquals(0, saved.completedChapters)
            assertTrue(saved.discoveries.isEmpty())
            assertEquals(0L, repository.playerProgress.first().totalXp)
        } finally {
            database.close()
        }
    }

    @Test
    fun appliesOnlyNextChapterTextAndResolvesAdaptationExactlyOnce() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, QuestDatabase::class.java).build()
        try {
            val repository = QuestRepository(database)
            val quest = adventure("adapted")
            assertTrue(repository.start(quest))
            assertTrue(repository.completeChapter(quest.id, 0, "A blue spiral on a public sign.", DiscoveryChoice.EXAMINE))

            val replacement = adaptedChapter(quest.chapters[1], 1).copy(place = quest.chapters[0].place)
            assertFalse(repository.applyAdaptation(quest.id, 0, replacement))
            assertFalse(repository.applyAdaptation(quest.id, 2, replacement))
            assertFalse(repository.applyAdaptation(quest.id, 1, replacement.copy(title = quest.chapters[0].title)))
            assertFalse(repository.applyAdaptation(quest.id, 1, replacement.copy(mission = quest.chapters[2].mission)))
            assertFalse(repository.applyAdaptation(quest.id, 1, replacement.copy(storyContext = " ")))
            assertFalse(repository.applyAdaptation(quest.id, 1, replacement.copy(mission = "a".repeat(AdventureResponseParser.MAX_MISSION_LENGTH + 1))))
            assertEquals(DiscoveryAdaptationState.PENDING, repository.latestQuest.first()?.pendingDiscovery?.adaptationState)

            assertTrue(repository.applyAdaptation(quest.id, 1, replacement))
            assertFalse(repository.applyAdaptation(quest.id, 1, replacement))
            assertFalse(repository.keepOriginalChapter(quest.id, 1))
            val adapted = requireNotNull(repository.latestQuest.first())
            assertNull(adapted.pendingDiscovery)
            assertEquals(DiscoveryAdaptationState.APPLIED, adapted.discoveries.single().adaptationState)
            assertEquals(quest.chapters[0], adapted.adventure.chapters[0])
            assertEquals(quest.chapters[2], adapted.adventure.chapters[2])
            assertEquals(replacement.copy(place = quest.chapters[1].place), adapted.currentChapter)
            assertEquals(quest.chapters.map { it.place }, adapted.adventure.chapters.map { it.place })
            assertEquals(quest.copy(chapters = adapted.adventure.chapters), adapted.adventure)
            assertEquals(50L, repository.playerProgress.first().totalXp)

            assertTrue(repository.completeChapter(quest.id, 1, "The blue spiral matches a railing curve.", DiscoveryChoice.CONNECT))
            assertFalse(repository.applyAdaptation(quest.id, 1, replacement.copy(title = "Late response")))
            val finalReplacement = adaptedChapter(quest.chapters[2], 2)
            val apply = async { repository.applyAdaptation(quest.id, 2, finalReplacement) }
            val keep = async { repository.keepOriginalChapter(quest.id, 2) }
            val applied = apply.await()
            assertTrue(applied xor keep.await())

            val resolved = requireNotNull(repository.latestQuest.first())
            assertNull(resolved.pendingDiscovery)
            assertEquals(
                if (applied) DiscoveryAdaptationState.APPLIED else DiscoveryAdaptationState.KEPT_ORIGINAL,
                resolved.discoveries.last().adaptationState,
            )
            assertEquals(if (applied) finalReplacement else quest.chapters[2], resolved.currentChapter)
            assertFalse(repository.applyAdaptation(quest.id, 2, finalReplacement.copy(title = "Late final response")))
            assertFalse(repository.keepOriginalChapter(quest.id, 2))
            assertEquals(100L, repository.playerProgress.first().totalXp)
            assertFalse(repository.completeChapter(quest.id, 2, "The final symbol is complete.", DiscoveryChoice.CONNECT))
            assertTrue(repository.completeChapter(quest.id, 2, "The final symbol is complete.", null))
            assertEquals(150L, repository.playerProgress.first().totalXp)
        } finally {
            database.close()
        }
    }

    @Test
    fun movesTheCurrentChapterAndLaterOnesAtTheSamePlace() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, QuestDatabase::class.java).build()
        try {
            val repository = QuestRepository(database)
            val original = adventure("moved")
            // Chapters 2 and 3 share a stop, as they do when only two places are close enough.
            val shared = requireNotNull(original.chapters[1].place)
            val quest = original.copy(
                chapters = original.chapters.take(2) +
                    original.chapters[2].copy(mission = "Finish at ${shared.name}.", place = shared),
            )
            val park = QuestPlace(
                "W9", "River Park", "Park", 52.24, 21.02, "https://www.openstreetmap.org/way/9",
                fact = "The park opened in 1902.", factUrl = "https://en.wikipedia.org/wiki/River_Park",
            )
            val replacement = adaptedChapter(quest.chapters[1], 1).copy(place = park)
            assertTrue(repository.start(quest))
            assertTrue(repository.completeChapter(quest.id, 0, "A blue spiral on a public sign.", DiscoveryChoice.EXAMINE))
            // The next chapter is still waiting for the discovery to be worked in.
            assertFalse(repository.moveChapter(quest.id, 1, replacement))
            assertTrue(repository.keepOriginalChapter(quest.id, 1))

            assertFalse(repository.moveChapter(quest.id, 0, replacement))
            assertFalse(repository.moveChapter(quest.id, 1, replacement.copy(place = null)))
            assertFalse(repository.moveChapter(quest.id, 1, replacement.copy(title = quest.chapters[0].title)))
            assertFalse(repository.moveChapter(quest.id, 1, replacement.copy(storyContext = " ")))
            assertEquals(quest, repository.latestQuest.first()?.adventure)

            assertTrue(repository.moveChapter(quest.id, 1, replacement))
            val moved = requireNotNull(repository.latestQuest.first())
            assertEquals(1, moved.completedChapters)
            assertEquals(1, moved.discoveries.size)
            assertEquals(
                listOf(quest.chapters[0], replacement, quest.chapters[2].copy(mission = "Finish at River Park.", place = park)),
                moved.adventure.chapters,
            )

            assertTrue(repository.abandonQuest(quest.id, 1))
            assertFalse(repository.moveChapter(quest.id, 1, replacement.copy(title = "Too late")))
        } finally {
            database.close()
        }
    }

    private fun adaptedChapter(original: AdventureChapter, index: Int) = original.copy(
        title = "Spiral clue $index",
        mission = "Compare your recorded blue spiral with another visible curve $index.",
        completionCriteria = "Record one comparison.",
        storyContext = "Your blue spiral connects the next clue $index.",
    )

    private suspend fun assertPlayerProgress(
        repository: QuestRepository,
        xp: Long,
        level: Long,
        xpToNextLevel: Int,
    ) {
        val progress = repository.playerProgress.first()
        assertEquals(xp, progress.totalXp)
        assertEquals(level, progress.level)
        assertEquals(xpToNextLevel, progress.xpToNextLevel)
    }

    private fun adventure(id: String) = Adventure(
        id = id,
        title = "The Evening Keys",
        introduction = "Look for patterns along your usual route.",
        estimatedDurationMinutes = 30,
        estimatedCostPln = 0,
        cityName = "Warsaw, Mazowieckie, Poland",
        chapters = (1..3).map { number ->
            AdventureChapter(
                title = "Chapter $number",
                mission = "Find a public landmark.",
                completionCriteria = "Write down one detail.",
                storyContext = "The landmark holds clue $number.",
                place = QuestPlace(
                    id = "W$number",
                    name = "Public square $number",
                    category = "square",
                    latitude = 52.2297 + number * 0.0001,
                    longitude = 21.0122 + number * 0.0001,
                    sourceUrl = "https://www.openstreetmap.org/way/$number",
                ),
            )
        },
    )
}
