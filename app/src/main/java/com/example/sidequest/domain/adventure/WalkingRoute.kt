package com.example.sidequest.domain.adventure

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** The places of these chapters in visiting order, without staying at the same place twice in a row. */
val List<AdventureChapter>.stops: List<QuestPlace>
    get() = mapNotNull { it.place }.fold(emptyList()) { stops, place ->
        if (stops.lastOrNull()?.id == place.id) stops else stops + place
    }

/** Straight-line kilometres from the first stop to the last; the walk itself is never shorter. */
fun routeKm(stops: List<QuestPlace>): Double =
    stops.zipWithNext { a, b -> distanceKm(a.latitude, a.longitude, b.latitude, b.longitude) }.sum()

internal fun distanceKm(latitude: Double, longitude: Double, otherLatitude: Double, otherLongitude: Double): Double {
    val latitudeDelta = Math.toRadians(otherLatitude - latitude)
    val longitudeDelta = Math.toRadians(otherLongitude - longitude)
    val a = sin(latitudeDelta / 2) * sin(latitudeDelta / 2) +
        cos(Math.toRadians(latitude)) * cos(Math.toRadians(otherLatitude)) *
        sin(longitudeDelta / 2) * sin(longitudeDelta / 2)
    return 6_371.0 * 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
}
