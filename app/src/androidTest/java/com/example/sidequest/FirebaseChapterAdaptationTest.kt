package com.example.sidequest

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.sidequest.data.ai.FirebaseChapterAdapter
import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureChapter
import com.example.sidequest.domain.adventure.AdventureResponseParser
import com.example.sidequest.domain.adventure.DiscoveryAdaptationState
import com.example.sidequest.domain.adventure.DiscoveryChoice
import com.example.sidequest.domain.adventure.EpilogueParser
import com.example.sidequest.domain.adventure.QuestDiscovery
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.QuestProgress
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FirebaseChapterAdaptationTest {
    @Test
    fun savedObservationChangesTheNextChapterThroughFirebase(): Unit = runBlocking {
        assumeTrue(
            "Enable explicitly to send an adaptation request to Firebase.",
            InstrumentationRegistry.getArguments().getString("adaptationSmokeTest") == "true",
        )
        // A saved-quest fixture keeps this cloud check independent of the map provider.
        val place = QuestPlace(
            "node:31529076", "Żarnowiec", QuestPlace.SETTLEMENT_AREA_CATEGORY,
            54.7887218, 18.0812105, "https://www.openstreetmap.org/node/31529076",
        )
        val adventure = Adventure(
            id = "adaptation-cloud-check",
            title = "The Quiet Signal",
            introduction = "Gather two visual clues and combine them into a personal signal sketch.",
            estimatedDurationMinutes = 30,
            estimatedCostPln = 0,
            chapters = listOf(
                AdventureChapter("First Mark", "Choose a visible shape in your public surroundings and record it.", "One noted shape.", "The first mark starts the signal.", place),
                AdventureChapter("Second Mark", "Record one more nearby shape.", "Two noted shapes.", "Another mark will add contrast.", place),
                AdventureChapter("Your Signal", "Combine the two marks in one sketch.", "A completed signal sketch.", "Both discoveries make a signal of your own.", place),
            ),
            cityName = "Żarnowiec, Pomeranian Voivodeship, Poland",
        )
        val quest = QuestProgress(
            adventure = adventure,
            completedChapters = 1,
            discoveries = listOf(
                QuestDiscovery(
                    chapterIndex = 0,
                    text = "I noted a turquoise crescent shape on a public sign.",
                    choice = DiscoveryChoice.EXAMINE,
                    adaptationState = DiscoveryAdaptationState.PENDING,
                ),
            ),
        )

        val adapted = FirebaseChapterAdapter().adapt(quest)

        assertEquals(place, adapted.place)
        assertNotEquals(adventure.chapters[1], adapted)
        assertTrue(adapted.title.length in 1..AdventureResponseParser.MAX_TITLE_LENGTH)
        assertTrue(adapted.storyContext.orEmpty().length in 1..AdventureResponseParser.MAX_STORY_CONTEXT_LENGTH)
        assertTrue(adapted.mission.length in 1..AdventureResponseParser.MAX_MISSION_LENGTH)
        assertTrue(adapted.completionCriteria.length in 1..AdventureResponseParser.MAX_COMPLETION_LENGTH)
        val text = "${adapted.title} ${adapted.storyContext} ${adapted.mission} ${adapted.completionCriteria}"
        assertTrue("The adapted chapter must carry a concrete recorded observation forward.",
            text.contains("crescent", ignoreCase = true) || text.contains("turquoise", ignoreCase = true))
        assertEquals(1, quest.completedChapters)
        assertEquals(0, adventure.estimatedCostPln)
        Log.i("ChapterAdaptationCheck", "A saved observation was used in a bounded next chapter with the original map location.")

        val square = QuestPlace(
            "way:1", "Plac Zamkowy", "Square", 54.79, 18.08, "https://www.openstreetmap.org/way/1",
        )
        val playing = quest.copy(
            discoveries = quest.discoveries.map { it.copy(adaptationState = DiscoveryAdaptationState.APPLIED) },
        )
        val moved = FirebaseChapterAdapter().move(playing, square)

        assertEquals(square, moved.place)
        val movedText = "${moved.title} ${moved.storyContext} ${moved.mission} ${moved.completionCriteria}"
        assertFalse("The moved chapter must not send the player to the old place.", movedText.contains(place.name))
        Log.i("ChapterAdaptationCheck", "Moved chapter: $movedText")
    }

    @Test
    fun theEndingUsesWhatThePlayerFound(): Unit = runBlocking {
        assumeTrue(
            "Enable explicitly to have an ending written by Firebase.",
            InstrumentationRegistry.getArguments().getString("adaptationSmokeTest") == "true",
        )
        val finished = QuestProgress(
            adventure = Adventure(
                id = "ending-cloud-check",
                title = "The Clockmaker's Missing Minute",
                introduction = "A clockmaker has lost one minute of the city's time. Follow three traces and decide where it has been hiding.",
                estimatedDurationMinutes = 45,
                estimatedCostPln = 0,
                chapters = listOf(
                    AdventureChapter("The Quiet Bench", "Sit for sixty seconds and list every sound.", "Three sounds.", "The minute was last heard here."),
                    AdventureChapter("The Slow Bell", "Walk one loop and pick the oldest detail.", "One old detail.", "Someone is stretching the minute."),
                    AdventureChapter("Sixty Seconds Home", "Choose where the minute should live.", "A home for the minute.", "The minute wants a home."),
                ),
                cityName = "Warsaw, Poland",
            ),
            completedChapters = 3,
            discoveries = listOf(
                QuestDiscovery(0, "A woodpecker and a squeaky bicycle.", DiscoveryChoice.EXAMINE, DiscoveryAdaptationState.APPLIED),
                QuestDiscovery(1, "A rusty anchor on the wall.", DiscoveryChoice.CONNECT, DiscoveryAdaptationState.APPLIED),
                QuestDiscovery(2, "The minute lives in the turquoise lantern.", null, DiscoveryAdaptationState.KEPT_ORIGINAL),
            ),
        )

        val ending = FirebaseChapterAdapter().conclude(finished)

        Log.i("ChapterAdaptationCheck", "Ending: $ending")
        assertTrue(ending.length in 1..EpilogueParser.MAX_LENGTH)
        assertTrue("The last discovery decides the ending: $ending", ending.contains("lantern", ignoreCase = true))
        assertTrue(
            "Earlier discoveries belong in the ending: $ending",
            listOf("woodpecker", "bicycle", "squeak", "anchor", "rust").any { ending.contains(it, ignoreCase = true) },
        )
    }
}
