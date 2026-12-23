package com.example.sidequest.domain.adventure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class StoryScriptTest {
    @Test
    fun russianTextWithLatinPlaceNamesIsStillCyrillic() {
        val texts = listOf("Сделай неторопливый круг по дорожкам Skwer Za Murami и прислушайся к листьям.")
        assertEquals(StoryScript.Script.CYRILLIC, StoryScript.dominant(texts))
        StoryScript.require(texts, StoryScript.expectedFor("Russian"))
    }

    @Test
    fun englishTextWithCyrillicPlaceNamesIsStillLatin() {
        val texts = listOf("Walk a slow loop around Парк Шевченка and listen for three different sounds.")
        assertEquals(StoryScript.Script.LATIN, StoryScript.dominant(texts))
        StoryScript.require(texts, StoryScript.expectedFor("English"))
    }

    @Test
    fun aRussianStoryForAnEnglishRequestIsRejected() {
        val texts = listOf("В старом Гданьске стрелки идут на десять минут назад.")
        assertThrows(InvalidAdventureResponseException::class.java) {
            StoryScript.require(texts, StoryScript.expectedFor("English"))
        }
    }

    @Test
    fun anEnglishStoryForARussianRequestIsRejected() {
        val texts = listOf("The clocks in old Gdansk run ten minutes behind.")
        assertThrows(InvalidAdventureResponseException::class.java) {
            StoryScript.require(texts, StoryScript.expectedFor("Russian"))
        }
    }

    @Test
    fun rejectsDamagedWordsAndReplacementCharactersEvenInShortFields() {
        for (text in listOf(
            "Ночью кто-ق местами два архитектурных фрагмента Варшавы!",
            "кто‐ق", "кто‑ق", "кл\u0061д", "m\u0430p", "слоقво", "След\uFFFD",
        )) {
            assertThrows(text, InvalidAdventureResponseException::class.java) {
                StoryScript.require(listOf(text), StoryScript.Script.CYRILLIC)
            }
        }
    }

    @Test
    fun acceptsBilingualSignsCompoundsAndForeignNamesWithoutChangingTheirSpelling() {
        StoryScript.require(
            listOf(
                "Найди знак Wi-Fi, IT-парк и надпись «Вход / Entrance». Сравни буквы.",
                "Вспомни X-фактор и названия 東京タワー, القاهرة и Gdan\u0301sk.",
            ),
            StoryScript.Script.CYRILLIC,
        )
    }

    @Test
    fun explicitlyMappedMixedNamesAreExemptOnlyAsWholeWords() {
        val names = listOf("ARTпарк", "улица 東京Station")
        StoryScript.require(listOf("Найди ARTпарк и 東京Station."), StoryScript.Script.CYRILLIC, names)
        assertThrows(InvalidAdventureResponseException::class.java) {
            StoryScript.require(listOf("ARTпаркx"), StoryScript.Script.CYRILLIC, names)
        }
    }

    @Test
    fun tooLittleTextIsNotJudged() {
        assertNull(StoryScript.dominant(listOf("OK", "Да")))
    }
}
