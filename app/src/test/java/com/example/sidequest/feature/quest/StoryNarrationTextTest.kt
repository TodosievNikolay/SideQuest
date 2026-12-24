package com.example.sidequest.feature.quest

import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureChapter
import com.example.sidequest.domain.adventure.QuestProgress
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class StoryNarrationTextTest {
    private val quest = QuestProgress(
        adventure = Adventure(
            id = "quest",
            title = "The Quiet Signal",
            introduction = "A signal hides in the old town.",
            estimatedDurationMinutes = 30,
            estimatedCostPln = 0,
            chapters = listOf(
                AdventureChapter("First light", "Find the oldest bench.", "Note its colour.", "The signal began here."),
                AdventureChapter("Echoes", "Listen by the fountain.", "Write down one sound.", "  "),
                AdventureChapter("Home", "Look back at the square.", "Name the signal."),
            ),
        ),
        completedChapters = 0,
    )

    @Test
    fun firstChapterStartsWithTheIntroduction() {
        assertEquals(
            listOf(
                "A signal hides in the old town.",
                "First light",
                "The signal began here.",
                "Find the oldest bench.",
                "Note its colour.",
            ),
            chapterNarration(quest, 0),
        )
    }

    @Test
    fun laterChaptersSkipTheIntroductionAndBlankStory() {
        assertEquals(
            listOf("Echoes", "Listen by the fountain.", "Write down one sound."),
            chapterNarration(quest, 1),
        )
        assertEquals(emptyList<String>(), chapterNarration(quest, 3))
        assertEquals(listOf("The end."), chapterNarration(quest.copy(epilogue = "The end."), 3))
    }

    @Test
    fun voiceLanguageFollowsTheStoryScriptAndPrefersTheDeviceVariant() {
        val russian = listOf("Найди самую старую скамейку и запиши её цвет.")
        val english = listOf("Find the oldest bench and note its colour.")
        assertEquals(Locale.forLanguageTag("ru"), narrationLocale(russian, Locale.UK))
        assertEquals(Locale.forLanguageTag("ru-RU"), narrationLocale(russian, Locale.forLanguageTag("ru-RU")))
        assertEquals(Locale.UK, narrationLocale(english, Locale.UK))
        assertEquals(Locale.forLanguageTag("en"), narrationLocale(english, Locale.forLanguageTag("ru-RU")))
    }

    @Test
    fun narrationDoesNotSwitchVoiceForAChapterDominatedByForeignNames() {
        val chapter = listOf("Парк імені Тараса Шевченка", "Find a sign.")
        assertEquals(Locale.UK, narrationLocale(chapter, Locale.UK, quest.adventure))
    }

    @Test
    fun narrationKeysAreUniquePerChapter() {
        assertEquals("quest:1", narrationKey("quest", 1))
    }
}
