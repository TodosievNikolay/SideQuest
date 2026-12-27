package com.example.sidequest.domain.adventure

import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AdventureRewardsTest {
    private val first = finished("first", 1)
    private val second = finished("second", 2)
    private val third = finished("third", 3)

    @Test
    fun theFirstAdventureBringsALevelAndItsAchievement() {
        assertEquals(AdventureRewards(2, listOf(Achievement.FIRST_QUEST)), rewards(first, listOf(first)))
        // 300 XP in total after the second one.
        assertEquals(AdventureRewards(4, emptyList()), rewards(second, listOf(second, first)))
    }

    @Test
    fun laterAdventuresDoNotChangeWhatAnEarlierOneBrought() {
        val journal = listOf(third, second, first)
        assertEquals(AdventureRewards(5, listOf(Achievement.THREE_QUESTS)), rewards(third, journal))
        assertEquals(AdventureRewards(4, emptyList()), rewards(second, journal))
    }

    @Test
    fun onlyPlacesSeenForTheFirstTimeAreNew() {
        fun QuestProgress.at(vararg names: String) = copy(
            adventure = adventure.copy(chapters = adventure.chapters.mapIndexed { index, chapter ->
                chapter.copy(place = QuestPlace("node:${names[index]}", names[index], "Park", 52.0, 21.0, "https://www.openstreetmap.org/"))
            }),
        )
        val before = first.at("Oak", "Elm", "Oak")
        assertEquals(2, rewards(before, listOf(before))?.newPlaces)
        val after = second.at("Elm", "Ash", "Oak")
        assertEquals(1, rewards(after, listOf(after, before))?.newPlaces)
    }

    @Test
    fun aJournalThatHasNotCaughtUpYetIsNotAProblem() {
        val stillPlaying = second.copy(completedChapters = 2, completedAtEpochMillis = null)
        assertEquals(AdventureRewards(4, emptyList()), rewards(second, listOf(stillPlaying, first)))
    }

    @Test
    fun unfinishedAdventuresAndOldSavesWithoutADateBringNothing() {
        assertNull(rewards(first.copy(completedChapters = 1, completedAtEpochMillis = null, abandonedAtEpochMillis = 1L), listOf(first)))
        assertNull(rewards(first.copy(completedAtEpochMillis = null), listOf(first)))
    }

    private fun rewards(quest: QuestProgress, journal: List<QuestProgress>) = AdventureRewards.of(quest, journal, ZoneOffset.UTC)

    private fun finished(id: String, day: Long) = QuestProgress(
        adventure = Adventure(id, id, "Intro", 30, 0, List(3) { AdventureChapter("$it", "Mission", "Done") }, "Warsaw, Poland"),
        completedChapters = 3,
        completedAtEpochMillis = day * 86_400_000L,
    )
}
