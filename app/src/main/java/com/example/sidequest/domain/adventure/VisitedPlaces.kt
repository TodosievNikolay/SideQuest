package com.example.sidequest.domain.adventure

import java.util.Locale

/** What one adventure left at a place; it may have spent two chapters there. */
data class PlaceVisit(
    val questId: String,
    val adventureTitle: String,
    val notes: List<String>,
    val photos: List<QuestArtifact>,
    val atEpochMillis: Long?,
)

/** A place where the player completed a chapter, however many adventures led there. The latest visit comes first. */
data class VisitedPlace(val place: QuestPlace, val visits: List<PlaceVisit>)

/** [cityName] is null only for adventures from before the app knew cities. */
data class CityPlaces(val cityName: String?, val places: List<VisitedPlace>)

/** The time by which the journal orders and dates an adventure. */
val QuestProgress.lastEventEpochMillis: Long?
    get() = completedAtEpochMillis ?: abandonedAtEpochMillis ?: startedAtEpochMillis

/** Every place the player has been to, by city; both start with the latest one. */
fun List<QuestProgress>.visitedPlaces(): List<CityPlaces> {
    val latestFirst = sortedByDescending { it.lastEventEpochMillis ?: 0L }
    val collection = PlaceCollection()
    latestFirst.forEach { quest ->
        val chapters = quest.adventure.chapters.take(quest.completedChapters).withIndex()
            .filter { (_, chapter) -> chapter.place?.isSettlementArea == false }
        chapters.groupBy { (_, chapter) -> collection.placeOf(checkNotNull(chapter.place), quest) }
            .forEach { (visited, here) ->
                val indices = here.map { it.index }
                visited.visits += PlaceVisit(
                    questId = quest.adventure.id,
                    adventureTitle = quest.adventure.title,
                    notes = quest.discoveries.filter { it.chapterIndex in indices }.sortedBy { it.chapterIndex }.map { it.text },
                    photos = quest.artifacts.filter { it.chapterIndex in indices }.sortedBy { it.chapterIndex },
                    atEpochMillis = quest.lastEventEpochMillis,
                )
            }
    }
    // A beach between two cities belongs to the one of its latest visit, so that it isn't counted twice.
    val byQuest = collection.places.groupBy { it.latestQuestId }
    return latestFirst.groupByCity().map { quests ->
        CityPlaces(quests.first().adventure.cityName?.trim()?.ifEmpty { null }, quests.flatMap { quest ->
            byQuest[quest.adventure.id].orEmpty().map(CollectedPlace::toVisitedPlace)
        })
    }.filter { it.places.isNotEmpty() }
}

private class CollectedPlace(first: QuestPlace, val latestQuestId: String) {
    val outlines = mutableListOf(first)
    val visits = mutableListOf<PlaceVisit>()

    /** Adventures from different versions know different things about a place; one with a photo shows the most. */
    fun toVisitedPlace(): VisitedPlace = VisitedPlace(
        place = outlines.firstOrNull { it.photo != null } ?: outlines.firstOrNull { it.fact != null } ?: outlines.first(),
        visits = visits,
    )
}

private class PlaceCollection {
    val places = mutableListOf<CollectedPlace>()
    // Only places with the same id or the same name can be one place, see [isSamePlaceAs].
    private val byId = mutableMapOf<String, CollectedPlace>()
    private val byName = mutableMapOf<String, MutableList<CollectedPlace>>()

    fun placeOf(place: QuestPlace, quest: QuestProgress): CollectedPlace {
        val sameName = byName.getOrPut(place.plainName) { mutableListOf() }
        val known = byId[place.id] ?: sameName.firstOrNull { known -> known.outlines.any(place::isSamePlaceAs) }
        val collected = known ?: CollectedPlace(place, quest.adventure.id).also { places += it }
        if (known != null) known.outlines += place
        if (collected !in sameName) sameName += collected
        byId[place.id] = collected
        return collected
    }
}

/**
 * Names decide, except between alphabets: after a change of the app language "Гданьск" is still "Gdańsk", so a city
 * that has no name in the other alphabet yet takes the one used for a visit to the same area. Adventures without a
 * city stay together at the end.
 */
internal fun List<QuestProgress>.groupByCity(): List<List<QuestProgress>> {
    val cities = mutableListOf<MutableList<CityVisit>>()
    val withoutCity = mutableListOf<QuestProgress>()
    forEach { quest ->
        val name = quest.adventure.cityName?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        if (name == null) {
            withoutCity += quest
            return@forEach
        }
        val visit = CityVisit(quest, name)
        val known = cities.firstOrNull { visits -> visits.any { it.name == name } }
            ?: cities.firstOrNull(visit::isTranslationIn)
        if (known != null) known += visit else cities += mutableListOf(visit)
    }
    return cities.map { visits -> visits.map { it.quest } } + listOf(withoutCity).filter { it.isNotEmpty() }
}

private class CityVisit(val quest: QuestProgress, val name: String) {
    val place: QuestPlace? = quest.adventure.chapters.stops.firstOrNull()

    fun isTranslationIn(city: List<CityVisit>): Boolean = place != null &&
        city.none { it.name.isCyrillic() == name.isCyrillic() } &&
        city.any { it.place != null && routeKm(listOf(place, it.place)) <= SAME_CITY_KM }
}

/** Stops lie within 2 km of the city's reference point. */
private const val SAME_CITY_KM = 4.0
