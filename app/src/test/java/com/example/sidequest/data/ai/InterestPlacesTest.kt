package com.example.sidequest.data.ai

import com.example.sidequest.data.places.PhotonPlacesService
import com.example.sidequest.data.places.PlaceLookupError
import com.example.sidequest.data.places.PlaceLookupException
import com.example.sidequest.domain.adventure.InterestKind
import com.example.sidequest.domain.adventure.QuestCity
import com.example.sidequest.domain.adventure.QuestPlace
import kotlinx.coroutines.CancellationException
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
class InterestPlacesTest {
    private val city = QuestCity(
        "relation:1", "Gdańsk", "Pomeranian Voivodeship", "Poland", 54.352, 18.6466,
        "https://www.openstreetmap.org/relation/1", "PL",
    )
    private val questions = mutableListOf<String>()

    private fun feature(id: Int, name: String, key: String, value: String, latitude: Double = 54.36) = """{
        "properties":{"osm_type":"N","osm_id":$id,"name":"$name","osm_key":"$key","osm_value":"$value","countrycode":"PL"},
        "geometry":{"type":"Point","coordinates":[18.65,$latitude]}}"""

    private val map = PhotonPlacesService { _, _ ->
        """{"features":[${listOf(
            feature(1, "100cznia Plaża", "natural", "beach"),
            feature(2, "Plaża Stogi", "natural", "beach", 54.37),
            feature(3, "Przylądek", "natural", "cape", 54.38),
        ).joinToString()}]}"""
    }

    /** Answers the two questions in turn: what to look for, and which of the places fit. */
    private fun finder(
        query: String = """{"kinds":["BEACH","CAPE"],"nameWords":[]}""",
        places: PhotonPlacesService = map,
        choice: () -> String = { """{"numbers":[2]}""" },
    ) = InterestPlaces(places) { _, _, prompt ->
        questions += prompt
        if ("\"places\"" in prompt) choice() else query
    }

    private fun InterestPlaces.names(interests: String = "Sea", dark: Boolean = false): List<String> =
        runBlocking { find(city, interests, dark) }.orEmpty().map(QuestPlace::name)

    @Test
    fun geminiNamesTheKindsAndThenChoosesAmongRealPlaces() {
        val finder = finder()
        assertEquals(listOf("Plaża Stogi"), finder.names(" Sea "))
        assertTrue("Sea" in questions[0] && "Gdańsk" in questions[0])
        assertTrue("100cznia Plaża" in questions[1] && "\"type\":\"Beach\"" in questions[1])

        // The same wish in the same city needs no second translation into kinds.
        finder.names("sea")
        assertEquals(3, questions.size)
    }

    @Test
    fun withoutInterestsNobodyIsAsked() {
        assertEquals(emptyList<String>(), finder().names("  "))
        assertEquals(emptyList<String>(), questions)
    }

    @Test
    fun aMoodOrAnUnknownKindFindsNothing() {
        assertEquals(emptyList<String>(), finder(query = """{"kinds":[],"nameWords":[]}""").names("sarcasm"))
        assertEquals(emptyList<String>(), finder(query = """{"kinds":["SPACESHIP"],"nameWords":["x"]}""").names("ufo"))
        assertEquals("Only the first question each time", 2, questions.size)
    }

    @Test
    fun wrongNumbersAreIgnoredAndRepeatedOnesCountOnce() {
        assertEquals(listOf("Plaża Stogi", "100cznia Plaża"), finder { """{"numbers":[2,99,0,-1,2,1]}""" }.names())
        assertEquals(emptyList<String>(), finder { """{"numbers":[]}""" }.names())
    }

    @Test
    fun afterDarkPlacesForDaylightAreNotEvenOffered() {
        finder().names(dark = true)
        assertFalse("Przylądek" in questions.last())
        finder().names()
        assertTrue("Przylądek" in questions.last())
    }

    @Test
    fun withoutAChoiceTheBestKindOrTheNameDecides() {
        assertEquals(listOf("100cznia Plaża", "Plaża Stogi"), finder { throw InvalidAnswer() }.names())
        val named = finder(query = """{"kinds":["CAPE"],"nameWords":["stogi"]}""") { "not json" }
        assertEquals(listOf("Plaża Stogi"), named.names())
    }

    @Test
    fun aFailureIsToldApartFromFindingNothing() = runBlocking {
        assertNull(finder(query = "not json").find(city, "Sea", dark = false))
        val offline = PhotonPlacesService { _, _ -> throw PlaceLookupException(PlaceLookupError.NETWORK) }
        assertNull(finder(places = offline).find(city, "Sea", dark = false))
        assertEquals(
            emptyList<QuestPlace>(),
            finder(query = """{"kinds":[],"nameWords":[]}""").find(city, "sarcasm", dark = false),
        )
    }

    @Test
    fun theSeaIsLookedForOutOfTownOnlyWhenThereIsNoneCloser() {
        val radii = mutableListOf<String>()
        val coast = PhotonPlacesService { _, parameters ->
            val radius = parameters.toMap().getValue("radius").also { radii += it }
            val near = feature(1, "City Pond Beach", "natural", "beach")
            val far = feature(2, "Ocean Beach", "natural", "beach", 54.52)
            """{"features":[${if (radius == "12.0") near else "$near,$far"}]}"""
        }
        // Gemini turns the pond down, and then the pond isn't offered again.
        var answers = 0
        val finder = finder(places = coast) { if (answers++ == 0) """{"numbers":[]}""" else """{"numbers":[1]}""" }
        assertEquals(listOf("Ocean Beach"), finder.names())
        assertEquals(listOf("12.0", "25.0"), radii)
        assertTrue("\"outOfTown\":false" in questions[1] && "\"outOfTown\":true" in questions[2])
        assertFalse("City Pond Beach" in questions[2])

        radii.clear()
        assertEquals(listOf("City Pond Beach"), finder(places = coast) { """{"numbers":[1]}""" }.names("lakes"))
        assertEquals("The first answer comes from memory", emptyList<String>(), radii)

        // Without Gemini's word nobody is sent that far.
        answers = 0
        assertEquals(
            emptyList<String>(),
            finder(places = coast) { if (answers++ == 0) """{"numbers":[]}""" else throw InvalidAnswer() }.names(),
        )
    }

    @Test
    fun cancellationIsNeverSwallowed() {
        assertThrows(CancellationException::class.java) { finder { throw CancellationException() }.names() }
    }

    @Test
    fun everyKindHasItsOwnNameAndTags() {
        assertEquals(InterestKind.entries.size, InterestKind.entries.map { it.category }.distinct().size)
        val tags = InterestKind.entries.flatMap { it.osmTags }
        assertEquals(tags.distinct(), tags)
        assertTrue(tags.all { Regex("[a-z_]+:[a-z_]+").matches(it) })
    }

    private class InvalidAnswer : Exception()
}
