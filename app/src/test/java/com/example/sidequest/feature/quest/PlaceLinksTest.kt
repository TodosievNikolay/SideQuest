package com.example.sidequest.feature.quest

import com.example.sidequest.domain.adventure.QuestPlace
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaceLinksTest {
    private val park = QuestPlace(
        id = "way:1",
        name = "Park Oliwski (Gdańsk)",
        category = "Park",
        latitude = 54.4108,
        longitude = 18.5594,
        sourceUrl = "https://www.openstreetmap.org/way/1",
    )

    @Test
    fun mapsAppLinkPinsThePlaceWithAnEncodedLabel() {
        assertEquals(
            "geo:54.410800,18.559400?q=54.410800,18.559400(Park%20Oliwski%20%28Gda%C5%84sk%29)",
            PlaceLinks.mapsApp(park, park.name),
        )
    }

    @Test
    fun walkingRouteGoesFromTheFirstStopToTheLastInOrder() {
        val second = park.copy(latitude = 54.42, longitude = 18.57)
        val third = park.copy(latitude = 54.43, longitude = 18.58)
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&travelmode=walking" +
                "&origin=54.410800%2C18.559400&waypoints=54.420000%2C18.570000&destination=54.430000%2C18.580000",
            PlaceLinks.walkingRoute(listOf(park, second, third)),
        )
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&travelmode=walking" +
                "&origin=54.410800%2C18.559400&destination=54.430000%2C18.580000",
            PlaceLinks.walkingRoute(listOf(park, third)),
        )
    }

    @Test
    fun linksUseFixedNotationNearZero() {
        val nearNullIsland = park.copy(latitude = 0.0005, longitude = -0.00002)
        assertEquals("geo:0.000500,-0.000020?q=0.000500,-0.000020(Spot)", PlaceLinks.mapsApp(nearNullIsland, "Spot"))
    }

    @Test
    fun openStreetMapLinkZoomsOutForSettlementAreas() {
        assertEquals(
            "https://www.openstreetmap.org/?mlat=54.410800&mlon=18.559400#map=17/54.410800/18.559400",
            PlaceLinks.openStreetMap(park),
        )
        val area = park.copy(category = QuestPlace.SETTLEMENT_AREA_CATEGORY)
        assertEquals(
            "https://www.openstreetmap.org/?mlat=54.410800&mlon=18.559400#map=15/54.410800/18.559400",
            PlaceLinks.openStreetMap(area),
        )
    }
}
