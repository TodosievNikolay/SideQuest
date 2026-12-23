package com.example.sidequest.feature.quest

import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.isSettlementArea
import java.net.URLEncoder
import java.util.Locale

/** Links that show a chapter's place outside the app. */
internal object PlaceLinks {
    /** A `geo:` link any installed maps app can open, with a pin named [label] for walking directions. */
    fun mapsApp(place: QuestPlace, label: String): String {
        val point = "${coordinate(place.latitude)},${coordinate(place.longitude)}"
        return "geo:$point?q=$point(${encode(label)})"
    }

    /** The place on openstreetmap.org, the source of the mapped places. */
    fun openStreetMap(place: QuestPlace): String {
        val zoom = if (place.isSettlementArea) 15 else 17
        val latitude = coordinate(place.latitude)
        val longitude = coordinate(place.longitude)
        return "https://www.openstreetmap.org/?mlat=$latitude&mlon=$longitude#map=$zoom/$latitude/$longitude"
    }

    /**
     * Google Maps walking directions from the first stop to the last, in the app or a browser. They start at a
     * stop rather than at the player, because without location access Maps drops the whole route.
     */
    fun walkingRoute(stops: List<QuestPlace>): String {
        val points = stops.map { encode("${coordinate(it.latitude)},${coordinate(it.longitude)}") }
        val between = points.drop(1).dropLast(1)
        return "https://www.google.com/maps/dir/?api=1&travelmode=walking&origin=${points.first()}" +
            (if (between.isEmpty()) "" else "&waypoints=${between.joinToString("%7C")}") +
            "&destination=${points.last()}"
    }

    // Fixed notation: Double.toString would write small values such as 0.0005 as 5.0E-4.
    private fun coordinate(value: Double): String = String.format(Locale.ROOT, "%.6f", value)

    private fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
}
