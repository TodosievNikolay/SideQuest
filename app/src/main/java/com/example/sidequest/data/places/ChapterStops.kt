package com.example.sidequest.data.places

import com.example.sidequest.domain.adventure.QuestCity
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.distanceKm
import com.example.sidequest.domain.adventure.routeKm
import kotlin.random.Random

/**
 * Up to three different stops whose walk fits the available time. Random among the routes that fit, so repeat
 * visits differ; with nothing close enough together the adventure gets fewer stops rather than a longer walk.
 */
internal fun pickStops(
    origin: QuestCity,
    nearby: List<QuestPlace>,
    durationMinutes: Int,
    random: Random = Random.Default,
): List<QuestPlace> {
    require(nearby.isNotEmpty())
    val maxKm = durationMinutes * ROUTE_KM_PER_MINUTE
    for (size in minOf(3, nearby.size) downTo 2) {
        val fitting = combinations(nearby, size).filter { routeKm(chapterOrder(origin, it).distinct()) <= maxKm }
        if (fitting.isNotEmpty()) return fitting.random(random)
    }
    return listOf(nearby.random(random))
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
 * closest one when no other stop follows. Null when nothing else is mapped nearby.
 */
internal fun pickReplacement(
    unreachable: QuestPlace,
    next: QuestPlace?,
    nearby: List<QuestPlace>,
    inAdventure: Collection<QuestPlace>,
    rejectedIds: Set<String>,
): QuestPlace? {
    val used = inAdventure + unreachable
    return nearby
        .filter { place ->
            place.id !in rejectedIds && used.none { it.id == place.id || it.name.equals(place.name, ignoreCase = true) }
        }
        .minByOrNull { routeKm(listOfNotNull(unreachable, it, next)) }
}

private fun <T> combinations(items: List<T>, size: Int): List<List<T>> {
    if (size == 0) return listOf(emptyList())
    return items.indices.flatMap { index ->
        combinations(items.drop(index + 1), size - 1).map { rest -> listOf(items[index]) + rest }
    }
}

/** Half of the time spent walking at 4 km/h, on streets about 1.3 times longer than the straight line. */
private const val ROUTE_KM_PER_MINUTE = 0.5 * 4.0 / 60 / 1.3
