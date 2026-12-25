package com.example.sidequest.feature.quest

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.sidequest.R
import com.example.sidequest.domain.adventure.AdventureChapter
import com.example.sidequest.domain.adventure.CompassDirection
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.RouteStop
import com.example.sidequest.domain.adventure.directionTo
import com.example.sidequest.domain.adventure.routeKm
import com.example.sidequest.domain.adventure.routeStops
import com.example.sidequest.domain.adventure.sketchPoints
import com.example.sidequest.domain.adventure.stops
import com.example.sidequest.domain.adventure.walkingMinutes
import java.util.Locale

/** How far the player has come; null before the start, when no stop differs from the others. */
internal data class RouteProgress(val completedChapters: Int, val walking: Boolean)

private enum class StopState { PLANNED, DONE, CURRENT, AHEAD }

/**
 * The walk at a glance, drawn on the phone itself, so it needs no map service and no internet. Nothing when there is
 * only one place to go.
 */
@Composable
internal fun RouteCard(chapters: List<AdventureChapter>, progress: RouteProgress? = null) {
    val stops = remember(chapters) { chapters.routeStops }
    if (stops.size < 2) return
    val states = stops.map { it.state(progress) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text(
                    text = stringResource(R.string.route_title),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                val km = routeKm(stops.map { it.place })
                Text(
                    text = stringResource(R.string.route_length, distanceText(km), walkingMinutes(km)),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            // Next to large text there is no room for a drawing.
            if (LocalDensity.current.fontScale > 1.3f) {
                RouteSketch(stops, states, Modifier.fillMaxWidth().height(160.dp))
                Column(Modifier.fillMaxWidth()) { StopList(stops, states) }
            } else {
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    RouteSketch(stops, states, Modifier.weight(0.42f).heightIn(min = 132.dp).fillMaxHeight())
                    Column(Modifier.weight(0.58f)) { StopList(stops, states) }
                }
            }
            if (progress?.walking != false) {
                val ahead = chapters.drop(progress?.completedChapters ?: 0).stops
                if (ahead.size > 1) {
                    Column {
                        Text(
                            text = stringResource(R.string.route_note),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        WholeRouteLink(ahead)
                    }
                }
            }
        }
    }
}

private fun RouteStop.state(progress: RouteProgress?): StopState = when {
    progress == null -> StopState.PLANNED
    chapters.last() < progress.completedChapters -> StopState.DONE
    progress.walking && chapters.first() <= progress.completedChapters -> StopState.CURRENT
    else -> StopState.AHEAD
}

private val RouteStop.label: String
    get() = if (chapters.size == 1) "${chapters.first() + 1}" else "${chapters.first() + 1}–${chapters.last() + 1}"

@Composable
private fun ColumnScope.StopList(stops: List<RouteStop>, states: List<StopState>) {
    val pins = rememberPins()
    val line = MaterialTheme.colorScheme.outline
    stops.forEachIndexed { index, stop ->
        if (index > 0) {
            val km = routeKm(listOf(stops[index - 1].place, stop.place))
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Canvas(Modifier.width(PIN_SIZE).fillMaxHeight()) {
                    drawLeg(Offset(center.x, 0f), Offset(center.x, size.height), line, walked = states[index].isReached)
                }
                Text(
                    text = stringResource(R.string.route_leg, distanceText(km), walkingMinutes(km)),
                    modifier = Modifier.padding(vertical = 6.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        val spokenLabel = when (states[index]) {
            StopState.DONE -> stringResource(R.string.route_stop_done, stop.label)
            StopState.CURRENT -> stringResource(R.string.route_stop_current, stop.label)
            else -> stop.label
        }
        Row(
            modifier = Modifier.height(IntrinsicSize.Min).semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val walkedOn = states.getOrNull(index + 1)?.isReached
            Canvas(Modifier.width(PIN_SIZE).heightIn(min = PIN_SIZE).fillMaxHeight().semantics { contentDescription = spokenLabel }) {
                val pin = Offset(center.x, PIN_SIZE.toPx() / 2)
                // A long name takes several lines, and the way goes on next to them.
                if (walkedOn != null) drawLeg(pin, Offset(center.x, size.height), line, walkedOn)
                with(pins) { drawPin(pin, stop.label, states[index]) }
            }
            Text(
                text = stop.place.name,
                modifier = Modifier.padding(top = 1.dp),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (states[index] == StopState.CURRENT) FontWeight.Bold else null,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val StopState.isReached: Boolean get() = this == StopState.DONE || this == StopState.CURRENT

/** The list next to it says the same in words, so a screen reader skips the drawing. */
@Composable
private fun RouteSketch(stops: List<RouteStop>, states: List<StopState>, modifier: Modifier) {
    val pins = rememberPins()
    val grid = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val line = MaterialTheme.colorScheme.outline
    val compass = MaterialTheme.colorScheme.onSurfaceVariant
    val north = stringResource(R.string.route_north)
    Canvas(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        val margin = PIN_SIZE.toPx()
        val points = sketchPoints(
            stops.map { it.place }, size.width - 2 * margin, size.height - 2 * margin, minGap = PIN_SIZE.toPx() * 1.3f,
        ).map { Offset(it.x + margin, it.y + margin) }

        val step = 28.dp.toPx()
        var at = step / 2
        while (at < maxOf(size.width, size.height)) {
            if (at < size.width) drawLine(grid, Offset(at, 0f), Offset(at, size.height), 1.dp.toPx())
            if (at < size.height) drawLine(grid, Offset(0f, at), Offset(size.width, at), 1.dp.toPx())
            at += step
        }
        // North goes to the corner that is farthest from the walk.
        val corner = 18.dp.toPx()
        val corners = listOf(size.width - corner, corner).flatMap { x -> listOf(corner, size.height - corner).map { Offset(x, it) } }
        with(pins) { drawNorth(corners.maxBy { c -> points.minOf { (it - c).getDistance() } }, north, compass) }

        points.zipWithNext().forEachIndexed { index, (from, to) -> drawLeg(from, to, line, walked = states[index + 1].isReached) }
        // The current stop is drawn last, on top of a place that comes back in a later chapter.
        points.indices.sortedBy { states[it] == StopState.CURRENT }.forEach { index ->
            with(pins) { drawPin(points[index], stops[index].label, states[index]) }
        }
    }
}

private fun DrawScope.drawLeg(from: Offset, to: Offset, color: Color, walked: Boolean) {
    val dots = if (walked) null else PathEffect.dashPathEffect(floatArrayOf(0.1f, 6.dp.toPx()))
    drawLine(color, from, to, strokeWidth = (if (walked) 2.5.dp else 3.dp).toPx(), cap = StrokeCap.Round, pathEffect = dots)
}

private class Pins(
    private val measurer: TextMeasurer,
    private val planned: Pair<Color, Color>,
    private val done: Pair<Color, Color>,
    private val ahead: Pair<Color, Color>,
    private val outline: Color,
) {
    fun DrawScope.drawPin(center: Offset, label: String, state: StopState) {
        val radius = PIN_SIZE.toPx() / 2
        val (fill, text) = when (state) {
            StopState.PLANNED, StopState.CURRENT -> planned
            StopState.DONE -> done
            StopState.AHEAD -> ahead
        }
        if (state == StopState.CURRENT) drawCircle(fill.copy(alpha = 0.3f), radius * 1.45f, center)
        drawCircle(fill, radius, center)
        if (state == StopState.AHEAD) drawCircle(outline, radius - 0.75.dp.toPx(), center, style = Stroke(1.5.dp.toPx()))
        drawLabel(label, center, text, if (label.length > 1) 10.dp else 13.dp)
    }

    fun DrawScope.drawNorth(center: Offset, label: String, color: Color) {
        val arrow = 4.dp.toPx()
        val top = center.y - 11.dp.toPx()
        drawPath(
            Path().apply {
                moveTo(center.x, top)
                lineTo(center.x + arrow, top + arrow * 1.8f)
                lineTo(center.x - arrow, top + arrow * 1.8f)
                close()
            },
            color,
        )
        drawLabel(label, center + Offset(0f, 4.dp.toPx()), color, 11.dp)
    }

    /** Sized in dp: a number has to fit its circle at any text size; the list repeats it in the player's size. */
    private fun DrawScope.drawLabel(label: String, center: Offset, color: Color, size: Dp) {
        val layout = measurer.measure(label, TextStyle(color = color, fontSize = size.toSp(), fontWeight = FontWeight.Bold))
        drawText(layout, topLeft = center - Offset(layout.size.width / 2f, layout.size.height / 2f))
    }
}

@Composable
private fun rememberPins(): Pins {
    val measurer = rememberTextMeasurer()
    val colors = MaterialTheme.colorScheme
    return remember(measurer, colors) {
        Pins(
            measurer = measurer,
            planned = colors.primary to colors.onPrimary,
            done = colors.secondary to colors.onSecondary,
            ahead = colors.surface to colors.onSurface,
            outline = colors.outline,
        )
    }
}

private val PIN_SIZE = 22.dp

/** Rounded down, because the straight line is the least the player will walk. */
@Composable
internal fun distanceText(km: Double): String {
    val metres = ((km * 1_000).toInt() / 50 * 50).coerceAtLeast(50)
    return if (metres < 1_000) {
        stringResource(R.string.distance_m, metres)
    } else {
        stringResource(R.string.distance_km, String.format(Locale.getDefault(), "%.1f", metres / 100 / 10.0))
    }
}

/** Which way to set off from the stop that is done; null when the next chapter happens at the same place. */
@Composable
internal fun wayFrom(previous: QuestPlace?, place: QuestPlace): String? {
    if (previous == null || previous.id == place.id) return null
    val km = routeKm(listOf(previous, place))
    val direction = when (directionTo(previous, place)) {
        CompassDirection.NORTH -> R.string.direction_north
        CompassDirection.NORTH_EAST -> R.string.direction_north_east
        CompassDirection.EAST -> R.string.direction_east
        CompassDirection.SOUTH_EAST -> R.string.direction_south_east
        CompassDirection.SOUTH -> R.string.direction_south
        CompassDirection.SOUTH_WEST -> R.string.direction_south_west
        CompassDirection.WEST -> R.string.direction_west
        CompassDirection.NORTH_WEST -> R.string.direction_north_west
    }
    return stringResource(R.string.way_from_last_stop, stringResource(direction), distanceText(km), walkingMinutes(km))
}
