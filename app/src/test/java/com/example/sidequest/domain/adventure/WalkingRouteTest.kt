package com.example.sidequest.domain.adventure

import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WalkingRouteTest {
    private fun place(id: String, latitude: Double = 50.0, longitude: Double = 20.0) =
        QuestPlace(id, "Place $id", "Park", latitude, longitude, "https://www.openstreetmap.org/$id")

    private fun chapter(place: QuestPlace?) = AdventureChapter("Title", "Task", "Result", "Reason", place)

    @Test
    fun chaptersAtOnePlaceShareAStop() {
        val (a, b) = place("a") to place("b", latitude = 50.01)
        assertEquals(
            listOf(RouteStop(a, listOf(0, 1)), RouteStop(b, listOf(2))),
            listOf(chapter(a), chapter(a.copy(fact = "Known since then.")), chapter(b)).routeStops,
        )
        assertEquals(listOf(a, b, a), listOf(chapter(a), chapter(b), chapter(a)).stops)
        // Adventures from before the map have no places.
        assertEquals(emptyList<QuestPlace>(), listOf(chapter(null), chapter(null)).stops)
    }

    @Test
    fun walkingTimeCountsTheStreetsAroundTheStraightLine() {
        assertEquals(0, walkingMinutes(0.0))
        assertEquals(20, walkingMinutes(1.0))
        assertEquals(2, walkingMinutes(0.1))
    }

    @Test
    fun directionsFollowTheCompass() {
        val here = place("here")
        fun to(north: Double, east: Double) = directionTo(here, place("there", 50.0 + north, 20.0 + east))
        assertEquals(CompassDirection.NORTH, to(north = 0.01, east = 0.0))
        assertEquals(CompassDirection.NORTH, to(north = 0.01, east = -0.003))
        assertEquals(CompassDirection.EAST, to(north = 0.0, east = 0.01))
        assertEquals(CompassDirection.SOUTH, to(north = -0.01, east = 0.0))
        assertEquals(CompassDirection.WEST, to(north = 0.0, east = -0.01))
        // At this latitude a degree to the east is much shorter than one to the north.
        assertEquals(CompassDirection.NORTH_EAST, to(north = 0.01, east = 0.0155))
        assertEquals(CompassDirection.SOUTH_WEST, to(north = -0.01, east = -0.0155))
        val fiji = place("fiji", latitude = -17.0, longitude = 179.99)
        assertEquals(CompassDirection.EAST, directionTo(fiji, place("next", latitude = -17.0, longitude = -179.99)))
    }

    @Test
    fun theSketchKeepsNorthUpAndOneScale() {
        val stops = listOf(place("a"), place("b", latitude = 50.01), place("c", latitude = 50.01, longitude = 20.0155))
        val (a, b, c) = sketchPoints(stops, width = 100f, height = 200f, minGap = 10f)
        assertEquals(a.x, b.x, 0.01f)
        assertEquals(b.y, c.y, 0.01f)
        assertTrue(a.y > b.y)
        assertTrue(c.x > b.x)
        // Both legs are equally long, so the narrow side decides and the rest is centred.
        assertEquals(c.x - b.x, a.y - b.y, 1.5f)
        assertEquals(200f, a.y + b.y, 0.01f)
    }

    @Test
    fun closeStopsStayReadableAndInsideTheSketch() {
        val far = place("far", latitude = 50.03, longitude = 20.02)
        val shapes = listOf(
            listOf(place("a"), place("b", latitude = 50.0005), far),
            listOf(place("a"), place("b"), place("c")),
            listOf(place("a"), far, place("b", latitude = 50.0301, longitude = 20.0201)),
        )
        shapes.forEach { stops ->
            val points = sketchPoints(stops, width = 90f, height = 100f, minGap = 28f)
            assertTrue("$points", points.all { it.x in 0f..90f && it.y in 0f..100f })
            points.forEachIndexed { index, point ->
                points.drop(index + 1).forEach { assertTrue("$points", hypot(it.x - point.x, it.y - point.y) > 22f) }
            }
        }
        val (first, _, last) = sketchPoints(listOf(place("a"), far, place("a")), 90f, 100f, 28f)
        assertEquals(first, last)
    }
}
