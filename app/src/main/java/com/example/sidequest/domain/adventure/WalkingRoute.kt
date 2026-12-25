package com.example.sidequest.domain.adventure

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** A stop of the walk with the chapters that happen there, counted from 0. */
data class RouteStop(val place: QuestPlace, val chapters: List<Int>)

/** The places of these chapters in visiting order, without staying at the same place twice in a row. */
val List<AdventureChapter>.routeStops: List<RouteStop>
    get() = foldIndexed(emptyList()) { index, stops, chapter ->
        val place = chapter.place
        val last = stops.lastOrNull()
        when {
            place == null -> stops
            last?.place?.id == place.id -> stops.dropLast(1) + last.copy(chapters = last.chapters + index)
            else -> stops + RouteStop(place, listOf(index))
        }
    }

val List<AdventureChapter>.stops: List<QuestPlace>
    get() = routeStops.map { it.place }

/** Straight-line kilometres from the first stop to the last; the walk itself is never shorter. */
fun routeKm(stops: List<QuestPlace>): Double =
    stops.zipWithNext { a, b -> distanceKm(a.latitude, a.longitude, b.latitude, b.longitude) }.sum()

/** A guess for a straight line of this length; rivers and railways can make it longer. */
fun walkingMinutes(straightKm: Double): Int = ceil(straightKm * STREET_KM_PER_STRAIGHT_KM / WALKING_KM_PER_HOUR * 60).toInt()

internal const val WALKING_KM_PER_HOUR = 4.0

/** Streets hardly ever lead straight to a place. */
internal const val STREET_KM_PER_STRAIGHT_KM = 1.3

enum class CompassDirection { NORTH, NORTH_EAST, EAST, SOUTH_EAST, SOUTH, SOUTH_WEST, WEST, NORTH_WEST }

fun directionTo(from: QuestPlace, to: QuestPlace): CompassDirection {
    val (east, south) = from.offsetKmTo(to)
    val degrees = (Math.toDegrees(atan2(east, -south)) + 360) % 360
    return CompassDirection.entries[(degrees / 45).roundToInt() % 8]
}

data class SketchPoint(val x: Float, val y: Float)

/**
 * Where the stops lie on a sketch of this size: north is up, and all distances have one scale. Only stops closer
 * than [minGap] are moved apart, so that their numbers stay readable.
 */
fun sketchPoints(stops: List<QuestPlace>, width: Float, height: Float, minGap: Float): List<SketchPoint> {
    if (stops.isEmpty()) return emptyList()
    val offsets = stops.map { stops.first().offsetKmTo(it) }
    val west = offsets.minOf { it.first }
    val north = offsets.minOf { it.second }
    val spanX = offsets.maxOf { it.first } - west
    val spanY = offsets.maxOf { it.second } - north
    val scale = listOfNotNull((width / spanX).takeIf { spanX > 0 }, (height / spanY).takeIf { spanY > 0 }).minOrNull() ?: 0.0
    val x = offsets.map { (width - spanX * scale) / 2 + (it.first - west) * scale }.toMutableList()
    val y = offsets.map { (height - spanY * scale) / 2 + (it.second - north) * scale }.toMutableList()
    repeat(SPREADING_ROUNDS) {
        for (a in stops.indices) for (b in a + 1 until stops.size) {
            if (stops[a].id == stops[b].id) continue
            val dx = x[b] - x[a]
            val dy = y[b] - y[a]
            val gap = hypot(dx, dy)
            if (gap >= minGap) continue
            val push = (minGap - gap) / 2
            val (towardsX, towardsY) = if (gap > 0) dx / gap to dy / gap else 1.0 to 0.0
            x[a] = (x[a] - towardsX * push).coerceIn(0.0, width.toDouble())
            y[a] = (y[a] - towardsY * push).coerceIn(0.0, height.toDouble())
            x[b] = (x[b] + towardsX * push).coerceIn(0.0, width.toDouble())
            y[b] = (y[b] + towardsY * push).coerceIn(0.0, height.toDouble())
        }
    }
    return stops.indices.map { SketchPoint(x[it].toFloat(), y[it].toFloat()) }
}

private const val SPREADING_ROUNDS = 20

/** Kilometres to the east and to the south, exact enough within a town. */
private fun QuestPlace.offsetKmTo(other: QuestPlace): Pair<Double, Double> {
    val longitudeDelta = (other.longitude - longitude + 540) % 360 - 180
    return longitudeDelta * KM_PER_DEGREE * cos(Math.toRadians(latitude)) to (latitude - other.latitude) * KM_PER_DEGREE
}

private const val KM_PER_DEGREE = 111.2

internal fun distanceKm(latitude: Double, longitude: Double, otherLatitude: Double, otherLongitude: Double): Double {
    val latitudeDelta = Math.toRadians(otherLatitude - latitude)
    val longitudeDelta = Math.toRadians(otherLongitude - longitude)
    val a = sin(latitudeDelta / 2) * sin(latitudeDelta / 2) +
        cos(Math.toRadians(latitude)) * cos(Math.toRadians(otherLatitude)) *
        sin(longitudeDelta / 2) * sin(longitudeDelta / 2)
    return 6_371.0 * 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
}
