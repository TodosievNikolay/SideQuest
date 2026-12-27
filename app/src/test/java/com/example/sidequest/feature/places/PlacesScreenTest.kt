package com.example.sidequest.feature.places

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.sidequest.R
import com.example.sidequest.core.ui.SideQuestTheme
import com.example.sidequest.data.photo.PlacePhotoStore
import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureChapter
import com.example.sidequest.domain.adventure.DiscoveryAdaptationState
import com.example.sidequest.domain.adventure.DiscoveryChoice
import com.example.sidequest.domain.adventure.ExplorerProfile
import com.example.sidequest.domain.adventure.PlacePhoto
import com.example.sidequest.domain.adventure.PlayerProgress
import com.example.sidequest.domain.adventure.QuestDiscovery
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.QuestProgress
import com.example.sidequest.domain.adventure.visitedPlaces
import com.example.sidequest.domain.adventure.withPhoto
import com.example.sidequest.feature.home.HomeScreen
import com.example.sidequest.feature.quest.QuestJournalState
import com.example.sidequest.feature.quest.QuestLoadState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp")
class PlacesScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val owl = place("Owl", "Artwork").copy(fact = "Painted in 2017.")
    private val opened = mutableListOf<String>()
    private var backs = 0
    private var journal: QuestJournalState by mutableStateOf(
        ready(
            quest("first", 1_700_000_000_000, owl, place("Old Park", "Park"), place("Square", "Square")),
            quest("second", 1_800_000_000_000, place("Pier", "Pier"), owl, place("Dunes", "Beach"), city = "Sopot, Poland"),
        ),
    )

    private fun show() = compose.setContent {
        SideQuestTheme {
            PlacesScreen(journal, onOpenQuest = { opened += it }, onBack = { backs++ }, onRetryLoading = {})
        }
    }

    private fun text(id: Int, vararg args: Any) = compose.activity.getString(id, *args)
    private fun quantity(id: Int, count: Int) = compose.activity.resources.getQuantityString(id, count, count)

    @Test
    fun placesAreListedByCityAndOneOpensWithEverythingKnownAboutIt() {
        show()
        compose.onNodeWithText("${quantity(R.plurals.places_count, 5)} · ${quantity(R.plurals.cities_count, 2)}").assertExists()
        compose.onNodeWithText("Sopot").assertExists()
        compose.onNodeWithText(quantity(R.plurals.visits_count, 2)).assertExists()

        compose.onNodeWithText("Owl").performClick()
        compose.onNodeWithText("Painted in 2017.").assertExists()
        compose.onNodeWithText("Sopot, Poland · ${text(R.string.place_kind_artwork)}").assertExists()
        compose.onNodeWithText("Note 2 of second").assertExists()
        compose.onNodeWithText("Note 1 of first").assertExists()
        compose.onNodeWithText("Note 1 of second").assertDoesNotExist()

        // The latest visit comes first, and each one leads to its adventure.
        compose.onAllNodesWithText(text(R.string.journal_open_adventure))[1].performScrollTo().performClick()
        assertEquals(listOf("first"), opened)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Pier").assertExists()
        assertEquals(0, backs)
        compose.onNodeWithText(text(R.string.back_to_home)).performClick()
        assertEquals(1, backs)
    }

    @Test
    fun aDeletedAdventureTakesItsPlacesAlong() {
        show()
        compose.onNodeWithText("Pier").performClick()
        compose.onNodeWithText(text(R.string.places_visits)).assertExists()
        journal = ready()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.places_empty)).assertExists()
    }

    @Test
    fun thePictureInTheListLeadsToTheNameOfItsAuthor() {
        val photo = PlacePhoto("https://thumb.wikimedia.org/owl.jpg", "https://commons.wikimedia.org/wiki/File:Owl.jpg", "Jan, CC BY 4.0")
        PlacePhotoStore(compose.activity).fileOf(photo).apply { parentFile?.mkdirs() }.outputStream()
            .use { Bitmap.createBitmap(30, 20, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        journal = ready(quest("first", 1, owl.withPhoto(photo), owl.withPhoto(photo), owl.withPhoto(photo)))
        show()
        compose.onNodeWithText("Owl").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithContentDescription(text(R.string.place_photo_description, "Owl")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.place_photo_credit, "Jan, CC BY 4.0")).assertExists()
    }

    @Test
    fun largeTextGetsOneWideCardInARow() {
        RuntimeEnvironment.setFontScale(2f)
        show()
        listOf("Pier", "Dunes", "Old Park").forEach {
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(it))
            compose.onNodeWithText(it).assertIsDisplayed()
        }
    }

    @Test
    fun homeShowsTheCollectionOnceThereIsOne() {
        var cities by mutableStateOf((journal as QuestJournalState.Ready).places)
        var taps = 0
        compose.setContent {
            SideQuestTheme {
                HomeScreen(
                    onStartAdventure = {}, onContinueAdventure = {},
                    questState = QuestLoadState.Ready(null, PlayerProgress(0)), onOpenJournal = {}, onOpenProfile = {},
                    onRetryLoading = {}, places = cities, onOpenPlaces = { taps++ },
                )
            }
        }
        compose.onNodeWithText(text(R.string.places_title)).performScrollTo().performClick()
        assertEquals(1, taps)
        cities = emptyList()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.places_title)).assertDoesNotExist()
    }

    private fun ready(vararg quests: QuestProgress) =
        QuestJournalState.Ready(quests.toList(), ExplorerProfile.fromQuests(quests.toList()), quests.toList().visitedPlaces())

    private fun place(name: String, category: String) =
        QuestPlace("node:$name", name, category, 54.0, 18.0, "https://www.openstreetmap.org/")

    private fun quest(id: String, at: Long, vararg stops: QuestPlace, city: String = "Gdańsk, Poland") = QuestProgress(
        adventure = Adventure(
            id, "Adventure $id", "Intro", 30, 0, stops.map { AdventureChapter("Chapter", "Mission", "Done", place = it) }, city,
        ),
        completedChapters = 3,
        discoveries = List(3) {
            QuestDiscovery(it, "Note ${it + 1} of $id", DiscoveryChoice.EXAMINE, DiscoveryAdaptationState.APPLIED)
        },
        completedAtEpochMillis = at,
    )
}
