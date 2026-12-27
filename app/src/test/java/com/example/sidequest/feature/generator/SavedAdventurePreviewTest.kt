package com.example.sidequest.feature.generator

import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureChapter
import com.example.sidequest.domain.adventure.AdventureMood
import com.example.sidequest.domain.adventure.AdventureParty
import com.example.sidequest.domain.adventure.AdventureRequest
import com.example.sidequest.domain.adventure.InterestMatch
import com.example.sidequest.domain.adventure.PlacePhoto
import com.example.sidequest.domain.adventure.QuestCity
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.withPhoto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SavedAdventurePreviewTest {
    private val city = QuestCity(
        "relation:1", "Wrocław", "Lower Silesia", "Poland", 51.11, 17.03,
        "https://www.openstreetmap.org/relation/1",
    )
    private val request = AdventureRequest(
        durationMinutes = 90,
        mood = AdventureMood.CHILL,
        party = AdventureParty.GROUP,
        maxBudgetPln = 0,
        interests = "Поиск «драконов»\nи фонтанов",
        city = city,
        storyLanguage = "Russian",
    )
    private val adventure = Adventure(
        id = "b3726483-d3df-499c-9a9f-a7f788b69804",
        title = "Следы дракона",
        introduction = "Три фонтана скрывают загадку города.",
        estimatedDurationMinutes = 75,
        estimatedCostPln = 0,
        cityName = city.displayName,
        chapters = (1..3).map { index ->
            AdventureChapter(
                title = "Фонтан $index",
                storyContext = "Нам нужен следующий след.",
                mission = "Найди деталь с цифрой $index.",
                completionCriteria = "Запиши, что получилось.",
                place = QuestPlace(
                    "way:$index", "Plac $index", "Square", 51.11, 17.031,
                    "https://www.openstreetmap.org/way/$index",
                ),
            )
        },
    )

    @Test
    fun restoresTheSameAdventureAndOriginalGenerationOptions() {
        val saved = SavedAdventurePreview(adventure, request)
        assertEquals(saved, SavedAdventurePreview.decode(requireNotNull(saved.encode())))
    }

    @Test
    fun remembersWhichStopsAnswerTheInterests() {
        listOf(setOf("way:1", "way:3"), emptySet()).forEach { stops ->
            val matched = adventure.copy(interestMatch = InterestMatch(request.interests, stops, 5.6, searched = stops.isNotEmpty()))
            val saved = SavedAdventurePreview(matched, request)
            assertEquals(saved, SavedAdventurePreview.decode(requireNotNull(saved.encode())))
        }
    }

    @Test
    fun keepsWhatIsKnownAboutThePlaces() {
        val known = adventure.copy(
            chapters = adventure.chapters.mapIndexed { index, chapter ->
                if (index == 1) chapter else chapter.copy(
                    place = chapter.place?.copy(fact = "Фонтан открыли в 1999 году.", factUrl = "https://pl.wikipedia.org/wiki/Plac".takeIf { index == 0 }),
                )
            },
        )
        val encoded = requireNotNull(SavedAdventurePreview(known, request).encode())
        assertEquals(known, SavedAdventurePreview.decode(encoded)?.adventure)
        assertNull(SavedAdventurePreview.decode(encoded.replace("https://pl.wikipedia.org/", "https://example.com/pl.wikipedia.org/")))
    }

    @Test
    fun keepsThePhotosOfThePlaces() {
        // The longest name that Commons allows, in letters that take six characters each in an address.
        val name = "%D0%A4".repeat(118) + ".jpg"
        val photo = PlacePhoto("https://thumb.wikimedia.org/a/$name/960px-$name", "https://commons.wikimedia.org/wiki/File:$name", "Ян, CC BY 4.0")
        val pictured = adventure.copy(chapters = adventure.chapters.map { it.copy(place = it.place?.withPhoto(photo)) })
        val encoded = requireNotNull(SavedAdventurePreview(pictured, request).encode())
        assertEquals(pictured, SavedAdventurePreview.decode(encoded)?.adventure)
        assertNull(SavedAdventurePreview.decode(encoded.replace("https://thumb.wikimedia.org/", "https://example.com/")))
        assertNull(SavedAdventurePreview.decode(encoded.replace("https://commons.wikimedia.org/", "https://example.com/")))
    }

    @Test
    fun rejectsMalformedStateAndInvalidChapterData() {
        val encoded = requireNotNull(SavedAdventurePreview(adventure, request).encode())
        assertNull(SavedAdventurePreview.decode(encoded.dropLast(1)))
        assertNull(SavedAdventurePreview.decode(encoded.replace("Фонтан 2", "Фонтан 1")))
        assertNull(SavedAdventurePreview.decode(encoded.replace("17.031", "181.0")))
        assertNull(SavedAdventurePreview.decode(encoded.replace("https://www.openstreetmap.org/way", "https://example.com/way")))
    }

    @Test
    fun oversizedMapDataIsKeptOutOfTheTaskBundle() {
        val largeCity = city.copy(name = "x".repeat(30_000))
        assertNull(SavedAdventurePreview(adventure, request.copy(city = largeCity)).encode())
    }
}
