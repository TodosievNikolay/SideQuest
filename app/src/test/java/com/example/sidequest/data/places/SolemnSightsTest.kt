package com.example.sidequest.data.places

import org.junit.Assert.assertEquals
import org.junit.Test

class SolemnSightsTest {
    @Test
    fun worshipAndRemembranceAreLeftOut() {
        val solemn = listOf(
            "Figura Maryi", "Kapliczka św. Antoniego z Dzieciątkiem", "Święta Kinga i Książę Bolesław Wstydliwy",
            "Chrystus i Jawnogrzesznica", "Matka Boska", "Krzyż", "Pomnik Poległym za Wolność 1914-1920",
            "Madona s Ježíškem", "Madonna", "Svatý Václav", "Kristus", "Saint George statue", "St. Florian", "Christ the King", "The Fallen", "War Memorial",
            "Святий Миколай", "Памяти жертв", "Пам'ятник загиблим", "Слава Україні - Героям слава", "Поклонный крест", "Діва Марія", "Памятная доска", "Георгий Победоносец",
        )
        assertEquals(emptyList<String>(), solemn.filterNot(::isSolemnName))
    }

    @Test
    fun squaresInMemoryOfVictimsAreLeftOutButOrdinaryNamesStay() {
        val mourning = listOf(
            "Plac Ofiar Getta", "Plac Bohaterów Getta", "Skwer Ofiar Katynia", "Umschlagplatz", "Park Pamięci",
            "Martyrs' Square", "Friedhof Park", "Сквер памяти жертв репрессий", "Площа Пам'яті", "Старое кладбище",
        )
        assertEquals(emptyList<String>(), mourning.filterNot(::isPlaceOfMourning))

        val ordinary = listOf(
            "Plac Świętego Krzysztofa", "Plac Powstańców Warszawy", "Plac Solny", "Memorial Park", "St. James's Park",
            "Plac Zbawiciela", "Площадь Героев", "Площа Ринок", "Грецька площа", "Памятник Пушкину", "Gravel Hill Park",
        )
        assertEquals(emptyList<String>(), ordinary.filter(::isPlaceOfMourning))
    }

    @Test
    fun ordinarySculpturesStay() {
        val ordinary = listOf(
            "Pies Werniks", "Koguty", "Smok Wodny", "Dragon with tape measure", "Tępak-Stępak", "Bryły solne", "Mural",
            "Christopher Columbus", "Frédéric Chopin", "Crossing Paths", "Kristin", "Santander", "Warsaw Mermaid", "Steel Bird", "Neon \"Warszawa\"",
            "Кіт з планшетом", "Дерево кохання", "Черепаха", "Одеський час", "Амур і Психея", "Олени", "Стара реклама", "Богатырь",
            // A monument may be to an orange, as in Odesa.
            "Памятник апельсину", "Пам'ятник дачнику", "Paddington Bear", "Буратино",
        )
        assertEquals(emptyList<String>(), ordinary.filter(::isSolemnName))
    }
}
