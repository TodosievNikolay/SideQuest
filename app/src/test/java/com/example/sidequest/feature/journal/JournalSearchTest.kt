package com.example.sidequest.feature.journal

import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureChapter
import com.example.sidequest.domain.adventure.DiscoveryAdaptationState
import com.example.sidequest.domain.adventure.QuestDiscovery
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.QuestProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JournalSearchTest {
    private val river = QuestPlace(
        "node:7", "Riverside Park", "Park", 51.1, 17.0, "https://www.openstreetmap.org/node/7",
    )
    private val chapter = AdventureChapter("Мосты", "Walk", "Finish", place = river)
    private val quest = QuestProgress(
        Adventure("1", "At dusk", "Intro", 60, 0, List(3) { chapter }, "Wrocław, Poland"),
        completedChapters = 1,
        discoveries = listOf(QuestDiscovery(0, "Жёлтый фонарь", null, DiscoveryAdaptationState.KEPT_ORIGINAL)),
    )
    private val completed = quest.copy(
        adventure = quest.adventure.copy(id = "2", title = "The key", cityName = "Łódź"),
        completedChapters = 3,
        epilogue = "Фонарщик гасит последнюю звезду.",
    )
    private val ended = quest.copy(adventure = quest.adventure.copy(id = "3", cityName = null), abandonedAtEpochMillis = 1L)
    private val all = listOf(quest, completed, ended)
    private val search = JournalSearch(all)

    @Test
    fun combinesWordsAcrossNamesLocationsAndDiscoveries() {
        assertEquals(listOf(quest), search.find("   WROCLAW  riverside желтый ", JournalFilter.ALL))
        assertEquals(listOf(completed), search.find("key lodz", JournalFilter.ALL))
        assertEquals(listOf(completed), search.find("фонарщик звезду", JournalFilter.ALL))
        assertTrue(search.find("dusk lodz", JournalFilter.ALL).isEmpty())
    }

    @Test
    fun filteringKeepsJournalOrderAndSeparatesEndedQuests() {
        assertEquals(all, search.find("  ", JournalFilter.ALL))
        assertEquals(listOf(quest), search.find("dusk", JournalFilter.ACTIVE))
        assertEquals(listOf(completed), search.find("мосты", JournalFilter.COMPLETED))
        assertEquals(listOf(ended), search.find("Park", JournalFilter.ENDED))
        assertTrue(JournalSearch(emptyList()).find("park", JournalFilter.ALL).isEmpty())
    }
}
