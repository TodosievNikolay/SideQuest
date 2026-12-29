package com.example.sidequest.feature.generator

import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.sidequest.R
import com.example.sidequest.core.ui.SideQuestTheme
import com.example.sidequest.data.billing.QuotaStatus
import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureChapter
import java.text.DateFormat
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AdventurePreviewScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val adventure = Adventure(
        id = "test", title = "The Quiet Signal", introduction = "Find who sends it.",
        estimatedDurationMinutes = 60, estimatedCostPln = 0,
        chapters = List(3) { AdventureChapter("Chapter $it", "Look around $it.", "You found a sign $it") },
    )
    private val opensAt = 1_800_000_000_000L
    private val opens = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(opensAt))
    private var quota by mutableStateOf(QuotaStatus(premium = false, remaining = 2, limit = 3, nextResetAtMillis = null, gift = true))
    private var premiumOpened = 0

    private fun text(@StringRes id: Int, vararg values: Any) = compose.onNodeWithText(compose.activity.getString(id, *values))

    private fun show(quota: QuotaStatus) {
        this.quota = quota
        compose.waitForIdle()
    }

    @Test
    fun anotherAdventureSaysWhatItCostsOrWhenItOpens() {
        compose.setContent {
            SideQuestTheme {
                AdventurePreviewScreen(
                    adventure = adventure, onBack = {}, onStartQuest = {}, startingQuest = false, startFailed = false,
                    quota = quota, onGenerateAnother = {}, regenerating = null, regenerationError = null,
                    onCancelRegeneration = {}, onOpenPremium = { premiumOpened++ },
                )
            }
        }
        text(R.string.generate_another).assertExists()
        text(R.string.generate_another_gift_note, 2, 3).assertExists()

        show(QuotaStatus(premium = false, remaining = 1, limit = 1, nextResetAtMillis = null))
        text(R.string.generate_another).assertExists()
        text(R.string.generate_another_weekly_note).assertExists()

        show(QuotaStatus(premium = false, remaining = 0, limit = 1, nextResetAtMillis = opensAt))
        text(R.string.generate_another).assertDoesNotExist()
        text(R.string.generate_another_later, opens).assertExists()
        text(R.string.premium_get).performScrollTo().performClick()
        assertEquals(1, premiumOpened)

        show(QuotaStatus(premium = true, remaining = 0, limit = 5, nextResetAtMillis = opensAt))
        text(R.string.quota_premium_exhausted, opens).assertExists()
        text(R.string.premium_get).assertDoesNotExist()
    }
}
