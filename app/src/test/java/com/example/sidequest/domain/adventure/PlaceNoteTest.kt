package com.example.sidequest.domain.adventure

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceNoteTest {
    private fun place(id: String, category: String = QuestPlace.SQUARE_CATEGORY) =
        QuestPlace(id, "Place $id", category, 50.0, 20.0, "https://www.openstreetmap.org/node/1")

    private fun quest(id: String, startedAt: Long, places: List<QuestPlace>, vararg notes: String) = QuestProgress(
        adventure = Adventure(
            id = id, title = "Adventure $id", introduction = "", estimatedDurationMinutes = 60, estimatedCostPln = 0,
            chapters = places.map { AdventureChapter("Chapter", "Mission", "Done", "Story", it) }, cityName = "City",
        ),
        completedChapters = notes.size,
        discoveries = notes.mapIndexed { chapter, text ->
            QuestDiscovery(chapter, text, DiscoveryChoice.EXAMINE, DiscoveryAdaptationState.APPLIED)
        },
        startedAtEpochMillis = startedAt,
    )

    private val a = place("a")
    private val b = place("b")
    private val c = place("c")

    @Test
    fun oneParkUnderTwoSpellingsIsOnePlace() {
        fun park(id: Int, name: String, latitude: Double = 49.865) =
            QuestPlace("way:$id", name, "Park", latitude, 24.03, "https://www.openstreetmap.org/way/$id")
        val park = park(1, "Парк 700-річчя Львова")
        assertTrue(park.isSamePlaceAs(park(2, "Парк ім. 700-річчя Львова")))
        assertTrue(park(3, "Plac im. Jana Pawła II").isSamePlaceAs(park(4, "plac Jana Pawła II")))
        assertFalse(park.isSamePlaceAs(park(2, "Парк 800-річчя Львова")))
        assertFalse(park.isSamePlaceAs(park(2, "Парк ім. 700-річчя Львова", latitude = 49.9)))
        assertTrue(park(5, "★").isSamePlaceAs(park(6, "★")))
        assertFalse(park(5, "★").isSamePlaceAs(park(6, "☆")))
    }

    @Test
    fun showsTheLatestNoteFromTheSamePlace() {
        val older = quest("older", 1, listOf(a, b, b), "Old", "First at B", "Second at B")
        val newer = quest("newer", 2, listOf(b, a, c), "Newest at B")
        val now = quest("now", 3, listOf(b, a, c))

        assertEquals(PlaceNote("Adventure newer", "Newest at B"), now.earlierNoteHere(listOf(now, newer, older)))
        assertEquals(PlaceNote("Adventure older", "Second at B"), now.earlierNoteHere(listOf(older, now)))
        // The second chapter is at A, where only the older adventure left a note.
        val next = quest("now", 3, listOf(b, a, c), "Today")
        assertEquals(PlaceNote("Adventure older", "Old"), next.earlierNoteHere(listOf(next, newer, older)))
    }

    @Test
    fun staysSilentWithoutAnEarlierNoteOrARealPlace() {
        val area = place("town", QuestPlace.SETTLEMENT_AREA_CATEGORY)
        val older = quest("older", 1, listOf(area, a, c), "Somewhere in town")

        assertNull(quest("now", 3, listOf(a, b, c)).earlierNoteHere(listOf(older)))
        assertNull(quest("now", 3, listOf(area, area, area)).earlierNoteHere(listOf(older)))
        // Earlier chapters of the same adventure are shown elsewhere, and a finished one has no current chapter.
        val now = quest("now", 3, listOf(a, a, a), "One")
        assertNull(now.earlierNoteHere(listOf(now)))
        assertNull(quest("now", 3, listOf(area, a, c), "1", "2", "3").earlierNoteHere(listOf(older)))
    }

    @Test
    fun knowsWhetherTheWalkIsAfterSunset() {
        val adventure = quest("now", 0, listOf(a, b, c)).adventure
        // Sunset in Kraków on 24 December is at about 14:40 UTC.
        assertFalse(adventure.isWalkAfterSunset(Instant.parse("2026-12-24T11:00:00Z")))
        assertTrue(adventure.isWalkAfterSunset(Instant.parse("2026-12-24T14:30:00Z")))
        assertFalse(adventure.copy(chapters = emptyList()).isWalkAfterSunset(Instant.parse("2026-12-24T22:00:00Z")))
    }
}
