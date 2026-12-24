package com.example.sidequest.feature.quest

import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureChapter
import com.example.sidequest.domain.adventure.DiscoveryAdaptationState
import com.example.sidequest.domain.adventure.DiscoveryChoice
import com.example.sidequest.domain.adventure.QuestDiscovery
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.QuestProgress
import org.junit.Assert.assertEquals
import org.junit.Test

class AdventureShareTextTest {
    private val adventure = Adventure(
        id = "a",
        title = "The Whispering Gale",
        introduction = "Intro",
        estimatedDurationMinutes = 30,
        estimatedCostPln = 0,
        chapters = listOf(
            AdventureChapter("Breeze Stopwatch", "m1", "c1", place = place("Skwer Za Murami")),
            AdventureChapter("Audio Trapper", "m2", "c2"),
            AdventureChapter("Final Word", "m3", "c3", place = place("Park Oliwski")),
        ),
        cityName = "Gdańsk, Poland",
    )

    @Test
    fun listsFinishedChaptersWithPlacesAndThePlayersNotes() {
        val quest = QuestProgress(
            adventure = adventure,
            completedChapters = 2,
            discoveries = listOf(
                QuestDiscovery(0, " The gust took 7 seconds ", DiscoveryChoice.EXAMINE, DiscoveryAdaptationState.APPLIED),
            ),
            abandonedAtEpochMillis = 1L,
        )

        assertEquals(
            """
            My SideQuest adventure:
            The Whispering Gale
            Gdańsk, Poland

            1. Breeze Stopwatch · Skwer Za Murami
               “The gust took 7 seconds”

            2. Audio Trapper

            Footer
            """.trimIndent(),
            adventureShareText(quest, "My SideQuest adventure:", "Footer"),
        )
    }

    @Test
    fun endsWithTheEndingWhenThereIsOne() {
        val quest = QuestProgress(adventure = adventure, completedChapters = 3, epilogue = "The gale finally lets go.")

        assertEquals(
            "3. Final Word · Park Oliwski\n\nThe gale finally lets go.\n\nFooter",
            adventureShareText(quest, "My SideQuest adventure:", "Footer").substringAfter("2. Audio Trapper\n\n"),
        )
    }

    private fun place(name: String) = QuestPlace(name, name, "Park", 54.0, 18.0, "https://www.openstreetmap.org/way/1")
}
