package com.example.sidequest.domain.adventure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class EpilogueParserTest {
    private val finished = QuestProgress(
        adventure = Adventure(
            id = "quest", title = "The Lost Minute", introduction = "A clockmaker has lost one minute of the city's time.",
            estimatedDurationMinutes = 45, estimatedCostPln = 0,
            chapters = (1..3).map {
                AdventureChapter(
                    "Chapter $it", "Look around the square and count to $it.", "Counted.", "The clock is still slow here.",
                    QuestPlace("way:$it", "Площадь $it", "Square", 50.0, 30.0, "https://www.openstreetmap.org/way/$it"),
                )
            },
        ),
        completedChapters = 3,
    )

    @Test
    fun readsTheEndingOfAFinishedAdventure() {
        assertEquals("The minute ticks on under the bench.", parse("  The minute ticks on under the bench. "))
        assertEquals("On Площадь 2 the minute is back at last.", parse("On Площадь 2 the minute is back at last."))
    }

    @Test
    fun rejectsEmptyOverlongAndDamagedEndings() {
        listOf(
            """{"ending":"  "}""",
            """{"ending":"${"a".repeat(EpilogueParser.MAX_LENGTH + 1)}"}""",
            """{"ending":5}""",
            """{"epilogue":"The minute is back."}""",
            """["The minute is back."]""",
            "The minute is back.",
            """{"ending":"The minuта is back in the old clock."}""",
        ).forEach { json ->
            assertThrows(json, InvalidAdventureResponseException::class.java) { EpilogueParser.parse(json, finished) }
        }
    }

    @Test
    fun keepsTheLanguageOfTheAdventure() {
        assertThrows(InvalidAdventureResponseException::class.java) { parse("Минута снова тикает под старой скамейкой.") }
    }

    @Test
    fun onlyAFinishedAdventureGetsAnEnding() {
        listOf(finished.copy(completedChapters = 2), finished.copy(completedChapters = 1, abandonedAtEpochMillis = 1L)).forEach {
            assertThrows(InvalidAdventureResponseException::class.java) { EpilogueParser.validateRequest(it) }
        }
    }

    private fun parse(text: String) = EpilogueParser.parse("""{"ending":"$text"}""", finished)
}
