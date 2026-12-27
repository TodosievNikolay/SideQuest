package com.example.sidequest.data.places

import com.example.sidequest.domain.adventure.InterestKind
import com.example.sidequest.domain.adventure.QuestPlace
import java.io.IOException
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
class PlaceFactsTest {
    private val asked = mutableListOf<Pair<String, Map<String, String>>>()

    private fun place(id: String, name: String, category: String = "Artwork") =
        QuestPlace(id, name, category, 46.4825, 30.7233, "https://www.openstreetmap.org/${id.replace(':', '/')}")

    private fun find(
        stops: List<QuestPlace>,
        tags: Map<String, String>,
        language: MapLanguage = MapLanguage.RUSSIAN,
        articles: (String) -> String = { error("No article was expected.") },
    ): Map<String, PlaceFacts> = runBlocking {
        PlaceFactsFinder(
            { language },
            { places ->
                places.joinToString(prefix = "[", postfix = "]") {
                    val (type, id) = it.id.split(':')
                    """{"osm_type":"$type","osm_id":$id,"extratags":${tags[it.id] ?: "null"}}"""
                }
            },
            { wiki, parameters ->
                asked += wiki to parameters.toMap()
                articles(wiki)
            },
        ).find(stops)
    }

    @Test
    fun theMapTellsWhatItKnowsAndNothingElse() {
        val facts = find(
            listOf(place("node:1", "Сова"), place("node:2", "Слон"), place("way:3", "Одесса", QuestPlace.SETTLEMENT_AREA_CATEGORY)),
            mapOf(
                "node:1" to """{"artwork_type":"stone_carving","start_date":"2017","artist_name":"A  B\nC","height":"tall","wheelchair":"yes",
                    "description":"Owl","description:ru":"Сова на стене"}""",
                "way:3" to """{"start_date":"1794"}""",
            ),
        )
        assertEquals(setOf("node:1"), facts.keys)
        assertEquals(
            mapOf("kind" to "stone carving", "made by" to "A B C", "made or opened in" to "2017", "description" to "Сова на стене"),
            facts.getValue("node:1").details,
        )
        assertNull(facts.getValue("node:1").articleUrl)
    }

    @Test
    fun theMapTellsWhereAPhotoIs() {
        fun hint(tags: String) = find(listOf(place("node:1", "Сова")), mapOf("node:1" to tags))["node:1"]
        assertEquals(PlaceFacts(emptyMap(), wikidataItem = "Q42"), hint("""{"wikidata":"Q42"}"""))
        assertEquals("Old gate.jpg", hint("""{"wikimedia_commons":"File:Old_gate.jpg"}""")?.photoFile)
        assertEquals("Pałac.jpg", hint("""{"image":"https://commons.wikimedia.org/wiki/File:Pa%C5%82ac.jpg?uselang=pl"}""")?.photoFile)
        for (elsewhere in listOf(
            """{"wikimedia_commons":"Category:Gates"}""", """{"image":"https://photos.example/File:Gate.jpg"}""",
            """{"image":"File:A|File:B"}""", """{"wikidata":"Q1;Q2"}""", """{"wikidata":"q1"}""",
        )) assertNull(elsewhere, hint(elsewhere))
    }

    @Test
    fun theMapTellsWhichPlacesAreWorthTheWalkAndWhichAreClosed() {
        val tags = mapOf(
            "node:1" to """{"wikidata":"Q42"}""",
            "node:2" to """{"artist_name":"Anna"}""",
            "node:3" to """{"wikipedia":"uk:Сова"}""",
            "node:4" to """{"material":"stone","opening_hours":"24/7"}""",
            "node:5" to """{"access":"private","wikidata":"Q43"}""",
            "node:6" to """{"inscription":"W hołdzie ofiarom wojny"}""",
            "node:7" to """{"memorial":"war_memorial"}""",
            "node:8" to """{"indoor":"yes"}""",
            "node:9" to """{"access":"private"}""",
            "node:10" to """{"access":"customers"}""",
            "node:11" to """{"access":"customers","indoor":"yes"}""",
        )
        val kinds = mapOf("node:9" to QuestPlace.CASTLE_CATEGORY, "node:11" to InterestKind.CAFE.category)
        val places = tags.keys.map { place(it, "Сова").copy(category = kinds[it] ?: QuestPlace.ARTWORK_CATEGORY) }
        var requests = 0
        val finder = PlaceFactsFinder({ MapLanguage.RUSSIAN }, { asked ->
            requests++
            asked.joinToString(prefix = "[", postfix = "]") { """{"osm_type":"node","osm_id":${it.id.substringAfter(':')},"extratags":${tags[it.id]}}""" }
        }, { _, _ -> "{}" })
        runBlocking {
            val survey = finder.survey(places)
            assertEquals(mapOf("node:1" to 2, "node:2" to 1, "node:3" to 2, "node:5" to 2, "node:6" to 1), survey.notable)
            assertEquals(setOf("node:5", "node:6", "node:7", "node:8", "node:10"), survey.unsuitable)
            // The stops were among them, so nobody is asked again.
            assertEquals(mapOf("made by" to "Anna"), finder.find(places.slice(1..1)).getValue("node:2").details)
        }
        assertEquals(1, requests)
    }

    @Test
    fun aMapThatDoesNotAnswerIsNotAskedTwiceForOneWalk() = runBlocking {
        var requests = 0
        val finder = PlaceFactsFinder({ MapLanguage.RUSSIAN }, { requests++; throw IOException() }, { _, _ -> "{}" })
        val stops = listOf(place("node:1", "Сова"))
        assertTrue(finder.survey(stops).run { notable.isEmpty() && unsuitable.isEmpty() })
        assertTrue(finder.find(stops).isEmpty())
        assertEquals(1, requests)
    }

    @Test
    fun aMaterialAloneIsForTheStoryOnly() {
        assertFalse(PlaceFacts(emptyMap(), wikidataItem = "Q42").worthTelling)
        assertFalse(PlaceFacts(mapOf(PlaceFacts.KIND to "statue", PlaceFacts.MATERIAL to "stone")).worthTelling)
        assertTrue(PlaceFacts(mapOf(PlaceFacts.KIND to "statue", "made by" to "Leonard Marconi")).worthTelling)
    }

    @Test
    fun readsTheArticleOfTheLocalWikipediaAndLinksToThePlayersOwn() {
        val square = place("way:1", "Соборна площа", "Square")
        val garden = place("way:2", "Старобазарний сквер", "Park")
        val facts = find(
            listOf(square, garden),
            mapOf(
                "way:1" to """{"wikipedia":"uk:Соборна_площа (Одеса)#Історія"}""",
                "way:2" to """{"wikipedia":"uk:Старобазарний сквер"}""",
            ),
        ) {
            """{"query":{"redirects":[{"from":"Старобазарний сквер","to":"Старобазарний парк"}],"pages":[
                {"title":"Соборна площа (Одеса)","extract":"Собо\u0301рна площа — одна з головних\nплощ міста Одеси.",
                 "coordinates":[{"lat":46.483,"lon":30.73}],"langlinks":[{"lang":"ru","title":"Соборная площадь (Одесса)"}]},
                {"title":"Старобазарний парк","extract":"Старобазарний сквер — сквер в Одесі, у центрі міста."}]}}"""
        }
        assertEquals("uk" to "Соборна площа (Одеса)|Старобазарний сквер", asked.single().let { it.first to it.second["titles"] })
        assertEquals("Соборна площа — одна з головних площ міста Одеси.", facts.getValue("way:1").details[PlaceFacts.ARTICLE])
        assertEquals(
            "https://ru.wikipedia.org/wiki/%D0%A1%D0%BE%D0%B1%D0%BE%D1%80%D0%BD%D0%B0%D1%8F_%D0%BF%D0%BB%D0%BE%D1%89%D0%B0%D0%B4%D1%8C_%28%D0%9E%D0%B4%D0%B5%D1%81%D1%81%D0%B0%29",
            facts.getValue("way:1").articleUrl,
        )
        assertTrue(facts.getValue("way:2").articleUrl.orEmpty().startsWith("https://uk.wikipedia.org/wiki/"))
    }

    @Test
    fun anArticleAboutSomethingElseIsNotAboutThePlace() {
        // The Atlantes link to the hero of a myth, a bust to the person, and a square to a market in another city.
        val facts = find(
            listOf(place("node:1", "Атланти"), place("node:2", "Пушкин"), place("way:3", "Вічева площа", "Square"), place("way:4", "Митна площа", "Square")),
            mapOf(
                "node:1" to """{"wikipedia":"uk:Теламон","artwork_type":"sculpture"}""",
                "node:2" to """{"wikipedia":"uk:Пушкин"}""",
                "way:3" to """{"wikipedia":"uk:Вернісаж"}""",
                "way:4" to """{"wikipedia":"uk:Митна площа (Львів)"}""",
            ),
        ) {
            val text = "Довгий текст статті, у якому точно більше сорока літер."
            """{"query":{"pages":[{"title":"Теламон","extract":"$text"},{"title":"Пушкин","extract":"$text"},{"title":"Вернісаж","extract":"$text"},
                {"title":"Митна площа (Львів)","extract":"$text","coordinates":[{"lat":49.84,"lon":24.04}]}]}}"""
        }
        assertEquals(mapOf("node:1" to PlaceFacts(mapOf("kind" to "sculpture"))), facts)
    }

    @Test
    fun onlyALanguageCanBecomeAPartOfTheAddress() {
        for (tag in listOf("evil.example/x:Title", "UK:Title", "Title", "uk:", "uk:A|B")) {
            assertTrue(find(listOf(place("node:1", "Title")), mapOf("node:1" to """{"wikipedia":"$tag"}""")).isEmpty())
        }
        assertTrue(asked.isEmpty())
    }

    @Test
    fun aFailedLookupMeansNoFactsAndCancellingStillWorks() {
        val stops = listOf(place("node:1", "Сова"))
        fun failing(error: Exception) = PlaceFactsFinder({ MapLanguage.ENGLISH }, { throw error }, { _, _ -> "" })
        assertTrue(runBlocking { failing(IOException()).find(stops) }.isEmpty())
        assertThrows(CancellationException::class.java) { runBlocking { failing(CancellationException()).find(stops) } }

        // Without Wikipedia the facts of the map remain.
        val facts = find(stops, mapOf("node:1" to """{"wikipedia":"uk:Сова","start_date":"2017"}""")) { throw PlaceLookupException(PlaceLookupError.NETWORK) }
        assertEquals(mapOf("made or opened in" to "2017"), facts.getValue("node:1").details)
    }
}
