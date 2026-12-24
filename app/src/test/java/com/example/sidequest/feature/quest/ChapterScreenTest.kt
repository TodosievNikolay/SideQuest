package com.example.sidequest.feature.quest

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
                QuestPlace("way:$it", "Park $it", "Park", 52.2, 21.0, "https://www.openstreetmap.org/way/$it"),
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
            text(R.string.complete_mission), text(R.string.open_whole_route), text(R.string.mapped_places_note),
        )
        compose.onNodeWithText(text(R.string.story_so_far)).assertDoesNotExist()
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
