package com.example.sidequest.domain.adventure

import org.junit.Assert.assertEquals
import org.junit.Test

class RussianAddressTest {
    @Test
    fun formalCommandsBecomeInformal() {
        val expected = mapOf(
            "Осмотри предмет, придумай ему имя и запишите историю." to "Осмотри предмет, придумай ему имя и запиши историю.",
            "Найдите фонарь и посчитайте окна." to "Найди фонарь и посчитай окна.",
            "Остановитесь, прислушайтесь и приготовьтесь." to "Остановись, прислушайся и приготовься.",
            "Осмотритесь и отметьте три детали." to "Осмотрись и отметь три детали.",
            "Пройдите круг, выберите скамью, представьте корабль." to "Пройди круг, выбери скамью, представь корабль.",
            "ВЫБЕРИТЕ сторону" to "ВЫБЕРИ сторону",
        )
        assertEquals(expected.values.toList(), expected.keys.map { it.withInformalCommands() })
    }

    @Test
    fun otherWordsStay() {
        val texts = listOf(
            "Буквы выбиты на граните, а на сайте музея есть фото.", "Следы на магните и в зените.", "Найди фонарь и запиши число.",
            "Дух шепчет: «Вы помните меня?»", "Ваша задача: найдите фонарь.", "Идея об инсайте и дизайте.",
            "Write down the number and look around.", "Дети в свите короля", "Смешное дите", "Событие забыто, отметь его.",
        )
        assertEquals(texts, texts.map { it.withInformalCommands() })
    }
}
