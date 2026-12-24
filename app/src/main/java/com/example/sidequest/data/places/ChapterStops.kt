package com.example.sidequest.data.places

import com.example.sidequest.domain.adventure.QuestCity
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.distanceKm
import com.example.sidequest.domain.adventure.isOftenDark
import com.example.sidequest.domain.adventure.isSight
import com.example.sidequest.domain.adventure.routeKm
import kotlin.random.Random

/**
 * Up to three different stops whose walk fits the available time. Random among the routes that fit, so repeat
 * visits differ; with nothing close enough together the adventure gets fewer stops rather than a longer walk.
 *
 * The stops are kept apart, with at most one sight among them, whenever the map allows it. When it is [dark],
 * squares and fountains are preferred to parks.
 */
internal fun pickStops(
    origin: QuestCity,
    nearby: List<QuestPlace>,
    durationMinutes: Int,
    random: Random = Random.Default,
    dark: Boolean = false,
): List<QuestPlace> {
    require(nearby.isNotEmpty())
    val places = nearby.filterNot { dark && it.isOftenDark }.takeIf { it.size >= 2 } ?: nearby
    val maxKm = durationMinutes * ROUTE_KM_PER_MINUTE
    for (size in minOf(3, places.size) downTo 2) {
        val fitting = combinations(places, size).filter { routeKm(chapterOrder(origin, it).distinct()) <= maxKm }
        if (fitting.isEmpty()) continue
        val apart = fitting.filter { stops -> combinations(stops, 2).all { (a, b) -> a.isApartFrom(b) } }
        return apart.filter { stops -> stops.count { it.isSight } <= 1 }.ifEmpty { apart }.ifEmpty { fitting }.random(random)
    }
    return listOf(places.filterNot { it.isSight }.ifEmpty { places }.random(random))
}

/** Smallest straight-line total from the search point. Street access is up to the maps app. */
internal fun chapterOrder(origin: QuestCity, stops: List<QuestPlace>): List<QuestPlace> {
    require(stops.size in 1..3)
    fun fromOrigin(place: QuestPlace) =
        distanceKm(origin.latitude, origin.longitude, place.latitude, place.longitude)

    if (stops.size == 1) return List(3) { stops.first() }
    if (stops.size == 2) {
        val ordered = stops.sortedBy(::fromOrigin)
        // Keep the finale at the second stop rather than sending the player back to the first.
        return ordered + ordered.last()
    }
    val (a, b, c) = stops
    return listOf(
        listOf(a, b, c), listOf(a, c, b), listOf(b, a, c),
        listOf(b, c, a), listOf(c, a, b), listOf(c, b, a),
    ).minBy { order -> fromOrigin(order.first()) + routeKm(order) }
}

/**
 * The stop that replaces one the player can't reach: the shortest detour from there to [next], or simply the
 * closest one when no other stop follows. A sight is offered only when no park, square or fountain is left, and never
 * one right beside the stop the player can't reach: it is probably closed off as well. When it is [dark], lit places
 * go first. Null when nothing else is mapped nearby.
 */
internal fun pickReplacement(
    unreachable: QuestPlace,
    next: QuestPlace?,
    nearby: List<QuestPlace>,
    inAdventure: Collection<QuestPlace>,
    rejectedIds: Set<String>,
    dark: Boolean = false,
): QuestPlace? {
    val used = inAdventure + unreachable
    val free = nearby.filter { place ->
        place.id !in rejectedIds && used.none { it.id == place.id || it.name.equals(place.name, ignoreCase = true) } &&
            (!place.isSight || place.isApartFrom(unreachable))
    }
    val choices = listOf(free.filterNot { dark && it.isOftenDark }, free).flatMap { places ->
        listOf(places.filterNot { it.isSight }, places)
    }
    return choices.firstOrNull { it.isNotEmpty() }?.minBy { routeKm(listOfNotNull(unreachable, it, next)) }
}

private fun QuestPlace.isApartFrom(other: QuestPlace): Boolean =
    distanceKm(latitude, longitude, other.latitude, other.longitude) >= MIN_STOP_DISTANCE_KM

private fun <T> combinations(items: List<T>, size: Int): List<List<T>> {
    if (size == 0) return listOf(emptyList())
    return items.indices.flatMap { index ->
        combinations(items.drop(index + 1), size - 1).map { rest -> listOf(items[index]) + rest }
    }
}

/** Half of the time spent walking at 4 km/h, on streets about 1.3 times longer than the straight line. */
private const val ROUTE_KM_PER_MINUTE = 0.5 * 4.0 / 60 / 1.3
private const val MIN_STOP_DISTANCE_KM = 0.1
