package com.example.sidequest.feature.quest

import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.IntentCompat
import androidx.core.graphics.createBitmap
import com.example.sidequest.R
import com.example.sidequest.core.ui.SideQuestTheme
import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureChapter
import com.example.sidequest.domain.adventure.AdventureResponseParser
import com.example.sidequest.domain.adventure.DiscoveryAdaptationState
import com.example.sidequest.domain.adventure.EpilogueParser
import com.example.sidequest.domain.adventure.QuestDiscovery
import com.example.sidequest.domain.adventure.QuestProgress
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class AdventurePostcardTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val quest = QuestProgress(
        adventure = Adventure(
            id = "quest", title = "The Bell", introduction = "Find the bell.", estimatedDurationMinutes = 45, estimatedCostPln = 0,
            chapters = (1..3).map { AdventureChapter("Chapter $it", "Task $it", "Result $it", "Reason $it") },
            cityName = "Warsaw, Poland",
        ),
        completedChapters = 3,
        discoveries = listOf(1 to " A worn rose ", 0 to "Three sounds")
            .map { (chapter, text) -> QuestDiscovery(chapter, text, null, DiscoveryAdaptationState.APPLIED) },
        epilogue = "The bell rings twice.",
    )

    @Test
    fun showsTheEndingOrThePlayersNotesInOrder() {
        assertEquals("The bell rings twice.", postcardText(quest))
        assertEquals("“Three sounds”\n“A worn rose”", postcardText(quest.copy(epilogue = null)))
        assertEquals("Find the bell.", postcardText(quest.copy(epilogue = null, discoveries = emptyList())))
    }

    @Test
    fun theLongestEndingFitsUnderTheLongestTitleAndAPhoto() {
        // Wide Cyrillic words: the worst case for both languages of the app.
        fun words(length: Int) = "Щедрый волшебник ".repeat(length / 17 + 1).take(length)
        val space = AdventurePostcard.textSpace(
            quest.copy(adventure = quest.adventure.copy(title = words(AdventureResponseParser.MAX_TITLE_LENGTH))), hasPhoto = true,
        )
        val body = AdventurePostcard.body(words(EpilogueParser.MAX_LENGTH), space)
        assertTrue("${body.height} of $space", body.height <= space)
        assertEquals(0, body.getEllipsisCount(body.lineCount - 1))

        val notes = AdventurePostcard.body(words(3 * QuestDiscovery.MAX_TEXT_LENGTH), space)
        assertTrue("${notes.height} of $space", notes.height <= space)
    }

    @Test
    fun aPhotoTakesThePlaceOfTheDrawing() {
        val red = createBitmap(300, 400).apply { eraseColor(Color.RED) }
        val withPhoto = AdventurePostcard.draw(compose.activity, quest, red)
        val withoutPhoto = AdventurePostcard.draw(compose.activity, quest, null)
        // With so little text, a square is enough; a photo makes use of the free space.
        assertEquals(1_080 to 1_080, withoutPhoto.width to withoutPhoto.height)
        assertTrue("${withPhoto.height}", withPhoto.height in withoutPhoto.height..AdventurePostcard.MAX_HEIGHT)
        assertEquals(Color.RED, withPhoto.getPixel(540, 200))
        assertNotEquals(Color.RED, withoutPhoto.getPixel(540, 200))
    }

    @Test
    fun cropsTheMiddleOfAPhotoWithoutStretchingIt() {
        assertEquals(Rect(0, 350, 1000, 850), AdventurePostcard.centerCrop(1000, 1200, 1080, 540))
        assertEquals(Rect(600, 0, 1400, 400), AdventurePostcard.centerCrop(2000, 400, 1080, 540))
        assertEquals(Rect(0, 0, 1, 1), AdventurePostcard.centerCrop(1, 1, 1080, 540))
    }

    private fun node(id: Int) = compose.onNodeWithText(compose.activity.getString(id))

    // FileProvider can't work on a Windows computer, so the address itself is checked on a device.
    @Test
    fun onlyTheLastSharedPictureIsKept() = runBlocking {
        val picture = AdventurePostcard.draw(compose.activity, quest, null)
        val first = AdventurePostcard.write(compose.activity, picture)
        val second = AdventurePostcard.write(compose.activity, picture)
        assertFalse(first.exists())
        assertEquals(picture.height, second.readBytes().let { BitmapFactory.decodeByteArray(it, 0, it.size) }.height)

        AdventurePostcard.discard(compose.activity)
        assertFalse(second.exists())
    }

    @Test
    fun theChosenAppMayReadThePicture() {
        val uri = Uri.parse("content://photos/shared/1.jpg")
        val sent = pictureToSend(uri, "The Bell")
        assertEquals("image/jpeg", sent.type)
        assertEquals(uri, IntentCompat.getParcelableExtra(sent, Intent.EXTRA_STREAM, Uri::class.java))
        assertEquals(uri, sent.clipData?.getItemAt(0)?.uri)
        assertTrue(sent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun theAdventureCanStillBeSentAsText() {
        var open = true
        compose.setContent { SideQuestTheme { ShareAdventureDialog(quest, onDismiss = { open = false }) } }
        val preview = hasContentDescription(compose.activity.getString(R.string.share_picture_description, "The Bell"))
        compose.waitUntil(10_000) { compose.onAllNodes(preview).fetchSemanticsNodes().isNotEmpty() }
        node(R.string.share_picture).assertIsEnabled()
        node(R.string.share_text).performClick()

        val chooser = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val sent = requireNotNull(IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java))
        assertFalse(open)
        assertEquals("text/plain", sent.type)
        assertTrue(sent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().contains("“A worn rose”"))
        assertFalse(sent.hasExtra(Intent.EXTRA_STREAM))
    }
}
