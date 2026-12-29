package com.example.sidequest.feature.generator

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.sidequest.R
import com.example.sidequest.core.ui.SideQuestTheme
import com.example.sidequest.data.billing.QuotaStatus
import com.example.sidequest.domain.adventure.AdventureRequest
import com.example.sidequest.domain.adventure.QuestCity
import java.text.DateFormat
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AdventureSetupScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val warsaw = QuestCity("warsaw", "Warsaw", "", "Poland", 52.23, 21.0, "")
    private val gdansk = QuestCity("gdansk", "Gdańsk", "", "Poland", 54.35, 18.65, "")
    private var selected by mutableStateOf<QuestCity?>(null)
    private var search by mutableStateOf<CitySearchState>(CitySearchState.Idle)
    private var state by mutableStateOf<AdventureGenerationState>(AdventureGenerationState.Idle)
    private val requests = mutableListOf<AdventureRequest>()
    private val searches = mutableListOf<String>()

    private fun node(id: Int) = compose.onNodeWithText(compose.activity.getString(id))

    private var quota by mutableStateOf(QuotaStatus(premium = false, remaining = 3, limit = 3, nextResetAtMillis = null, gift = true))
    private var premiumOpened = 0

    private fun show() = compose.setContent {
        SideQuestTheme {
            AdventureSetupScreen(
                state = state, onGenerate = { requests += it },
                onCancelGeneration = { state = AdventureGenerationState.Idle }, onBack = {},
                citySearchState = search, selectedCity = selected,
                onSearchCity = { searches += it; search = CitySearchState.Found(listOf(gdansk), isPartial = false) },
                onSelectCity = { selected = it }, onCityQueryChanged = { selected = null; search = CitySearchState.Idle },
                onUseLocation = {}, onLocationDenied = {},
                quota = quota, onOpenPremium = { premiumOpened++ },
            )
        }
    }

    @Test
    fun withoutACityTheGreyButtonSaysWhatIsMissing() {
        show()
        node(R.string.find_city).assertExists()
        node(R.string.generate_adventure).assertIsNotEnabled()
        node(R.string.generate_needs_city).assertExists()

        selected = warsaw
        compose.waitForIdle()
        node(R.string.generate_needs_city).assertDoesNotExist()
        node(R.string.generate_adventure).assertIsEnabled()
    }

    @Test
    fun theFreePlanSaysWhatIsLeftAndWhenTheNextAdventureOpens() {
        selected = warsaw
        show()
        compose.onNodeWithText(compose.activity.getString(R.string.quota_gift_remaining, 3, 3)).assertExists()
        node(R.string.generate_adventure).assertIsEnabled()

        quota = QuotaStatus(premium = false, remaining = 1, limit = 1, nextResetAtMillis = null)
        compose.waitForIdle()
        node(R.string.quota_weekly_ready).assertExists()
        node(R.string.generate_adventure).assertIsEnabled()

        val opensAt = 1_800_000_000_000L
        quota = QuotaStatus(premium = false, remaining = 0, limit = 1, nextResetAtMillis = opensAt)
        compose.waitForIdle()
        val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(opensAt))
        compose.onNodeWithText(compose.activity.getString(R.string.quota_free_exhausted_until, date)).assertExists()
        node(R.string.generate_adventure).assertIsNotEnabled()
        node(R.string.premium_get).performScrollTo().performClick()
        assertEquals(1, premiumOpened)
    }

    @Test
    fun aKnownCityNeedsNoSearchUntilThePlayerChangesIt() {
        selected = warsaw
        show()
        compose.onNodeWithText("Warsaw, Poland").assertExists()
        node(R.string.find_city).assertDoesNotExist()

        node(R.string.change_city).performClick()
        // Typed at the cursor, the way a player does it.
        node(R.string.city).assertIsFocused().performTextInput("Gdansk")
        compose.onNode(hasSetTextAction() and hasText("Gdansk")).assertIsFocused()
        node(R.string.find_city).performClick()
        compose.onNodeWithText("Gdańsk, Poland").performScrollTo().performClick()

        node(R.string.find_city).assertDoesNotExist()
        node(R.string.generate_adventure).performScrollTo().performClick()
        assertEquals(listOf("Gdansk"), searches)
        assertEquals(listOf(gdansk), requests.map { it.city })
    }

    @Test
    fun theWaitSaysWhatIsGoingOnAndCanBeCancelled() {
        selected = warsaw
        show()
        compose.mainClock.autoAdvance = false
        fun wait(millis: Long) {
            Snapshot.sendApplyNotifications()
            compose.mainClock.advanceTimeBy(millis)
        }
        state = AdventureGenerationState.Loading()
        wait(500)
        node(R.string.generation_places).assertExists()
        node(R.string.generate_adventure).assertDoesNotExist()

        state = AdventureGenerationState.Loading(GenerationStage.STORY)
        wait(9_000)
        node(R.string.generation_story).assertExists()
        wait(2_000)
        node(R.string.generation_slow).assertExists()

        node(R.string.generation_cancel).performClick()
        wait(500)
        node(R.string.generation_cancel).assertDoesNotExist()
        node(R.string.generate_adventure).assertIsEnabled()
    }

    @Test
    fun theOldCityStaysChosenUntilAnotherNameIsTyped() {
        selected = warsaw
        show()
        node(R.string.change_city).performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.selected_city, "Warsaw, Poland")).assertExists()
        node(R.string.generate_adventure).performScrollTo().performClick()
        assertEquals(listOf(warsaw), requests.map { it.city })
    }
}
