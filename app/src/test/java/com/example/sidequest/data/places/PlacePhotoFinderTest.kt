package com.example.sidequest.data.places

import com.example.sidequest.domain.adventure.PlacePhoto
import com.example.sidequest.domain.adventure.QuestPlace
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlacePhotoFinderTest {
    private val asked = mutableListOf<Pair<String, String>>()

    private fun place(id: String) =
        QuestPlace("node:$id", "Place $id", "Artwork", 50.06, 19.94, "https://www.openstreetmap.org/node/$id")

    private fun item(name: String) = PlaceFacts(emptyMap(), wikidataItem = name)

    private fun find(facts: Map<String, PlaceFacts>, items: String = "", files: String = ""): Map<String, PlacePhoto> = runBlocking {
        PlacePhotoFinder { site, parameters ->
            asked += site to parameters.toMap().getValue("titles")
            """{"query":{"pages":[${if (site == "www.wikidata.org") items else files}]}}"""
        }.find(facts.keys.map { place(it.substringAfter(':')) }, facts)
    }

    private fun file(
        name: String,
        artist: String? = "Jan",
        licence: String = "CC BY-SA 4.0",
        mime: String = "image/jpeg",
        attribution: String? = null,
        url: String = "https://thumb.wikimedia.org/$name/960px-a.jpg?utm_source=x",
    ): String {
        fun field(key: String, value: String?) = value?.let { """"$key":{"value":"$it"}""" }
        val about = listOfNotNull(field("Artist", artist), field("Attribution", attribution), field("LicenseShortName", licence))
        return """{"title":"File:$name","imageinfo":[{"mime":"$mime","thumburl":"$url",
            "descriptionurl":"https://commons.wikimedia.org/wiki/File:$name","extmetadata":{${about.joinToString()}}}]}"""
    }

    @Test
    fun thePictureOfTheItemComesWithItsAuthorAndLicence() {
        val photos = find(
            mapOf("node:1" to item("Q1"), "node:2" to PlaceFacts(mapOf("made by" to "Anna"))),
            items = """{"title":"Q1","pageimage":"Old_gate.jpg","coordinates":[{"lat":50.061,"lon":19.941}]}""",
            files = file("Old gate.jpg", artist = "<a href=\\\"//x\\\" title=\\\"y\\\">Jan &amp; Ola</a>\\n"),
        )
        assertEquals(
            mapOf(
                "node:1" to PlacePhoto(
                    url = "https://thumb.wikimedia.org/Old gate.jpg/960px-a.jpg",
                    page = "https://commons.wikimedia.org/wiki/File:Old gate.jpg",
                    credit = "Jan & Ola, CC BY-SA 4.0",
                ),
            ),
            photos,
        )
        assertEquals(listOf("www.wikidata.org" to "Q1", "commons.wikimedia.org" to "File:Old gate.jpg"), asked)
    }

    @Test
    fun aFileNamedOnTheMapNeedsNoItem() {
        val photos = find(mapOf("node:1" to PlaceFacts(emptyMap(), wikidataItem = "Q1", photoFile = "Gate.jpg")), files = file("Gate.jpg"))
        assertEquals("Jan, CC BY-SA 4.0", photos.getValue("node:1").credit)
        assertEquals(listOf("commons.wikimedia.org"), asked.map { it.first })
    }

    @Test
    fun anItemThatLiesElsewhereIsNotThePlace() {
        // A statue may point to the hero it shows, who has a portrait but no coordinates.
        val photos = find(
            mapOf("node:1" to item("Q1"), "node:2" to item("Q2"), "node:3" to item("Q3"), "node:4" to item("Q4")),
            items = """{"title":"Q1","pageimage":"Hero.jpg"},
                {"title":"Q2","pageimage":"Other_town.jpg","coordinates":[{"lat":51.1,"lon":17.03}]},
                {"title":"Q3","coordinates":[{"lat":50.06,"lon":19.94}]}""",
        )
        assertTrue(photos.isEmpty())
        assertEquals(1, asked.size)
    }

    @Test
    fun onlyAPhotoThatMayBeShownIsShown() {
        fun credit(file: String) = find(mapOf("node:1" to PlaceFacts(emptyMap(), photoFile = "A.jpg")), files = file)["node:1"]?.credit
        assertEquals("Public domain", credit(file("A.jpg", artist = null, licence = "Public domain")))
        assertEquals("Jan, CC0", credit(file("A.jpg", licence = "CC0")))
        assertEquals("Foto: Studio, CC BY 3.0 pl", credit(file("A.jpg", attribution = "Foto: Studio", licence = "CC BY 3.0 pl")))
        val assumed = "No machine-readable author provided. <a href='x'>Goku122</a> assumed (based on copyright claims)."
        assertEquals("Goku122, CC BY-SA 3.0", credit(file("A.jpg", artist = assumed, licence = "CC BY-SA 3.0")))
        assertEquals(80 + ", FAL".length, credit(file("A.jpg", artist = "x".repeat(300), licence = "FAL"))?.length)
        // The author has to be named, and nobody here is.
        assertEquals(null, credit(file("A.jpg", artist = null)))
        assertEquals(null, credit(file("A.jpg", artist = "<span></span>")))
        assertEquals(null, credit(file("A.jpg", licence = "GFDL")))
        assertEquals(null, credit(file("A.jpg", licence = "CC BY-NC 4.0")))
        assertEquals(null, credit(file("A.jpg", mime = "image/svg+xml")))
        assertEquals(null, credit(file("A.jpg", url = "https://example.org/a.jpg")))
        assertEquals(null, credit("""{"title":"File:A.jpg","missing":true}"""))
    }

    @Test
    fun withoutAHintNothingIsAskedAndAFailureCostsOnlyThePhoto() {
        assertTrue(find(mapOf("node:1" to PlaceFacts(mapOf("made by" to "Anna")))).isEmpty())
        assertTrue(asked.isEmpty())

        fun failing(error: Exception) = PlacePhotoFinder { _, _ -> throw error }
        val facts = mapOf("node:1" to item("Q1"))
        assertTrue(runBlocking { failing(IOException()).find(listOf(place("1")), facts) }.isEmpty())
        assertThrows(CancellationException::class.java) {
            runBlocking { failing(CancellationException()).find(listOf(place("1")), facts) }
        }
    }
}
