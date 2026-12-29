package com.example.sidequest.feature

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.example.sidequest.R
import com.example.sidequest.core.ui.SideQuestTheme
import com.example.sidequest.data.billing.QuotaStatus
import com.example.sidequest.domain.adventure.QuestCity
import com.example.sidequest.feature.generator.AdventureGenerationState
import com.example.sidequest.feature.generator.AdventureSetupScreen
import com.example.sidequest.feature.generator.CitySearchState
import com.example.sidequest.feature.quest.ArtifactPhotoPanel
import com.example.sidequest.feature.quest.PhotoUiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Long Russian words on a narrow phone must move to the next line whole. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "ru-rRU-w360dp-h740dp")
class SmallPhoneTextTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun assertWordsAreWhole(text: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        val lines = (0 until layout.lineCount).map { text.substring(layout.getLineStart(it), layout.getLineEnd(it)) }
        assertTrue("$lines", lines.dropLast(1).all { it.last().isWhitespace() || it.last() == '-' })
    }

    @Test
    fun photoButtonsNextToEachOther() {
        shadowOf(RuntimeEnvironment.getApplication().packageManager)
            .setSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_ANY, true)
        compose.setContent {
            SideQuestTheme {
                // The margins of the chapter screen.
                Box(Modifier.padding(horizontal = 24.dp)) {
                    ArtifactPhotoPanel(
                        questId = "quest", chapterIndex = 0, artifact = null, photoState = PhotoUiState(), saving = false,
                        onPhotoSelected = { _, _, _ -> }, onAnalyzePhoto = { _, _, _ -> }, onRemovePhoto = { _, _, _ -> },
                        onUseDescription = {},
                    )
                }
            }
        }
        assertWordsAreWhole(compose.activity.getString(R.string.take_photo))
        assertWordsAreWhole(compose.activity.getString(R.string.choose_photo))
    }

    @Test
    fun theChosenCityInTheLargestText() {
        RuntimeEnvironment.setFontScale(2f)
        val city = QuestCity("warsaw", "Варшава", "Мазовецкое воеводство", "Польша", 52.23, 21.0, "")
        compose.setContent {
            SideQuestTheme {
                AdventureSetupScreen(
                    state = AdventureGenerationState.Idle, onGenerate = {}, onCancelGeneration = {}, onBack = {},
                    citySearchState = CitySearchState.Idle, selectedCity = city, onSearchCity = {}, onSelectCity = {},
                    onCityQueryChanged = {}, onUseLocation = {}, onLocationDenied = {},
                    quota = QuotaStatus(premium = false, remaining = 3, limit = 3, nextResetAtMillis = null, gift = true), onOpenPremium = {},
                )
            }
        }
        assertWordsAreWhole(city.displayName)
        assertWordsAreWhole(compose.activity.getString(R.string.change_city))
    }
}
