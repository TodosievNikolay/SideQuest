package com.example.sidequest.feature.quest

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.sidequest.R
import com.example.sidequest.core.ui.SideQuestTheme
import com.example.sidequest.domain.adventure.Achievement
import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureChapter
import com.example.sidequest.domain.adventure.AdventureRewards
import com.example.sidequest.domain.adventure.PlayerProgress
import com.example.sidequest.domain.adventure.QuestProgress
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EndingTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var quest by mutableStateOf(
        QuestProgress(
            adventure = Adventure(
                id = "quest", title = "The Bell", introduction = "Find the bell.",
                estimatedDurationMinutes = 45, estimatedCostPln = 0,
                chapters = (1..3).map { AdventureChapter("Chapter $it", "Task $it", "Result $it", "Reason $it") },
            ),
            completedChapters = 3,
        ),
    )
    private var status by mutableStateOf(EpilogueStatus.IDLE)
    private var rewards by mutableStateOf<AdventureRewards?>(null)
    private val requested = mutableListOf<String>()
    private var placesOpened = 0
    private val narrated = mutableListOf<Int>()

    private fun text(id: Int, vararg args: Any) = compose.activity.getString(id, *args)
    private fun node(id: Int, vararg args: Any) = compose.onNodeWithText(text(id, *args))

    private fun show() = compose.setContent {
        SideQuestTheme {
            QuestScreen(
                questState = QuestLoadState.Ready(quest, PlayerProgress.fromCompletedChapters(3)),
                saving = false, saveFailed = false, adaptationState = QuestAdaptationState.IDLE,
                placeChangeState = PlaceChangeState.IDLE, epilogueStatus = status, rewards = rewards,
                photoState = PhotoUiState(), narrationState = NarrationState(),
                onToggleNarration = { _, index -> narrated += index }, onStopNarration = {},
                onCompleteMission = { _, _, _, _ -> }, onAdaptStory = { _, _ -> }, onKeepOriginalChapter = { _, _ -> },
                onChangePlace = { _, _ -> }, onWriteEpilogue = { requested += it },
                onPhotoSelected = { _, _, _ -> }, onAnalyzePhoto = { _, _, _ -> }, onRemovePhoto = { _, _, _ -> },
                onAbandonQuest = { _, _ -> }, onRetryLoading = {}, onBack = {}, onOpenPlaces = { placesOpened++ },
            )
        }
    }

    @Test
    fun anEndingCanBeRequestedRetriedAndRead() {
        show()
        node(R.string.ending_write).performScrollTo().performClick()
        assertEquals(listOf("quest"), requested)

        status = EpilogueStatus.WRITING
        compose.waitForIdle()
        node(R.string.ending_writing).assertExists()
        node(R.string.ending_write).assertDoesNotExist()

        status = EpilogueStatus.FAILED
        compose.waitForIdle()
        node(R.string.ending_failed).assertExists()
        node(R.string.retry_generation).performScrollTo().performClick()
        assertEquals(listOf("quest", "quest"), requested)

        quest = quest.copy(epilogue = "The bell rings once more.")
        status = EpilogueStatus.IDLE
        compose.waitForIdle()
        compose.onNodeWithText("The bell rings once more.").assertExists()
        node(R.string.retry_generation).assertDoesNotExist()
        node(R.string.report_ai_text).assertExists()
        node(R.string.ending_read_aloud).performScrollTo().performClick()
        assertEquals(listOf(3), narrated)
    }

    @Test
    fun newLevelAndAchievementsAreAnnounced() {
        rewards = AdventureRewards(5, listOf(Achievement.THREE_QUESTS))
        show()
        node(R.string.reward_new_level, 5L).assertExists()
        node(R.string.reward_achievement, text(R.string.achievement_three_quests)).assertExists()
        // Nothing to look at when every stop was a familiar one.
        node(R.string.places_open).assertDoesNotExist()
    }

    @Test
    fun newPlacesLeadToTheCollection() {
        rewards = AdventureRewards(null, emptyList(), newPlaces = 2)
        show()
        node(R.string.reward_new_places, 2).assertExists()
        node(R.string.places_open).performScrollTo().performClick()
        assertEquals(1, placesOpened)
    }

    @Test
    fun anAdventureEndedEarlyHasNoEnding() {
        quest = quest.copy(completedChapters = 1, abandonedAtEpochMillis = 1L)
        show()
        node(R.string.quest_ended).assertExists()
        node(R.string.ending_title).assertDoesNotExist()
    }

    @Test
    fun saysWhatIsMissingBeforeAMissionCanBeCompleted() {
        quest = quest.copy(completedChapters = 0)
        show()
        node(R.string.complete_mission).assertIsNotEnabled()
        node(R.string.complete_needs_note_and_direction).assertExists()

        node(R.string.your_discovery).performScrollTo().performTextInput("A green door")
        node(R.string.complete_needs_direction).assertExists()

        node(R.string.discovery_choice_examine).performScrollTo().performClick()
        node(R.string.complete_needs_direction).assertDoesNotExist()
        node(R.string.complete_mission).assertIsEnabled()
    }

    @Test
    fun choosingADirectionDoesNotMoveTheChoices() {
        quest = quest.copy(completedChapters = 0)
        show()
        node(R.string.your_discovery).performScrollTo().performTextInput("A green door")
        node(R.string.end_adventure).performScrollTo()
        val before = node(R.string.discovery_choice_connect).getUnclippedBoundsInRoot()

        node(R.string.discovery_choice_connect).performClick()
        compose.waitForIdle()
        node(R.string.complete_needs_direction).assertDoesNotExist()
        assertEquals(before, node(R.string.discovery_choice_connect).getUnclippedBoundsInRoot())
    }

    @Test
    fun theLastMissionNeedsOnlyANote() {
        quest = quest.copy(completedChapters = 2)
        show()
        node(R.string.complete_needs_note).assertExists()
        node(R.string.discovery_final_hint).assertExists()
    }
}
