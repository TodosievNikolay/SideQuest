package com.example.sidequest.data.quest

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.sidequest.domain.adventure.QuestPlace
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "quests")
internal data class QuestEntity(
    @PrimaryKey val id: String,
    val title: String,
    val introduction: String,
    val estimatedDurationMinutes: Int,
    val estimatedCostPln: Int,
    val completedChapters: Int = 0,
    val cityName: String? = null,
    val startedAtEpochMillis: Long? = null,
    val completedAtEpochMillis: Long? = null,
    val abandonedAtEpochMillis: Long? = null,
    val epilogue: String? = null,
)

@Entity(
    tableName = "quest_chapters",
    primaryKeys = ["questId", "position"],
    foreignKeys = [
        ForeignKey(
            entity = QuestEntity::class,
            parentColumns = ["id"],
            childColumns = ["questId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class QuestChapterEntity(
    val questId: String,
    val position: Int,
    val title: String,
    val mission: String,
    val completionCriteria: String,
    val storyContext: String?,
    @Embedded(prefix = "place_")
    val place: QuestPlace? = null,
)

@Entity(
    tableName = "quest_discoveries",
    primaryKeys = ["questId", "chapterIndex"],
    foreignKeys = [
        ForeignKey(
            entity = QuestChapterEntity::class,
            parentColumns = ["questId", "position"],
            childColumns = ["questId", "chapterIndex"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class QuestDiscoveryEntity(
    val questId: String,
    val chapterIndex: Int,
    val text: String,
    val choice: String?,
    val adaptationState: String,
)

@Entity(
    tableName = "quest_artifacts",
    primaryKeys = ["questId", "chapterIndex"],
    foreignKeys = [
        ForeignKey(
            entity = QuestChapterEntity::class,
            parentColumns = ["questId", "position"],
            childColumns = ["questId", "chapterIndex"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class QuestArtifactEntity(
    val questId: String,
    val chapterIndex: Int,
    val id: String,
    val relativePath: String,
    val analysis: String?,
    val inferenceSource: String?,
    val createdAtEpochMillis: Long,
    val modelVersion: String?,
)

internal data class QuestWithChapters(
    @Embedded val quest: QuestEntity,
    @Relation(parentColumn = "id", entityColumn = "questId")
    val chapters: List<QuestChapterEntity>,
    @Relation(parentColumn = "id", entityColumn = "questId")
    val discoveries: List<QuestDiscoveryEntity>,
    @Relation(parentColumn = "id", entityColumn = "questId")
    val artifacts: List<QuestArtifactEntity>,
)

@Dao
internal abstract class QuestDao {
    @Transaction
    @Query("SELECT * FROM quests ORDER BY rowid DESC LIMIT 1")
    abstract fun observeLatestQuest(): Flow<QuestWithChapters?>

    @Transaction
    @Query("SELECT * FROM quests ORDER BY rowid DESC")
    abstract fun observeJournal(): Flow<List<QuestWithChapters>>

    @Query("SELECT COALESCE(SUM(completedChapters), 0) FROM quests")
    abstract fun observeCompletedChapterCount(): Flow<Long>

    @Transaction
    open suspend fun start(
        quest: QuestEntity,
        chapters: List<QuestChapterEntity>,
        chapterCount: Int,
    ): Boolean {
        if (hasActiveQuest(chapterCount) || insertQuest(quest) == -1L) return false

        insertChapters(chapters)
        return true
    }

    @Query("SELECT EXISTS(SELECT 1 FROM quests WHERE completedChapters < :chapterCount AND abandonedAtEpochMillis IS NULL)")
    protected abstract suspend fun hasActiveQuest(chapterCount: Int): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertQuest(quest: QuestEntity): Long

    @Insert
    protected abstract suspend fun insertChapters(chapters: List<QuestChapterEntity>)

    @Transaction
    open suspend fun completeChapter(
        questId: String,
        expectedCompletedChapters: Int,
        chapterCount: Int,
        discovery: QuestDiscoveryEntity,
    ): Boolean {
        if (advanceChapter(questId, expectedCompletedChapters, chapterCount, System.currentTimeMillis()) != 1) return false
        insertDiscovery(discovery)
        return true
    }

    @Insert
    protected abstract suspend fun insertDiscovery(discovery: QuestDiscoveryEntity)

    @Query(
        """
        UPDATE quests
        SET completedChapters = completedChapters + 1,
            completedAtEpochMillis = CASE
                WHEN completedChapters + 1 = :chapterCount THEN :completedAtEpochMillis
                ELSE completedAtEpochMillis END
        WHERE id = :questId
          AND completedChapters = :expectedCompletedChapters
          AND completedChapters < :chapterCount
          AND abandonedAtEpochMillis IS NULL
          AND NOT EXISTS (
              SELECT 1 FROM quest_discoveries
              WHERE questId = :questId AND adaptationState = 'PENDING'
          )
        """,
    )
    protected abstract suspend fun advanceChapter(
        questId: String,
        expectedCompletedChapters: Int,
        chapterCount: Int,
        completedAtEpochMillis: Long,
    ): Int

    @Transaction
    open suspend fun applyAdaptation(
        questId: String,
        expectedCompletedChapters: Int,
        title: String,
        mission: String,
        completionCriteria: String,
        storyContext: String,
    ): Boolean {
        val quest = findQuest(questId) ?: return false
        if (quest.completedChapters != expectedCompletedChapters || quest.abandonedAtEpochMillis != null) return false
        val discovery = findDiscovery(questId, expectedCompletedChapters - 1) ?: return false
        if (discovery.adaptationState != "PENDING") return false
        val chapters = findChapters(questId)
        if (chapters.none { it.position == expectedCompletedChapters }) return false
        if (chapters.repeatText(expectedCompletedChapters, title, mission)) return false

        check(updateChapterText(questId, expectedCompletedChapters, title, mission, completionCriteria, storyContext) == 1)
        check(resolveDiscovery(questId, expectedCompletedChapters - 1, "APPLIED") == 1)
        return true
    }

    /** Replaces the chapter being played. Later chapters set at the same place move along with it. */
    @Transaction
    open suspend fun moveChapter(replacement: QuestChapterEntity, chapterCount: Int): Boolean {
        val questId = replacement.questId
        if (!isEditableChapter(questId, replacement.position, chapterCount)) return false
        val chapters = findChapters(questId)
        val current = chapters.firstOrNull { it.position == replacement.position } ?: return false
        if (chapters.repeatText(replacement.position, replacement.title, replacement.mission)) return false

        val oldPlace = current.place
        val newPlace = replacement.place
        val followers = chapters.filter { it.position > current.position && oldPlace != null && it.place?.id == oldPlace.id }
            .map { chapter ->
                fun renamed(text: String): String =
                    if (oldPlace == null || newPlace == null) text else text.replace(oldPlace.name, newPlace.name)
                chapter.copy(
                    mission = renamed(chapter.mission),
                    completionCriteria = renamed(chapter.completionCriteria),
                    storyContext = chapter.storyContext?.let(::renamed),
                    place = newPlace,
                )
            }
        check(updateChapters(listOf(replacement) + followers) == 1 + followers.size)
        return true
    }

    private fun List<QuestChapterEntity>.repeatText(position: Int, title: String, mission: String): Boolean = any {
        it.position != position &&
            (it.title.equals(title, ignoreCase = true) || it.mission.equals(mission, ignoreCase = true))
    }

    @Update
    protected abstract suspend fun updateChapters(chapters: List<QuestChapterEntity>): Int

    @Query("SELECT * FROM quests WHERE id = :questId")
    protected abstract suspend fun findQuest(questId: String): QuestEntity?

    @Query("SELECT * FROM quest_chapters WHERE questId = :questId ORDER BY position")
    protected abstract suspend fun findChapters(questId: String): List<QuestChapterEntity>

    @Query("SELECT * FROM quest_discoveries WHERE questId = :questId AND chapterIndex = :chapterIndex")
    protected abstract suspend fun findDiscovery(questId: String, chapterIndex: Int): QuestDiscoveryEntity?

    @Query(
        """
        UPDATE quest_chapters
        SET title = :title, mission = :mission, completionCriteria = :completionCriteria, storyContext = :storyContext
        WHERE questId = :questId AND position = :chapterIndex
        """,
    )
    protected abstract suspend fun updateChapterText(
        questId: String,
        chapterIndex: Int,
        title: String,
        mission: String,
        completionCriteria: String,
        storyContext: String,
    ): Int

    @Query(
        """
        UPDATE quest_discoveries SET adaptationState = :state
        WHERE questId = :questId AND chapterIndex = :chapterIndex AND adaptationState = 'PENDING'
        """,
    )
    protected abstract suspend fun resolveDiscovery(questId: String, chapterIndex: Int, state: String): Int

    @Transaction
    open suspend fun keepOriginalChapter(questId: String, expectedCompletedChapters: Int): Boolean {
        val quest = findQuest(questId) ?: return false
        if (quest.completedChapters != expectedCompletedChapters || quest.abandonedAtEpochMillis != null) return false
        return resolveDiscovery(questId, expectedCompletedChapters - 1, "KEPT_ORIGINAL") == 1
    }

    @Transaction
    open suspend fun attachArtifact(artifact: QuestArtifactEntity, chapterCount: Int): Boolean {
        if (!isEditableChapter(artifact.questId, artifact.chapterIndex, chapterCount)) return false
        if (artifactIdentityUsedElsewhere(artifact.questId, artifact.chapterIndex, artifact.id, artifact.relativePath)) return false
        insertArtifact(artifact)
        return true
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insertArtifact(artifact: QuestArtifactEntity)

    @Query(
        """
        SELECT EXISTS(SELECT 1 FROM quest_artifacts
        WHERE (id = :id OR relativePath = :relativePath)
          AND NOT (questId = :questId AND chapterIndex = :chapterIndex))
        """,
    )
    protected abstract suspend fun artifactIdentityUsedElsewhere(
        questId: String,
        chapterIndex: Int,
        id: String,
        relativePath: String,
    ): Boolean

    @Transaction
    open suspend fun removeArtifact(questId: String, chapterIndex: Int, artifactId: String, chapterCount: Int): Boolean {
        if (!isEditableChapter(questId, chapterIndex, chapterCount)) return false
        return deleteArtifact(questId, chapterIndex, artifactId) == 1
    }

    @Query("DELETE FROM quest_artifacts WHERE questId = :questId AND chapterIndex = :chapterIndex AND id = :artifactId")
    protected abstract suspend fun deleteArtifact(questId: String, chapterIndex: Int, artifactId: String): Int

    @Transaction
    open suspend fun recordArtifactAnalysis(
        questId: String,
        chapterIndex: Int,
        artifactId: String,
        analysis: String,
        source: String,
        modelVersion: String?,
        chapterCount: Int,
    ): Boolean {
        if (!isEditableChapter(questId, chapterIndex, chapterCount)) return false
        return updateArtifactAnalysis(questId, chapterIndex, artifactId, analysis, source, modelVersion) == 1
    }

    @Query(
        """
        UPDATE quest_artifacts SET analysis = :analysis, inferenceSource = :source, modelVersion = :modelVersion
        WHERE questId = :questId AND chapterIndex = :chapterIndex AND id = :artifactId
        """,
    )
    protected abstract suspend fun updateArtifactAnalysis(
        questId: String,
        chapterIndex: Int,
        artifactId: String,
        analysis: String,
        source: String,
        modelVersion: String?,
    ): Int

    private suspend fun isEditableChapter(questId: String, chapterIndex: Int, chapterCount: Int): Boolean {
        val quest = findQuest(questId) ?: return false
        return quest.abandonedAtEpochMillis == null && quest.completedChapters == chapterIndex &&
            chapterIndex in 0 until chapterCount && !hasPendingDiscovery(questId)
    }

    @Query("SELECT EXISTS(SELECT 1 FROM quest_discoveries WHERE questId = :questId AND adaptationState = 'PENDING')")
    protected abstract suspend fun hasPendingDiscovery(questId: String): Boolean

    @Transaction
    open suspend fun abandonQuest(questId: String, completedChapters: Int, chapterCount: Int): Boolean {
        if (markAbandoned(questId, completedChapters, chapterCount, System.currentTimeMillis()) != 1) return false
        resolvePendingOnAbandon(questId)
        return true
    }

    @Query(
        """
        UPDATE quests SET abandonedAtEpochMillis = :abandonedAt
        WHERE id = :questId AND completedChapters = :completedChapters
          AND completedChapters < :chapterCount AND abandonedAtEpochMillis IS NULL
        """,
    )
    protected abstract suspend fun markAbandoned(
        questId: String,
        completedChapters: Int,
        chapterCount: Int,
        abandonedAt: Long,
    ): Int

    @Query("UPDATE quest_discoveries SET adaptationState = 'KEPT_ORIGINAL' WHERE questId = :questId AND adaptationState = 'PENDING'")
    protected abstract suspend fun resolvePendingOnAbandon(questId: String): Int

    /** Keeps the first ending written for a finished adventure. */
    @Query("UPDATE quests SET epilogue = :epilogue WHERE id = :questId AND completedChapters = :chapterCount AND epilogue IS NULL")
    abstract suspend fun saveEpilogue(questId: String, epilogue: String, chapterCount: Int): Int

    /**
     * Deletes a quest; chapters, discoveries and artifact rows go with it through the cascading foreign keys.
     * Returns the artifact photo paths the caller should remove, or null when no such quest existed.
     */
    @Transaction
    open suspend fun deleteQuest(questId: String): List<String>? {
        val photoPaths = artifactPaths(questId)
        return if (deleteQuestRow(questId) == 1) photoPaths else null
    }

    @Query("SELECT relativePath FROM quest_artifacts WHERE questId = :questId")
    protected abstract suspend fun artifactPaths(questId: String): List<String>

    @Query("DELETE FROM quests WHERE id = :questId")
    protected abstract suspend fun deleteQuestRow(questId: String): Int
}

@Database(
    entities = [QuestEntity::class, QuestChapterEntity::class, QuestDiscoveryEntity::class, QuestArtifactEntity::class],
    version = 8,
    exportSchema = true,
)
internal abstract class QuestDatabase : RoomDatabase() {
    abstract fun quests(): QuestDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE quest_chapters ADD COLUMN storyContext TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE quests ADD COLUMN cityName TEXT")
                db.execSQL("ALTER TABLE quest_chapters ADD COLUMN place_id TEXT")
                db.execSQL("ALTER TABLE quest_chapters ADD COLUMN place_name TEXT")
                db.execSQL("ALTER TABLE quest_chapters ADD COLUMN place_category TEXT")
                db.execSQL("ALTER TABLE quest_chapters ADD COLUMN place_latitude REAL")
                db.execSQL("ALTER TABLE quest_chapters ADD COLUMN place_longitude REAL")
                db.execSQL("ALTER TABLE quest_chapters ADD COLUMN place_sourceUrl TEXT")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS quest_discoveries (
                        questId TEXT NOT NULL,
                        chapterIndex INTEGER NOT NULL,
                        text TEXT NOT NULL,
                        choice TEXT,
                        adaptationState TEXT NOT NULL,
                        PRIMARY KEY(questId, chapterIndex),
                        FOREIGN KEY(questId, chapterIndex) REFERENCES quest_chapters(questId, position)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE quests ADD COLUMN startedAtEpochMillis INTEGER")
                db.execSQL("ALTER TABLE quests ADD COLUMN completedAtEpochMillis INTEGER")
                db.execSQL("ALTER TABLE quests ADD COLUMN abandonedAtEpochMillis INTEGER")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS quest_artifacts (
                        questId TEXT NOT NULL,
                        chapterIndex INTEGER NOT NULL,
                        id TEXT NOT NULL,
                        relativePath TEXT NOT NULL,
                        analysis TEXT,
                        inferenceSource TEXT,
                        createdAtEpochMillis INTEGER NOT NULL,
                        modelVersion TEXT,
                        PRIMARY KEY(questId, chapterIndex),
                        FOREIGN KEY(questId, chapterIndex) REFERENCES quest_chapters(questId, position)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE quests ADD COLUMN epilogue TEXT")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE quest_chapters ADD COLUMN place_fact TEXT")
                db.execSQL("ALTER TABLE quest_chapters ADD COLUMN place_factUrl TEXT")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE quest_chapters ADD COLUMN place_photoUrl TEXT")
                db.execSQL("ALTER TABLE quest_chapters ADD COLUMN place_photoPage TEXT")
                db.execSQL("ALTER TABLE quest_chapters ADD COLUMN place_photoCredit TEXT")
            }
        }

        @Volatile
        private var instance: QuestDatabase? = null

        fun getInstance(context: Context): QuestDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                QuestDatabase::class.java,
                "sidequest.db",
            ).addMigrations(
                MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7,
                MIGRATION_7_8,
            ).build().also { instance = it }
        }
    }
}
