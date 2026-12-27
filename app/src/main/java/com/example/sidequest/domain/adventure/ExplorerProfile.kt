package com.example.sidequest.domain.adventure

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

data class ExplorerProfile(
    val player: PlayerProgress,
    val completedQuests: Int,
    val totalAdventures: Int,
    val completedMissions: Int,
    val discoveries: Int,
    val artifacts: Int,
    /** Different places where a mission was completed, and how many kinds of them: parks, fountains, castles. */
    val places: Int,
    val placeKinds: Int,
    /** Cities with a completed adventure. */
    val cities: Int,
    /** Weeks in a row, up to this week or the last one, with at least one completed adventure. */
    val weeklyStreak: Int,
    val longestStreak: Int,
) {
    val achievements: Set<Achievement> =
        Achievement.entries.filter { (if (it == Achievement.THREE_WEEK_STREAK) longestStreak else progressTo(it)) >= it.goal }.toSet()

    /** How much of [Achievement.goal] is there. A streak that was broken starts again. */
    fun progressTo(achievement: Achievement): Int = when (achievement) {
        Achievement.FIRST_QUEST, Achievement.THREE_QUESTS, Achievement.TEN_QUESTS -> completedQuests
        Achievement.FIVE_DISCOVERIES -> discoveries
        Achievement.FIRST_PHOTO, Achievement.FIVE_PHOTOS -> artifacts
        Achievement.TEN_PLACES, Achievement.THIRTY_PLACES -> places
        Achievement.FIVE_KINDS -> placeKinds
        Achievement.THREE_CITIES -> cities
        Achievement.THREE_WEEK_STREAK -> weeklyStreak
    }

    companion object {
        fun fromQuests(
            quests: List<QuestProgress>,
            now: Long = System.currentTimeMillis(),
            zone: ZoneId = ZoneId.systemDefault(),
        ): ExplorerProfile {
            val completed = quests.filter(QuestProgress::isComplete)
            val completedMissions = quests.sumOf(QuestProgress::completedChapters)
            val visited = quests.visitedPlaces().flatMap { it.places }
            val weeks = WeeklyStreak.weeksWithCompletions(completed.mapNotNull { it.completedAtEpochMillis }, zone)
            return ExplorerProfile(
                player = PlayerProgress.fromCompletedChapters(completedMissions.toLong()),
                completedQuests = completed.size,
                totalAdventures = quests.size,
                completedMissions = completedMissions,
                discoveries = quests.sumOf { it.discoveries.size },
                artifacts = quests.sumOf { quest -> quest.artifacts.count { it.chapterIndex < quest.completedChapters } },
                places = visited.size,
                placeKinds = visited.distinctBy { it.place.category }.size,
                cities = completed.groupByCity().count { !it.first().adventure.cityName.isNullOrBlank() },
                weeklyStreak = WeeklyStreak.current(weeks, now, zone),
                longestStreak = WeeklyStreak.longest(weeks),
            )
        }
    }
}

/** Listed in the order the profile shows them. */
enum class Achievement(val goal: Int) {
    FIRST_QUEST(1),
    THREE_QUESTS(3),
    FIVE_DISCOVERIES(5),
    FIRST_PHOTO(1),
    TEN_PLACES(10),
    FIVE_KINDS(5),
    THREE_CITIES(3),
    THREE_WEEK_STREAK(3),
    FIVE_PHOTOS(5),
    TEN_QUESTS(10),
    THIRTY_PLACES(30),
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
