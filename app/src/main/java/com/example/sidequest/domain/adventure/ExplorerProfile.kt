package com.example.sidequest.domain.adventure

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.Locale

data class ExplorerProfile(
    val player: PlayerProgress,
    val completedQuests: Int,
    val totalAdventures: Int,
    val completedMissions: Int,
    val discoveries: Int,
    val artifacts: Int,
    val achievements: Set<Achievement>,
    /** Weeks in a row, up to this week or the last one, with at least one completed adventure. */
    val weeklyStreak: Int = 0,
) {
    companion object {
        fun fromQuests(
            quests: List<QuestProgress>,
            now: Long = System.currentTimeMillis(),
            zone: ZoneId = ZoneId.systemDefault(),
        ): ExplorerProfile {
            val completed = quests.filter(QuestProgress::isComplete)
            val completedQuests = completed.size
            val completedMissions = quests.sumOf(QuestProgress::completedChapters)
            val discoveries = quests.sumOf { it.discoveries.size }
            val artifacts = quests.sumOf { quest ->
                quest.artifacts.count { it.chapterIndex < quest.completedChapters }
            }
            val cities = distinctCities(completed)
            val weeks = WeeklyStreak.weeksWithCompletions(completed.mapNotNull { it.completedAtEpochMillis }, zone)
            val achievements = buildSet {
                if (completedQuests >= 1) add(Achievement.FIRST_QUEST)
                if (completedQuests >= 3) add(Achievement.THREE_QUESTS)
                if (discoveries >= 5) add(Achievement.FIVE_DISCOVERIES)
                if (artifacts >= 1) add(Achievement.FIRST_PHOTO)
                if (cities >= 3) add(Achievement.THREE_CITIES)
                if (WeeklyStreak.longest(weeks) >= 3) add(Achievement.THREE_WEEK_STREAK)
                if (artifacts >= 5) add(Achievement.FIVE_PHOTOS)
                if (completedQuests >= 10) add(Achievement.TEN_QUESTS)
            }
            return ExplorerProfile(
                player = PlayerProgress.fromCompletedChapters(completedMissions.toLong()),
                completedQuests = completedQuests,
                totalAdventures = quests.size,
                completedMissions = completedMissions,
                discoveries = discoveries,
                artifacts = artifacts,
                achievements = achievements,
                weeklyStreak = WeeklyStreak.current(weeks, now, zone),
            )
        }

        /**
         * Names decide, except between alphabets: after a change of the app language "Гданьск" is still "Gdańsk",
         * so a city that has no name in the other alphabet yet takes the one used for a visit to the same area.
         */
        private fun distinctCities(completed: List<QuestProgress>): Int {
            val cities = mutableListOf<MutableList<CityVisit>>()
            completed.forEach { quest ->
                val name = quest.adventure.cityName?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
                    ?: return@forEach
                val visit = CityVisit(name, quest.adventure.chapters.stops.firstOrNull())
                val known = cities.firstOrNull { visits -> visits.any { it.name == name } }
                    ?: cities.firstOrNull(visit::isTranslationIn)
                if (known != null) known += visit else cities += mutableListOf(visit)
            }
            return cities.size
        }

        private class CityVisit(val name: String, val place: QuestPlace?) {
            fun isTranslationIn(city: List<CityVisit>): Boolean = place != null &&
                city.none { it.name.isCyrillic() == name.isCyrillic() } &&
                city.any { it.place != null && routeKm(listOf(place, it.place)) <= SAME_CITY_KM }
        }

        /** Stops lie within 2 km of the city's reference point. */
        private const val SAME_CITY_KM = 4.0
    }
}

/** Listed in the order the profile shows them. */
enum class Achievement {
    FIRST_QUEST,
    THREE_QUESTS,
    FIVE_DISCOVERIES,
    FIRST_PHOTO,
    THREE_CITIES,
    THREE_WEEK_STREAK,
    FIVE_PHOTOS,
    TEN_QUESTS,
}

/** Streaks count Monday-to-Sunday weeks in the player's time zone. */
internal object WeeklyStreak {
    /** Each week with a completion, as the epoch day of its Monday, in ascending order. */
    fun weeksWithCompletions(completedAtEpochMillis: List<Long>, zone: ZoneId): List<Long> =
        completedAtEpochMillis.map { weekOf(it, zone) }.distinct().sorted()

    fun longest(weeks: List<Long>): Int {
        var longest = 0
        var run = 0
        var previous: Long? = null
        for (week in weeks) {
            run = if (previous != null && week - previous == DAYS_PER_WEEK) run + 1 else 1
            longest = maxOf(longest, run)
            previous = week
        }
        return longest
    }

    /** A streak stays alive through the current week, so it is not lost before the player had a chance to play. */
    fun current(weeks: List<Long>, now: Long, zone: ZoneId): Int {
        val played = weeks.toSet()
        val thisWeek = weekOf(now, zone)
        var week = if (thisWeek in played) thisWeek else thisWeek - DAYS_PER_WEEK
        var streak = 0
        while (week in played) {
            streak++
            week -= DAYS_PER_WEEK
        }
        return streak
    }

    private fun weekOf(epochMillis: Long, zone: ZoneId): Long =
        Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
            .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            .toEpochDay()

    private const val DAYS_PER_WEEK = 7L
}
