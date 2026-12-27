package com.example.sidequest.data.ai

import com.example.sidequest.data.places.PlaceFacts
import com.example.sidequest.data.places.PlacePhotoFinder
import com.example.sidequest.domain.adventure.PlacePhoto
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.photo
import java.io.IOException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlaceFactsTellerTest {
    private val owl = QuestPlace("node:1", "Сова", "Artwork", 46.48, 30.72, "https://www.openstreetmap.org/node/1")
    private val gate = QuestPlace("way:2", "Brama Rzeźnicza", "City gate", 50.05, 19.93, "https://www.openstreetmap.org/way/2")
    private val facts = mapOf(
        owl.id to PlaceFacts(mapOf("kind" to "mural", "made or opened in" to "2017")),
        gate.id to PlaceFacts(mapOf(PlaceFacts.ARTICLE to "Brama z XIII wieku, 1 200 m od rynku."), "https://pl.wikipedia.org/wiki/Brama"),
    )

    private fun tell(model: QuickModel, language: String = "Russian") = runBlocking {
        PlaceFactsTeller(model).whileWriting(listOf(owl, gate), facts, language) { "story" }
    }

    @Test
    fun theFactsStandBesideTheirPlaces() {
        val prompts = mutableListOf<String>()
        val (story, stops) = tell({ _, _, prompt ->
            prompts += prompt
            """{"places":[{"number":2,"text":"Ворота построены в 13 веке, в 1200 метрах от рынка."},{"number":1,"text":"Этот мурал появился в 2017 году."}]}"""
        })
        assertEquals("story", story)
        assertEquals(listOf("Этот мурал появился в 2017 году.", "Ворота построены в 13 веке, в 1200 метрах от рынка."), stops.map { it.fact })
        assertEquals(listOf(null, "https://pl.wikipedia.org/wiki/Brama"), stops.map { it.factUrl })
        assertTrue("mural" in prompts.single() && "XIII" in prompts.single())
    }

    @Test
    fun thePhotoStandsBesideItsPlaceAndNeverHoldsTheStoryUp() {
        val photo = PlacePhoto("https://thumb.wikimedia.org/a.jpg", "https://commons.wikimedia.org/wiki/File:A.jpg", "Jan, CC0")
        val pictured = facts + (gate.id to facts.getValue(gate.id).copy(photoFile = "A.jpg"))
        fun stops(finder: PlacePhotoFinder) = runBlocking {
            PlaceFactsTeller({ _, _, _ -> """{"places":[]}""" }, finder).whileWriting(listOf(owl, gate), pictured, "Russian") { "story" }.second
        }
        val found = PlacePhotoFinder { _, _ ->
            """{"query":{"pages":[{"title":"File:A.jpg","imageinfo":[{"mime":"image/jpeg","thumburl":"${photo.url}","descriptionurl":"${photo.page}",
                "extmetadata":{"Artist":{"value":"Jan"},"LicenseShortName":{"value":"CC0"}}}]}]}}"""
        }
        assertEquals(listOf(null, photo), stops(found).map { it.photo })
        assertEquals(listOf(null, null), stops(PlacePhotoFinder { _, _ -> awaitCancellation() }).map { it.photo })
    }

    @Test
    fun aWrongYearOrLanguageIsNotShown() {
        fun supported(text: String, language: String = "Russian") = PlaceFactsTeller.isSupported(text, owl, facts.getValue(owl.id), language)
        assertTrue(supported("Этот мурал нарисовали в 2017 году."))
        assertFalse(supported("Этот мурал нарисовали в 2018 году."))
        assertFalse(supported("This mural was painted in 2017."))
        assertFalse(supported("Цей мурал з'явився у 2017 році на стіні."))
        // Every letter of these words is Russian too.
        assertFalse(supported("Этот мурал украшает стену: площа рядом открыта в 2017 году."))
        assertFalse(supported("Мурал рядом: пам’ятник 2017 года."))
        assertTrue(supported("Мурал у церкви на площади нарисовали в 2017 году, когда был праздник."))
        assertTrue(supported("This mural was painted in 2017.", "English"))
        assertFalse(supported("Мурал."))
        assertFalse(supported("Этот мурал нарисовали в 2017 году. " + "Он большой. ".repeat(40)))
        assertFalse(supported("Этот мурaл нарисовали в 2017 году."))
    }

    @Test
    fun aFailedOrSlowAnswerNeverCostsTheStory() {
        for (model in listOf<QuickModel>(
            QuickModel { _, _, _ -> throw IOException() },
            QuickModel { _, _, _ -> "nonsense" },
            QuickModel { _, _, _ -> awaitCancellation() },
        )) {
            val (story, stops) = tell(model)
            assertEquals("story", story)
            assertNull(stops.firstNotNullOfOrNull { it.fact })
            assertEquals("https://pl.wikipedia.org/wiki/Brama", stops[1].factUrl)
        }
        // A story that fails is the storyteller's error, and nobody waits for the facts.
        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                PlaceFactsTeller({ _, _, _ -> awaitCancellation() }).whileWriting(listOf(owl), facts, "Russian") { error("No story") }
            }
        }
    }

    @Test
    fun nothingIsAskedWhenNothingIsKnown() {
        val stops = runBlocking {
            PlaceFactsTeller({ _, _, _ -> error("No question was expected.") })
                .whileWriting(listOf(owl), mapOf(owl.id to PlaceFacts(mapOf("kind" to "mural"))), "Russian") { }
        }.second
        assertEquals(listOf(owl), stops)
    }
}
