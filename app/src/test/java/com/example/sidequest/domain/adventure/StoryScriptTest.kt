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
    fun tooLittleTextIsNotJudged() {
        assertNull(StoryScript.dominant(listOf("OK", "Да")))
    }
}
