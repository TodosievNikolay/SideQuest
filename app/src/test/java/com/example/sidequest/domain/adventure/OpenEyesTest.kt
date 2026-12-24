package com.example.sidequest.domain.adventure

import org.junit.Assert.assertEquals
import org.junit.Test

class OpenEyesTest {
    @Test
    fun aTaskNeverAsksToCloseTheEyes() {
        // The first four are from real stories.
        val expected = mapOf(
            "Остановись на площади, закрой глаза на десять секунд и запиши три звука." to
                "Остановись на площади, замри на десять секунд и запиши три звука.",
            "Закрой глаза на минуту возле фонтана, послушай окружение." to "Замри на минуту возле фонтана, послушай окружение.",
            "Замри на площади на одну минуту с закрытыми глазами, прислушайся." to
                "Замри на площади на одну минуту в тишине, прислушайся.",
            "Pause here, close your eyes briefly while staying alert, and listen." to
                "Pause here, stand still briefly while staying alert, and listen.",
            "Закрой на минуту глаза и слушай." to "Замри на минуту и слушай.",
            "Закройте глаза и считайте." to "Замри и считай.",
            "Послушай, закрыв глаза." to "Послушай, стоя на месте.",
            "Listen with your eyes closed. Closing your eyes helps." to "Listen in silence. Standing still helps.",
        )
        assertEquals(expected.values.toList(), expected.keys.map { it.withInformalCommands().withOpenEyes() })
    }

    @Test
    fun otherSentencesStay() {
        val texts = listOf(
            "Не закрывай глаза и смотри на фонарь.", "Не закрой глаза случайно.", "Закрой блокнот и подними глаза.",
            "Don't close your eyes.", "Listen without closing your eyes.", "Never close your eyes here.",
            "The shop is closed; your eyes rest on the lamp.", "Дракон закрыл глаза и уснул.",
        )
        assertEquals(texts, texts.map { it.withOpenEyes() })
    }
}
