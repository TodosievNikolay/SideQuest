package com.example.sidequest.data.places

import com.example.sidequest.domain.adventure.QuestCity
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.distanceKm
import com.example.sidequest.domain.adventure.isForDaylightOnly
import com.example.sidequest.domain.adventure.isOftenDark
import com.example.sidequest.domain.adventure.isSamePlaceAs
import com.example.sidequest.domain.adventure.isSight
import com.example.sidequest.domain.adventure.routeKm
import kotlin.random.Random

/**
 * Up to three different stops whose walk fits the available time; with nothing close enough together the adventure
 * gets fewer stops rather than a longer walk. Among the routes that fit, the ones with the fewest places from
 * [earlierStops] win, and a place that was used twice counts twice. Between equals it is random, but from the half
 * that starts closer to [origin], because the way to the first stop is a walk too.
 *
 * Two stops a short walk apart are better than three side by side, so neighbours are used only when the map has
 * nothing else. When it is [dark], viewpoints are left out and as few stops as possible are parks. At most one stop
 * is a sight whenever that leaves a choice.
 */
internal fun pickStops(
    origin: QuestCity,
    nearby: List<QuestPlace>,
    durationMinutes: Int,
    random: Random = Random.Default,
    dark: Boolean = false,
    earlierStops: List<QuestPlace> = emptyList(),
): List<QuestPlace> {
    require(nearby.isNotEmpty())
    val places = nearby.filterNot { dark && it.isForDaylightOnly }.ifEmpty { nearby }
    val maxKm = durationMinutes * ROUTE_KM_PER_MINUTE
    val visits = places.associate { place -> place.id to earlierStops.count { it.isSamePlaceAs(place) } }
    fun visits(stops: List<QuestPlace>) = stops.sumOf { visits.getValue(it.id) }
    fun best(routes: List<List<QuestPlace>>): List<QuestPlace> {
        val fewestDark = routes.minOf { stops -> stops.count { it.isOftenDark } }
        val lit = routes.filter { stops -> !dark || stops.count { it.isOftenDark } == fewestDark }
        val varied = lit.filter { stops -> stops.count { it.isSight } <= 1 }.ifEmpty { lit }
        val fewestVisits = varied.minOf(::visits)
        val fresh = varied.filter { visits(it) == fewestVisits }
        return fresh.sortedBy { stops -> stops.minOf(origin::kmTo) }.take((fresh.size + 1) / 2).random(random)
    }
    for (minKm in listOf(MIN_STOP_DISTANCE_KM, 0.0)) {
        for (size in minOf(3, places.size) downTo 2) {
            val routes = combinations(places, size).filter { stops ->
                // Cheapest first: a large city has thousands of combinations.
                combinations(stops, 2).all { (a, b) -> a.kmTo(b) in minKm..maxKm } &&
                    routeKm(chapterOrder(origin, stops).distinct()) <= maxKm
            }
            if (routes.isNotEmpty()) return best(routes)
        }
    }
    return best(places.filterNot { it.isSight }.ifEmpty { places }.map { listOf(it) })
}

/** Smallest straight-line total from the search point. Street access is up to the maps app. */
internal fun chapterOrder(origin: QuestCity, stops: List<QuestPlace>): List<QuestPlace> {
    require(stops.size in 1..3)
    if (stops.size == 1) return List(3) { stops.first() }
    if (stops.size == 2) {
        val ordered = stops.sortedBy(origin::kmTo)
        // Keep the finale at the second stop rather than sending the player back to the first.
        return ordered + ordered.last()
    }
    val (a, b, c) = stops
    return listOf(
        listOf(a, b, c), listOf(a, c, b), listOf(b, a, c),
        listOf(b, c, a), listOf(c, a, b), listOf(c, b, a),
    ).minBy { order -> origin.kmTo(order.first()) + routeKm(order) }
}

/**
 * The stop that replaces one the player can't reach: the shortest detour from there to [next], or simply the
 * closest one when no other stop follows. A sight is offered only when no park, square or fountain is left, and never
 * one right beside the stop the player can't reach: it is probably closed off as well. When it is [dark], lit places
 * go first and viewpoints are left out. Null when nothing else is mapped nearby.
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
        place.id !in rejectedIds &&
            used.none { it.id == place.id || it.name.equals(place.name, ignoreCase = true) } &&
            !(dark && place.isForDaylightOnly) &&
            (!place.isSight || place.kmTo(unreachable) >= MIN_STOP_DISTANCE_KM)
    }
    val choices = listOf(free.filterNot { dark && it.isOftenDark }, free).flatMap { places ->
        listOf(places.filterNot { it.isSight }, places)
    }
    return choices.firstOrNull { it.isNotEmpty() }?.minBy { routeKm(listOfNotNull(unreachable, it, next)) }
}

private fun QuestCity.kmTo(place: QuestPlace): Double =
    distanceKm(latitude, longitude, place.latitude, place.longitude)

private fun QuestPlace.kmTo(other: QuestPlace): Double =
    distanceKm(latitude, longitude, other.latitude, other.longitude)

private fun <T> combinations(items: List<T>, size: Int): List<List<T>> {
    if (size == 0) return listOf(emptyList())
    return items.indices.flatMap { index ->
        combinations(items.drop(index + 1), size - 1).map { rest -> listOf(items[index]) + rest }
    }
}

/** Half of the time spent walking at 4 km/h, on streets about 1.3 times longer than the straight line. */
private const val ROUTE_KM_PER_MINUTE = 0.5 * 4.0 / 60 / 1.3
private const val MIN_STOP_DISTANCE_KM = 0.1
