package com.example.sidequest.feature.quest

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.example.sidequest.R
import com.example.sidequest.core.ui.SideQuestTheme
import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureChapter
import com.example.sidequest.domain.adventure.DiscoveryAdaptationState
import com.example.sidequest.domain.adventure.DiscoveryChoice
import com.example.sidequest.domain.adventure.PlayerProgress
import com.example.sidequest.domain.adventure.QuestDiscovery
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.QuestProgress
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ChapterScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val adventure = Adventure(
        id = "quest", title = "The Bell", introduction = "Find the bell.", estimatedDurationMinutes = 45, estimatedCostPln = 0,
        chapters = (1..3).map {
            AdventureChapter(
                "Chapter $it", "Task $it", "Result $it", "Reason $it",
                QuestPlace("way:$it", "Park $it", "Park", 52.2 + it * 0.01, 21.0, "https://www.openstreetmap.org/way/$it"),
            )
        },
    )

    private fun show(completed: Int) = compose.setContent {
        val quest = QuestProgress(
            adventure, completed,
            List(completed) { QuestDiscovery(it, "Note ${it + 1}", DiscoveryChoice.EXAMINE, DiscoveryAdaptationState.APPLIED) },
        )
        SideQuestTheme {
            QuestScreen(
                questState = QuestLoadState.Ready(quest, PlayerProgress.fromCompletedChapters(completed.toLong())),
                saving = false, saveFailed = false, adaptationState = QuestAdaptationState.IDLE,
                placeChangeState = PlaceChangeState.IDLE, epilogueStatus = EpilogueStatus.IDLE, rewards = null,
                photoState = PhotoUiState(), narrationState = NarrationState(), onToggleNarration = { _, _ -> }, onStopNarration = {},
                onCompleteMission = { _, _, _, _ -> }, onAdaptStory = { _, _ -> }, onKeepOriginalChapter = { _, _ -> },
                onChangePlace = { _, _ -> }, onWriteEpilogue = {}, onPhotoSelected = { _, _, _ -> },
                onAnalyzePhoto = { _, _, _ -> }, onRemovePhoto = { _, _, _ -> },
                onAbandonQuest = { _, _ -> }, onRetryLoading = {}, onBack = {},
            )
        }
    }

    private fun assertOrder(vararg texts: String) {
        val tops = texts.map { it to compose.onNodeWithText(it).getUnclippedBoundsInRoot().top }
        assertEquals(tops.sortedBy { it.second }.map { it.first }, texts.toList())
    }

    private fun text(id: Int) = compose.activity.getString(id)

    @Test
    fun theFirstChapterOpensWithTheIntroductionAndAsksForTheNoteRightAfterTheTask() {
        show(completed = 0)
        assertOrder(
            "Find the bell.", "Task 1", text(R.string.your_discovery), text(R.string.artifact_photo),
            text(R.string.complete_mission), text(R.string.route_title), text(R.string.open_whole_route),
            text(R.string.mapped_places_note),
        )
        compose.onNodeWithText(text(R.string.story_so_far)).assertDoesNotExist()
    }

    @Test
    fun theTruthAboutThePlaceStaysApartFromTheStory() {
        val article = "https://en.wikipedia.org/wiki/Park"
        var place by mutableStateOf(requireNotNull(adventure.chapters.first().place))
        compose.setContent { SideQuestTheme { QuestChapterCard("Chapter 1 of 3", adventure.chapters.first().copy(place = place)) } }
        compose.onNodeWithText(text(R.string.about_place)).assertDoesNotExist()

        place = place.copy(fact = "The park opened in 1902.")
        assertOrder("Task 1", "Result 1", text(R.string.about_place), "The park opened in 1902.", text(R.string.about_place_map))
        compose.onNodeWithText(text(R.string.about_place_read)).assertDoesNotExist()

        place = place.copy(factUrl = article)
        assertOrder("The park opened in 1902.", text(R.string.about_place_article), text(R.string.about_place_read))
    }

    @Test
    fun theRouteTellsWhatIsDoneAndWhereToGoNow() {
        show(completed = 1)
        listOf("1, done", "2, you are heading here", "3").forEach { compose.onNodeWithContentDescription(it).assertExists() }
        // Park 2 lies 1.1 km north of Park 1.
        compose.onNodeWithText("From the last stop go north: at least 1.1 km, about 22 min").assertExists()
        compose.onNodeWithText("At least 2.2 km, about 44 min on foot").assertExists()
        compose.onNodeWithText(text(R.string.open_whole_route)).assertExists()
    }

    @Test
    fun theLastStopHasNoRouteLeftToOpen() {
        show(completed = 2)
        compose.onNodeWithContentDescription("3, you are heading here").assertExists()
        compose.onNodeWithText(text(R.string.open_whole_route)).assertDoesNotExist()
    }

    @Test
    fun onePlaceForAllChaptersNeedsNoRoute() {
        val place = adventure.chapters.first().place
        compose.setContent { SideQuestTheme { RouteCard(adventure.chapters.map { it.copy(place = place) }) } }
        compose.onNodeWithText(text(R.string.route_title)).assertDoesNotExist()
    }

    @Test
    fun laterChaptersKeepTheStorySoFarBelowTheButton() {
        show(completed = 2)
        assertOrder(
            "The Bell", "Task 3", text(R.string.your_discovery), text(R.string.complete_mission),
            text(R.string.story_so_far), "Find the bell.", "Note 2", "Note 1", text(R.string.mapped_places_note),
        )
    }
}
