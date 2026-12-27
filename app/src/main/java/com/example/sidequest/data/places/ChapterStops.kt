package com.example.sidequest.data.places

import com.example.sidequest.domain.adventure.QuestCity
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.STREET_KM_PER_STRAIGHT_KM
import com.example.sidequest.domain.adventure.WALKING_KM_PER_HOUR
import com.example.sidequest.domain.adventure.distanceKm
import com.example.sidequest.domain.adventure.isForDaylightOnly
import com.example.sidequest.domain.adventure.isOftenDark
import com.example.sidequest.domain.adventure.isOrdinaryStop
import com.example.sidequest.domain.adventure.isSamePlaceAs
import com.example.sidequest.domain.adventure.plainName
import com.example.sidequest.domain.adventure.isSight
import com.example.sidequest.domain.adventure.routeKm
import kotlin.random.Random

/**
 * Up to three different stops whose walk fits the available time; with nothing close enough together the adventure
 * gets fewer stops rather than a longer walk. Among the routes that fit, the ones with the fewest places from
 * [earlierStops] win, and a place that was used twice counts twice. Then the ones with the most [notable] places win,
 * where there is something to tell or to show. Between equals it is random, but from the half that starts closer to
 * [origin], because the way to the first stop is a walk too.
 *
 * Two stops a short walk apart are better than three side by side, so neighbours are used only when the map has
 * nothing else. When it is [dark], viewpoints are left out and as few stops as possible are parks. At most one stop
 * is a sight whenever that leaves a choice.
 *
 * The places in [wanted] answer the player's interests. Every route then has at least one of them, and as many as
 * possible, preferably of different kinds and not visited before.
 */
internal fun pickStops(
    origin: QuestCity,
    nearby: List<QuestPlace>,
    durationMinutes: Int,
    random: Random = Random.Default,
    dark: Boolean = false,
    earlierStops: List<QuestPlace> = emptyList(),
    wanted: List<QuestPlace> = emptyList(),
    notable: Map<String, Int> = emptyMap(),
): List<QuestPlace> {
    require(nearby.isNotEmpty() || wanted.isNotEmpty())
    val wantedIds = wanted.map { it.id }.toSet()
    // The map may have the same beach among the ordinary stops, or as several objects.
    val wantedNames = wanted.map { it.name.lowercase() }.toSet()
    val others = nearby.filterNot { it.id in wantedIds || it.name.lowercase() in wantedNames }
    val places = (wanted.distinctBy { it.plainName } + others.filterNot { dark && it.isForDaylightOnly })
        .ifEmpty { nearby }
    val maxKm = walkKm(durationMinutes)
    val visits = places.associate { place -> place.id to earlierStops.count { it.isSamePlaceAs(place) } }
    fun visits(stops: List<QuestPlace>) = stops.sumOf { visits.getValue(it.id) }
    fun answersInterests(stops: List<QuestPlace>) = wantedIds.isEmpty() || stops.any { it.id in wantedIds }
    // Two new places for the player's interests are worth more than three that were all visited before.
    fun interest(stops: List<QuestPlace>): Int {
        val matching = stops.filter { it.id in wantedIds }
        return 4 * matching.size + matching.distinctBy { it.category }.size - 2 * visits(stops)
    }
    fun best(routes: List<List<QuestPlace>>): List<QuestPlace> {
        val mostInteresting = when {
            wantedIds.isEmpty() -> routes
            else -> routes.maxOf(::interest).let { most -> routes.filter { interest(it) == most } }
        }
        fun List<QuestPlace>.others() = filterNot { it.id in wantedIds }
        val fewestDark = mostInteresting.minOf { stops -> stops.others().count { it.isOftenDark } }
        val lit = mostInteresting.filter { stops -> !dark || stops.others().count { it.isOftenDark } == fewestDark }
        val varied = lit.filter { stops -> stops.others().count { it.isSight } <= 1 }.ifEmpty { lit }
        val fewestVisits = varied.minOf(::visits)
        val fresh = varied.filter { visits(it) == fewestVisits }
        fun toTell(stops: List<QuestPlace>) = stops.sumOf { notable[it.id] ?: 0 }
        val mostToTell = fresh.maxOf(::toTell)
        val best = fresh.filter { toTell(it) == mostToTell }
        return best.sortedBy { stops -> stops.minOf(origin::kmTo) }.take((best.size + 1) / 2).random(random)
    }
    for (minKm in listOf(MIN_STOP_DISTANCE_KM, 0.0)) {
        val bySize = (minOf(3, places.size) downTo 2).asSequence().map { size ->
            combinations(places, size).filter { stops ->
                // Cheapest first: a large city has thousands of combinations.
                answersInterests(stops) && combinations(stops, 2).all { (a, b) -> a.kmTo(b) in minKm..maxKm } &&
                    routeKm(chapterOrder(origin, stops).distinct()) <= maxKm
            }
        }.filter { it.isNotEmpty() }
        // Three stops are better than two, but two beaches are better than one with two squares beside it.
        val routes = if (wantedIds.isEmpty()) bySize.firstOrNull() else bySize.maxByOrNull { it.maxOf(::interest) }
        if (routes != null) return best(routes)
    }
    val single = when {
        wantedIds.isEmpty() -> places.filterNot { it.isSight }.ifEmpty { places }
        else -> places.filter { it.id in wantedIds }
    }
    return best(single.map { listOf(it) })
}

/**
 * Where to walk for the player's interests: near the centre if possible, and rather where several of the [wanted]
 * places lie within one walk than at a lonely one. [wanted] starts with the best matches. The places around the one
 * chosen, itself included, are returned. Earlier stops are avoided, and between similar choices it is random.
 */
internal fun interestArea(
    city: QuestCity,
    wanted: List<QuestPlace>,
    durationMinutes: Int,
    earlierStops: List<QuestPlace> = emptyList(),
    random: Random = Random.Default,
): List<QuestPlace> {
    if (wanted.isEmpty()) return emptyList()
    val maxKm = walkKm(durationMinutes)
    val areas = wanted.mapIndexed { rank, place ->
        val area = wanted.filter { it.kmTo(place) <= maxKm }.sortedBy { it.kmTo(place) }.take(MAX_INTEREST_PLACES)
        val company = area.distinctBy { it.plainName }.size.coerceAtMost(3) - 1
        val visits = earlierStops.count { it.isSamePlaceAs(place) }
        area to city.kmTo(place) + RANK_KM * rank + VISIT_KM * visits - COMPANY_KM * company
    }
    val best = areas.minOf { it.second }
    return areas.filter { it.second <= best + SIMILAR_KM }.random(random).first
}

/** The straight line that fits a walk of this length. */
private fun walkKm(durationMinutes: Int): Double = durationMinutes * ROUTE_KM_PER_MINUTE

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
 * go first and viewpoints are left out. Among places that need about the same walk, a [notable] one wins, see
 * [pickStops]. If that one is in [earlierStops], a new place is taken instead, unless it is much farther. Null when
 * nothing else is mapped nearby.
 */
internal fun pickReplacement(
    unreachable: QuestPlace,
    next: QuestPlace?,
    nearby: List<QuestPlace>,
    inAdventure: Collection<QuestPlace>,
    rejectedIds: Set<String>,
    dark: Boolean = false,
    notable: Map<String, Int> = emptyMap(),
    earlierStops: List<QuestPlace> = emptyList(),
): QuestPlace? {
    val used = inAdventure + unreachable
    val free = nearby.filter { place ->
        place.id !in rejectedIds &&
            used.none { it.id == place.id || it.name.equals(place.name, ignoreCase = true) } &&
            !(dark && place.isForDaylightOnly) &&
            (!place.isSight || place.kmTo(unreachable) >= MIN_STOP_DISTANCE_KM)
    }
    // Someone who came for the sea gets another beach rather than a square.
    val sameKind = free.filter { it.category == unreachable.category && !unreachable.isOrdinaryStop }
    val choices = listOf(sameKind) + listOf(free.filterNot { dark && it.isOftenDark }, free).flatMap { places ->
        listOf(places.filterNot { it.isSight }, places)
    }
    val walks = choices.firstOrNull { it.isNotEmpty() }?.map { it to routeKm(listOfNotNull(unreachable, it, next)) } ?: return null
    val shortest = walks.minOf { it.second }
    val best = compareBy<Pair<QuestPlace, Double>>({ (place, _) -> -(notable[place.id] ?: 0) }, { (_, km) -> km })
    val usual = walks.filter { it.second <= shortest + SMALL_DETOUR_KM }.minWith(best).first
    fun QuestPlace.isNew() = earlierStops.none { it.isSamePlaceAs(this) }
    if (usual.isNew()) return usual
    return walks.filter { (place, km) -> km <= shortest + NEW_PLACE_DETOUR_KM && place.isNew() }.minWithOrNull(best)?.first ?: usual
}

internal fun QuestCity.kmTo(place: QuestPlace): Double =
    distanceKm(latitude, longitude, place.latitude, place.longitude)

private fun QuestPlace.kmTo(other: QuestPlace): Double =
    distanceKm(latitude, longitude, other.latitude, other.longitude)

private fun <T> combinations(items: List<T>, size: Int): List<List<T>> {
    if (size == 0) return listOf(emptyList())
    return items.indices.flatMap { index ->
        combinations(items.drop(index + 1), size - 1).map { rest -> listOf(items[index]) + rest }
    }
}

/** Half of the time is for walking. */
private const val ROUTE_KM_PER_MINUTE = 0.5 * WALKING_KM_PER_HOUR / 60 / STREET_KM_PER_STRAIGHT_KM
private const val MIN_STOP_DISTANCE_KM = 0.1
private const val MAX_INTEREST_PLACES = 15

/** What a worse match, an earlier visit and a second place within the same walk are worth, in km from the centre. */
private const val RANK_KM = 0.3
private const val VISIT_KM = 3.0
private const val COMPANY_KM = 1.5
private const val SIMILAR_KM = 1.0

/** What a better place is worth to a player who has just found the way blocked: about five minutes of walking. */
private const val SMALL_DETOUR_KM = 0.25

/** And what a place is worth that no earlier adventure led to: at most ten minutes in all. */
private const val NEW_PLACE_DETOUR_KM = 0.5
