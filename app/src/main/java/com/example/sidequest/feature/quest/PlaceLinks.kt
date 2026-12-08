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

    // Fixed notation: Double.toString would write small values such as 0.0005 as 5.0E-4.
    private fun coordinate(value: Double): String = String.format(Locale.ROOT, "%.6f", value)

    private fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
}
