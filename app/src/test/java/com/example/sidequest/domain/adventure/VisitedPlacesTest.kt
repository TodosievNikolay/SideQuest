package com.example.sidequest.domain.adventure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VisitedPlacesTest {
    private val park = place("way:1", "Planty Park", "Park", 50.060)
    private val square = place("way:2", "Main Square", "Square", 50.062)
    private val owl = place("node:3", "Owl", "Artwork", 50.064)

    @Test
    fun onlyPlacesWithACompletedChapterAreCollected() {
        val halfway = quest("a", 1, park, square, owl, completed = 1)
        assertEquals(listOf(park), places(halfway))
        assertTrue(listOf(quest("b", 1, park, square, owl, completed = 0)).visitedPlaces().isEmpty())
        // "Somewhere in the village" isn't a place to come back to.
        val village = place("node:9", "Zalipie", QuestPlace.SETTLEMENT_AREA_CATEGORY, 50.2)
        assertTrue(listOf(quest("c", 1, village, village, village)).visitedPlaces().isEmpty())
    }

    @Test
    fun aPlaceKeepsEveryVisitWithItsNotesAndPhotosTheLatestFirst() {
        // The map calls the same square by another number, and the story stayed there for two chapters.
        val outline = square.copy(id = "relation:22", latitude = square.latitude + 0.001)
        val first = quest("first", 1, park, square, square).copy(
            discoveries = listOf(note(0, "a bench"), note(1, "a clock"), note(2, "a pigeon")),
            artifacts = listOf(photo(2)),
        )
        val second = quest("second", 2, outline, owl, park)
        val city = listOf(first, second).visitedPlaces().single()
        assertEquals("Kraków, Poland", city.cityName)
        assertEquals(listOf("Main Square", "Owl", "Planty Park"), city.places.map { it.place.name })

        val visits = city.places.first().visits
        assertEquals(listOf("second", "first"), visits.map { it.questId })
        assertEquals(listOf("a clock", "a pigeon"), visits.last().notes)
        assertEquals(listOf(photo(2)), visits.last().photos)
        assertEquals(1L, visits.last().atEpochMillis)
    }

    @Test
    fun theOutlineThatKnowsMostStandsForThePlace() {
        val withFact = square.copy(id = "way:21", fact = "Laid out in 1257.")
        val withPhoto = square.copy(id = "way:20").withPhoto(
            PlacePhoto("https://thumb.wikimedia.org/a.jpg", "https://commons.wikimedia.org/wiki/File:A.jpg", "Jan, CC BY 4.0"),
        )
        fun shown(vararg latestFirst: QuestPlace) = latestFirst.mapIndexed { index, place ->
            quest("$index", 10L - index, place, place, place)
        }.visitedPlaces().single().places.single().place
        assertEquals(withPhoto, shown(square, withFact, withPhoto))
        assertEquals(withFact, shown(square, withFact))
        assertEquals("way:2", shown(square, square.copy(id = "way:23")).id)
    }

    @Test
    fun citiesStartWithTheLatestOneAndShareNoPlace() {
        val beach = place("way:7", "Jelitkowo Beach", "Beach", 54.43)
        val pier = place("way:8", "Pier", "Pier", 54.445)
        val journal = listOf(
            quest("gdansk", 1, beach, beach, beach, city = "Gdańsk, Poland"),
            quest("sopot", 3, pier, beach, pier, city = "Sopot, Poland"),
            quest("krakow", 2, park, square, owl),
            quest("old", 4, place("way:50", "Old Park", "Park", 10.0), null, null, city = null),
        )
        val cities = journal.visitedPlaces()
        // The beach moved to Sopot with its latest visit, and Gdańsk has nothing else. Places without a city go last.
        assertEquals(listOf("Sopot, Poland", "Kraków, Poland", null), cities.map { it.cityName })
        assertEquals(listOf("Pier", "Jelitkowo Beach"), cities.first().places.map { it.place.name })
        assertEquals(listOf("sopot", "gdansk"), cities.first().places.last().visits.map { it.questId })
        assertNull(cities.last().cityName)
    }

    @Test
    fun placesCountTowardsAchievementsAndShowTheWayThere() {
        val kinds = listOf("Park", "Square", "Fountain", "Artwork", "Castle", "Beach")
        val stops = (0 until 12).map { place("node:${100 + it}", "Stop $it", kinds[it % kinds.size], 50.0 + it * 0.01) }
        fun profile(quests: Int) = ExplorerProfile.fromQuests(
            stops.chunked(3).take(quests).mapIndexed { index, (a, b, c) -> quest("$index", index + 1L, a, b, c) },
        )
        val one = profile(1)
        assertEquals(3, one.places)
        assertEquals(3, one.progressTo(Achievement.TEN_PLACES))
        assertEquals(1, one.progressTo(Achievement.THREE_CITIES))
        assertTrue(Achievement.FIVE_KINDS !in one.achievements)

        val two = profile(2)
        assertTrue(Achievement.FIVE_KINDS in two.achievements)
        assertTrue(Achievement.TEN_PLACES !in two.achievements)

        val four = profile(4)
        assertEquals(12, four.progressTo(Achievement.THIRTY_PLACES))
        assertTrue(Achievement.TEN_PLACES in four.achievements)
        assertTrue(Achievement.THIRTY_PLACES !in four.achievements)
    }

    private fun places(vararg quests: QuestProgress) = quests.toList().visitedPlaces().flatMap { it.places }.map { it.place }

    private fun place(id: String, name: String, category: String, latitude: Double) =
        QuestPlace(id, name, category, latitude, 19.94, "https://www.openstreetmap.org/")

    private fun note(chapter: Int, text: String) =
        QuestDiscovery(chapter, text, DiscoveryChoice.EXAMINE, DiscoveryAdaptationState.APPLIED)

    private fun photo(chapter: Int) = QuestArtifact("photo-$chapter", chapter, "artifacts/$chapter.jpg", createdAtEpochMillis = 1)

    private fun quest(
        id: String, at: Long, vararg stops: QuestPlace?, completed: Int = 3, city: String? = "Kraków, Poland",
    ) = QuestProgress(
        adventure = Adventure(
            id, "Adventure $id", "Intro", 30, 0, stops.map { AdventureChapter("Chapter", "Mission", "Done", place = it) }, city,
        ),
        completedChapters = completed,
        startedAtEpochMillis = at,
        completedAtEpochMillis = at.takeIf { completed == 3 },
    )
}
