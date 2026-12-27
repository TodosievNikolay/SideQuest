package com.example.sidequest.domain.adventure

import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExplorerProfileTest {
    private val zone = ZoneId.of("Europe/Warsaw")

    // Monday 7 December 2026 is the start of "this week" in these tests.
    private val now = at(2026, 12, 9, 18)

    @Test
    fun streakCountsMondayToSundayWeeksAndSurvivesTheCurrentWeek() {
        val quests = listOf(
            completed("a", at(2026, 11, 16, 10)),
            completed("b", at(2026, 11, 23, 0)), // Monday just after midnight starts a new week.
            completed("c", at(2026, 12, 6, 23)), // Sunday late evening still belongs to the previous week.
        )
        val profile = ExplorerProfile.fromQuests(quests, now, zone)
        // Nothing yet this week, so the run ending last week still counts.
        assertEquals(3, profile.weeklyStreak)
        assertTrue(Achievement.THREE_WEEK_STREAK in profile.achievements)

        val withThisWeek = ExplorerProfile.fromQuests(quests + completed("d", at(2026, 12, 8, 9)), now, zone)
        assertEquals(4, withThisWeek.weeklyStreak)
    }

    @Test
    fun aMissedWeekEndsTheCurrentStreakButKeepsTheAchievement() {
        val quests = listOf(
            completed("a", at(2026, 11, 2, 10)),
            completed("b", at(2026, 11, 9, 10)),
            completed("c", at(2026, 11, 16, 10)),
            completed("d", at(2026, 11, 17, 10)), // A second adventure in the same week adds nothing.
        )
        val profile = ExplorerProfile.fromQuests(quests, now, zone)
        assertEquals(0, profile.weeklyStreak)
        assertTrue(Achievement.THREE_WEEK_STREAK in profile.achievements)

        val twoWeeks = ExplorerProfile.fromQuests(quests.drop(1), now, zone)
        assertFalse(Achievement.THREE_WEEK_STREAK in twoWeeks.achievements)
        // Two weeks long ago are no head start for a new streak.
        assertEquals(0, twoWeeks.progressTo(Achievement.THREE_WEEK_STREAK))
    }

    @Test
    fun endedAndActiveAdventuresDoNotCountTowardsStreaksOrCities() {
        val ended = completed("ended", at(2026, 12, 8, 10), city = "Kraków").copy(
            completedChapters = 1,
            completedAtEpochMillis = null,
            abandonedAtEpochMillis = at(2026, 12, 8, 10),
        )
        val active = completed("active", at(2026, 12, 8, 10), city = "Poznań").copy(
            completedChapters = 2,
            completedAtEpochMillis = null,
        )
        val profile = ExplorerProfile.fromQuests(listOf(ended, active, completed("done", at(2026, 12, 1, 10), "Gdańsk")), now, zone)
        assertEquals(1, profile.weeklyStreak)
        assertFalse(Achievement.THREE_CITIES in profile.achievements)
        assertEquals(6, profile.completedMissions)
    }

    @Test
    fun citiesAreCountedOnceIgnoringCaseAndSpacing() {
        val time = at(2026, 12, 1, 10)
        val twoCities = listOf(
            completed("a", time, "Gdańsk, Poland"),
            completed("b", time, " gdańsk, poland "),
            completed("c", time, "Sopot, Poland"),
            completed("d", time, null),
        )
        assertFalse(Achievement.THREE_CITIES in ExplorerProfile.fromQuests(twoCities, now, zone).achievements)
        val threeCities = twoCities + completed("e", time, "Gdynia, Poland")
        assertTrue(Achievement.THREE_CITIES in ExplorerProfile.fromQuests(threeCities, now, zone).achievements)
    }

    @Test
    fun aCityVisitedInTwoLanguagesCountsOnce() {
        val time = at(2026, 12, 1, 10)
        fun visit(id: String, city: String, latitude: Double) = completed(id, time, city).let { quest ->
            val stop = QuestPlace("node:$id", "Stop $id", "Square", latitude, 18.65, "https://www.openstreetmap.org/node/$id")
            quest.copy(adventure = quest.adventure.copy(chapters = quest.adventure.chapters.map { it.copy(place = stop) }))
        }
        val twoCities = listOf(
            visit("1", "Gdańsk, Pomeranian Voivodeship, Poland", 54.350),
            visit("2", "Гданьск, Поморское воеводство, Польша", 54.355),
            visit("3", "Гданьск, Поморское воеводство, Польша", 54.420),
            visit("4", "Sopot, Pomeranian Voivodeship, Poland", 54.440),
        )
        assertFalse(Achievement.THREE_CITIES in ExplorerProfile.fromQuests(twoCities, now, zone).achievements)
        // Neighbouring towns named in one alphabet stay different cities.
        val threeCities = twoCities + visit("5", "Gdynia, Pomeranian Voivodeship, Poland", 54.450)
        assertTrue(Achievement.THREE_CITIES in ExplorerProfile.fromQuests(threeCities, now, zone).achievements)
    }

    @Test
    fun photoAndQuestMilestonesUnlockAtTheirThresholds() {
        val time = at(2026, 12, 1, 10)
        val photoQuests = (1..5).map { number ->
            completed("photo-$number", time).copy(
                artifacts = listOf(QuestArtifact("artifact-$number", 0, "artifacts/$number.jpg", createdAtEpochMillis = time)),
            )
        }
        val five = ExplorerProfile.fromQuests(photoQuests, now, zone)
        assertTrue(Achievement.FIVE_PHOTOS in five.achievements)
        assertFalse(Achievement.TEN_QUESTS in five.achievements)

        val ten = ExplorerProfile.fromQuests(photoQuests + (6..10).map { completed("quest-$it", time) }, now, zone)
        assertTrue(Achievement.TEN_QUESTS in ten.achievements)
        assertEquals(10, ten.completedQuests)
    }

    private fun at(year: Int, month: Int, day: Int, hour: Int): Long =
        LocalDateTime.of(year, month, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun completed(id: String, completedAt: Long, city: String? = null) = QuestProgress(
        adventure = Adventure(
            id = id,
            title = "Adventure $id",
            introduction = "Follow three clues.",
            estimatedDurationMinutes = 30,
            estimatedCostPln = 0,
            chapters = (1..3).map { AdventureChapter("Chapter $it", "Look around $it.", "Note clue $it.") },
            cityName = city,
        ),
        completedChapters = 3,
        startedAtEpochMillis = completedAt - 60_000,
        completedAtEpochMillis = completedAt,
    )
}
