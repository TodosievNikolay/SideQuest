package com.example.sidequest.data.quest

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.sidequest.domain.adventure.DiscoveryAdaptationState
import com.example.sidequest.domain.adventure.DiscoveryChoice
import com.example.sidequest.domain.adventure.photo
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuestDatabaseMigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @get:Rule
    val migrationHelper = MigrationTestHelper(instrumentation, QuestDatabase::class.java)

    @Test
    fun migratesStartedQuestWithItsChaptersAndXp() = runBlocking {
        val databaseName = "sidequest-migration-${UUID.randomUUID()}.db"
        try {
            migrationHelper.createDatabase(databaseName, 1).use { database ->
                database.execSQL(
                    """
                    INSERT INTO quests
                        (id, title, introduction, estimatedDurationMinutes, estimatedCostPln, completedChapters)
                    VALUES ('saved', 'Evening Keys', 'Follow the clues.', 30, 0, 1)
                    """.trimIndent(),
                )
                for (position in 0 until 3) {
                    database.execSQL(
                        """
                        INSERT INTO quest_chapters (questId, position, title, mission, completionCriteria)
                        VALUES ('saved', ?, ?, 'Find a public landmark.', 'Write down one detail.')
                        """.trimIndent(),
                        arrayOf<Any?>(position, "Chapter ${position + 1}"),
                    )
                }
            }

            val database = Room.databaseBuilder(context, QuestDatabase::class.java, databaseName)
                .addMigrations(QuestDatabase.MIGRATION_1_2, QuestDatabase.MIGRATION_2_3, QuestDatabase.MIGRATION_3_4, QuestDatabase.MIGRATION_4_5, QuestDatabase.MIGRATION_5_6, QuestDatabase.MIGRATION_6_7, QuestDatabase.MIGRATION_7_8)
                .build()
            try {
                val repository = QuestRepository(database)
                val restored = requireNotNull(repository.latestQuest.first())

                assertEquals("saved", restored.adventure.id)
                assertEquals("Evening Keys", restored.adventure.title)
                assertEquals(3, restored.adventure.chapters.size)
                assertEquals(1, restored.completedChapters)
                assertEquals("Chapter 2", restored.currentChapter?.title)
                assertNull(restored.currentChapter?.storyContext)
                assertNull(restored.currentChapter?.place)
                assertNull(restored.adventure.cityName)
                assertEquals(50L, repository.playerProgress.first().totalXp)
                assertTrue(restored.discoveries.isEmpty())
                assertNull(restored.pendingDiscovery)

                assertTrue(repository.completeChapter(restored.adventure.id, 1, "An old sign has a circular pattern.", DiscoveryChoice.EXAMINE))
                assertEquals(100L, repository.playerProgress.first().totalXp)
            } finally {
                database.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun migratesContextualQuestWithoutInventingAPlace() = runBlocking {
        val databaseName = "sidequest-city-migration-${UUID.randomUUID()}.db"
        try {
            migrationHelper.createDatabase(databaseName, 2).use { database ->
                database.execSQL(
                    """
                    INSERT INTO quests
                        (id, title, introduction, estimatedDurationMinutes, estimatedCostPln, completedChapters)
                    VALUES ('saved-city', 'Evening Keys', 'Follow the clues.', 30, 0, 2)
                    """.trimIndent(),
                )
                for (position in 0 until 3) {
                    database.execSQL(
                        """
                        INSERT INTO quest_chapters
                            (questId, position, title, mission, completionCriteria, storyContext)
                        VALUES ('saved-city', ?, ?, 'Find a public landmark.', 'Write down one detail.', 'Follow the signal.')
                        """.trimIndent(),
                        arrayOf<Any?>(position, "Chapter ${position + 1}"),
                    )
                }
            }

            val database = Room.databaseBuilder(context, QuestDatabase::class.java, databaseName)
                .addMigrations(QuestDatabase.MIGRATION_2_3, QuestDatabase.MIGRATION_3_4, QuestDatabase.MIGRATION_4_5, QuestDatabase.MIGRATION_5_6, QuestDatabase.MIGRATION_6_7, QuestDatabase.MIGRATION_7_8)
                .build()
            try {
                val repository = QuestRepository(database)
                val restored = requireNotNull(repository.latestQuest.first())
                assertEquals("saved-city", restored.adventure.id)
                assertEquals(2, restored.completedChapters)
                assertEquals("Follow the signal.", restored.currentChapter?.storyContext)
                assertNull(restored.adventure.cityName)
                assertTrue(restored.adventure.chapters.all { it.place == null })
                assertEquals(100L, repository.playerProgress.first().totalXp)
                assertTrue(restored.discoveries.isEmpty())
                assertTrue(repository.completeChapter(restored.adventure.id, 2, "The final symbol follows my notes.", null))
                assertEquals(150L, repository.playerProgress.first().totalXp)
            } finally {
                database.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun migratesMappedQuestPreservingPlacesProgressAndXp() = runBlocking {
        val databaseName = "sidequest-discovery-migration-${UUID.randomUUID()}.db"
        try {
            migrationHelper.createDatabase(databaseName, 3).use { database ->
                database.execSQL(
                    """
                    INSERT INTO quests
                        (id, title, introduction, estimatedDurationMinutes, estimatedCostPln, completedChapters, cityName)
                    VALUES ('mapped', 'Mapped clues', 'Follow the mapped clues.', 60, 0, 1, 'Warsaw, Poland')
                    """.trimIndent(),
                )
                for (position in 0 until 3) {
                    database.execSQL(
                        """
                        INSERT INTO quest_chapters
                            (questId, position, title, mission, completionCriteria, storyContext,
                             place_id, place_name, place_category, place_latitude, place_longitude, place_sourceUrl)
                        VALUES ('mapped', ?, ?, ?, 'Record a detail.', ?, ?, ?, 'Square', 52.23, 21.0, ?)
                        """.trimIndent(),
                        arrayOf<Any?>(
                            position,
                            "Chapter ${position + 1}",
                            "Observe a public detail ${position + 1}.",
                            "Context ${position + 1}.",
                            "node:${position + 1}",
                            "Square ${position + 1}",
                            "https://www.openstreetmap.org/node/${position + 1}",
                        ),
                    )
                }
            }

            val database = Room.databaseBuilder(context, QuestDatabase::class.java, databaseName)
                .addMigrations(QuestDatabase.MIGRATION_3_4, QuestDatabase.MIGRATION_4_5, QuestDatabase.MIGRATION_5_6, QuestDatabase.MIGRATION_6_7, QuestDatabase.MIGRATION_7_8)
                .build()
            try {
                val repository = QuestRepository(database)
                val restored = requireNotNull(repository.latestQuest.first())
                assertEquals("Warsaw, Poland", restored.adventure.cityName)
                assertEquals(1, restored.completedChapters)
                assertEquals(3, restored.adventure.chapters.size)
                assertEquals(listOf("Square 1", "Square 2", "Square 3"), restored.adventure.chapters.map { it.place?.name })
                assertEquals("node:2", restored.currentChapter?.place?.id)
                assertEquals(52.23, requireNotNull(restored.currentChapter?.place).latitude, 0.0)
                assertEquals("https://www.openstreetmap.org/node/2", restored.currentChapter?.place?.sourceUrl)
                assertEquals("Context 2.", restored.currentChapter?.storyContext)
                assertTrue(restored.discoveries.isEmpty())
                assertNull(restored.pendingDiscovery)
                assertEquals(50L, repository.playerProgress.first().totalXp)

                assertTrue(repository.completeChapter("mapped", 1, "The second square has a curved sign.", DiscoveryChoice.CONNECT))
                val saved = requireNotNull(repository.latestQuest.first())
                assertEquals(DiscoveryAdaptationState.PENDING, saved.pendingDiscovery?.adaptationState)
                assertEquals("The second square has a curved sign.", saved.pendingDiscovery?.text)
                assertEquals(100L, repository.playerProgress.first().totalXp)
                assertTrue(repository.keepOriginalChapter("mapped", 2))
                assertTrue(repository.completeChapter("mapped", 2, "The signs form my final pattern.", null))
                assertEquals(150L, repository.playerProgress.first().totalXp)
            } finally {
                database.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun migratesPendingDiscoveryWithoutInventingDatesOrLosingProgress() = runBlocking {
        val databaseName = "sidequest-photo-migration-${UUID.randomUUID()}.db"
        try {
            migrationHelper.createDatabase(databaseName, 4).use { database ->
                database.execSQL(
                    """
                    INSERT INTO quests
                        (id, title, introduction, estimatedDurationMinutes, estimatedCostPln, completedChapters, cityName)
                    VALUES ('photo-ready', 'Saved signal', 'Follow the signal.', 30, 0, 1, 'Warsaw, Poland')
                    """.trimIndent(),
                )
                for (position in 0 until 3) {
                    database.execSQL(
                        """
                        INSERT INTO quest_chapters
                            (questId, position, title, mission, completionCriteria, storyContext,
                             place_id, place_name, place_category, place_latitude, place_longitude, place_sourceUrl)
                        VALUES ('photo-ready', ?, ?, ?, 'Record one clue.', 'Follow the clue.',
                                'node:12', 'Public square', 'Square', 52.23, 21.0, 'https://www.openstreetmap.org/node/12')
                        """.trimIndent(),
                        arrayOf<Any?>(position, "Signal ${position + 1}", "Observe detail ${position + 1}."),
                    )
                }
                database.execSQL(
                    """
                    INSERT INTO quest_discoveries (questId, chapterIndex, text, choice, adaptationState)
                    VALUES ('photo-ready', 0, 'A turquoise crescent on a sign.', 'EXAMINE', 'PENDING')
                    """.trimIndent(),
                )
            }

            val database = Room.databaseBuilder(context, QuestDatabase::class.java, databaseName)
                .addMigrations(QuestDatabase.MIGRATION_4_5, QuestDatabase.MIGRATION_5_6, QuestDatabase.MIGRATION_6_7, QuestDatabase.MIGRATION_7_8)
                .build()
            try {
                val repository = QuestRepository(database)
                val restored = requireNotNull(repository.latestQuest.first())
                assertTrue(restored.isActive)
                assertEquals(1, restored.completedChapters)
                assertEquals("A turquoise crescent on a sign.", restored.pendingDiscovery?.text)
                assertEquals(DiscoveryChoice.EXAMINE, restored.pendingDiscovery?.choice)
                assertEquals("node:12", restored.currentChapter?.place?.id)
                assertNull(restored.currentChapter?.place?.fact)
                assertNull(restored.currentChapter?.place?.factUrl)
                assertNull(restored.currentChapter?.place?.photo)
                assertEquals("Warsaw, Poland", restored.adventure.cityName)
                assertEquals(50L, repository.playerProgress.first().totalXp)
                assertTrue(restored.artifacts.isEmpty())
                assertNull(restored.startedAtEpochMillis)
                assertNull(restored.completedAtEpochMillis)
                assertNull(restored.abandonedAtEpochMillis)
                assertNull(restored.epilogue)

                assertTrue(repository.abandonQuest("photo-ready", 1))
                val abandoned = requireNotNull(repository.latestQuest.first())
                assertTrue(abandoned.isAbandoned)
                assertNull(abandoned.currentChapter)
                assertNull(abandoned.pendingDiscovery)
                assertEquals(50L, repository.playerProgress.first().totalXp)
                assertEquals(DiscoveryAdaptationState.KEPT_ORIGINAL, abandoned.discoveries.single().adaptationState)
            } finally {
                database.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun anAdventureFinishedBeforeEndingsExistedCanGetOne() = runBlocking {
        val databaseName = "sidequest-ending-migration-${UUID.randomUUID()}.db"
        try {
            migrationHelper.createDatabase(databaseName, 5).use { database ->
                database.execSQL(
                    """
                    INSERT INTO quests
                        (id, title, introduction, estimatedDurationMinutes, estimatedCostPln, completedChapters, completedAtEpochMillis)
                    VALUES ('finished', 'Saved signal', 'Follow the signal.', 30, 0, 3, 1000)
                    """.trimIndent(),
                )
                for (position in 0 until 3) {
                    database.execSQL(
                        "INSERT INTO quest_chapters (questId, position, title, mission, completionCriteria) VALUES ('finished', ?, ?, ?, 'Done.')",
                        arrayOf<Any?>(position, "Signal ${position + 1}", "Observe detail ${position + 1}."),
                    )
                }
            }

            val database = Room.databaseBuilder(context, QuestDatabase::class.java, databaseName)
                .addMigrations(QuestDatabase.MIGRATION_5_6, QuestDatabase.MIGRATION_6_7, QuestDatabase.MIGRATION_7_8)
                .build()
            try {
                val repository = QuestRepository(database)
                val restored = requireNotNull(repository.latestQuest.first())
                assertTrue(restored.isComplete)
                assertEquals(1000L, restored.completedAtEpochMillis)
                assertNull(restored.epilogue)

                assertTrue(repository.saveEpilogue("finished", "The signal fades into the morning."))
                assertEquals("The signal fades into the morning.", repository.latestQuest.first()?.epilogue)
                assertEquals(150L, repository.playerProgress.first().totalXp)
            } finally {
                database.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }
}
