package com.example.sidequest.feature.quest

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.sidequest.R
import com.example.sidequest.core.ui.SideQuestTheme
import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureChapter
import com.example.sidequest.domain.adventure.PlaceNote
import com.example.sidequest.domain.adventure.PlayerProgress
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.QuestProgress
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlaceChangeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var state by mutableStateOf(PlaceChangeState.IDLE)
    private val changes = mutableListOf<Pair<String, Int>>()

    private fun node(id: Int) = compose.onNodeWithText(compose.activity.getString(id))

    private fun show(category: String = "Square", name: String = "Senate Square", earlierNote: PlaceNote? = null) {
        val place = QuestPlace("way:1", name, category, 55.75, 37.62, "https://www.openstreetmap.org/way/1")
        val quest = QuestProgress(
            adventure = Adventure(
                id = "quest", title = "The Bell", introduction = "Find the bell.",
                estimatedDurationMinutes = 45, estimatedCostPln = 0,
                chapters = (1..3).map { AdventureChapter("Chapter $it", "Task $it", "Result $it", "Reason $it", place) },
            ),
            completedChapters = 0,
        )
        compose.setContent {
            SideQuestTheme {
                QuestScreen(
                    questState = QuestLoadState.Ready(quest, PlayerProgress.fromCompletedChapters(0)),
                    saving = false, saveFailed = false, adaptationState = QuestAdaptationState.IDLE,
                    placeChangeState = state, epilogueStatus = EpilogueStatus.IDLE, rewards = null, photoState = PhotoUiState(), narrationState = NarrationState(),
                    onToggleNarration = { _, _ -> }, onStopNarration = {}, onCompleteMission = { _, _, _, _ -> },
                    onAdaptStory = { _, _ -> }, onKeepOriginalChapter = { _, _ -> },
                    onChangePlace = { id, completed -> changes += id to completed }, onWriteEpilogue = {},
                    onPhotoSelected = { _, _, _ -> }, onAnalyzePhoto = { _, _, _ -> }, onRemovePhoto = { _, _, _ -> },
                    onAbandonQuest = { _, _ -> }, onRetryLoading = {}, onBack = {}, onOpenPlaces = {},
                    earlierNote = earlierNote,
                )
            }
        }
    }

    @Test
    fun asksBeforeSwappingTheStop() {
        show()
        node(R.string.change_place).performScrollTo().performClick()
        node(R.string.change_place_cancel).performClick()
        assertEquals(emptyList<Pair<String, Int>>(), changes)

        node(R.string.change_place).performClick()
        node(R.string.change_place_confirm).performClick()
        assertEquals(listOf("quest" to 0), changes)
    }

    @Test
    fun theOldTaskCannotBeUsedWhileANewStopIsOnItsWay() {
        show()
        state = PlaceChangeState.CHANGING
        compose.waitForIdle()

        node(R.string.change_place_working).assertExists()
        node(R.string.change_place).assertDoesNotExist()
        node(R.string.narration_play).assertIsNotEnabled()
        node(R.string.complete_mission).assertIsNotEnabled()
    }

    @Test
    fun saysWhatToDoWhenNoOtherStopWasFound() {
        show()
        state = PlaceChangeState.NONE_NEARBY
        compose.waitForIdle()
        node(R.string.change_place_none).assertExists()

        state = PlaceChangeState.FAILED
        compose.waitForIdle()
        node(R.string.change_place_failed).assertExists()
        node(R.string.change_place).assertExists()
    }

    @Test
    fun aSightSaysWhatToLookFor() {
        show(category = QuestPlace.ARTWORK_CATEGORY, name = "Cat with a Tablet")
        node(R.string.place_kind_artwork).assertExists()
        node(R.string.change_place).assertExists()
    }

    @Test
    fun aNameThatAlreadySaysTheKindIsNotRepeated() {
        show(category = QuestPlace.FOUNTAIN_CATEGORY, name = "Lion fountain")
        node(R.string.place_kind_fountain).assertDoesNotExist()
        compose.onNodeWithText("Lion fountain").assertExists()
    }

    @Test
    fun aFamiliarPlaceBringsBackTheOldNote() {
        show(earlierNote = PlaceNote("The Paper Moon", "A clock without hands"))
        compose.onNodeWithText(compose.activity.getString(R.string.familiar_place, "The Paper Moon")).assertExists()
        compose.onNodeWithText(compose.activity.getString(R.string.familiar_place_note, "A clock without hands")).assertExists()
    }

    @Test
    fun aVillageWithoutMappedPlacesHasNothingToSwap() {
        show(category = QuestPlace.SETTLEMENT_AREA_CATEGORY)
        node(R.string.change_place).assertDoesNotExist()
    }
}
